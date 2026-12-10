package com.example.freeai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.TimeoutException;

/**
 * Executes dependency-aware specialist tasks. Providers explicitly opt in to
 * concurrent execution; local/non-thread-safe providers remain sequential.
 */
public final class AgentOrchestrator {
    private static final int MAX_AGENT_OUTPUT_CHARS = 6000;
    private static final int MAX_PARALLEL_TASKS = 3;

    public interface Listener {
        void onAgentStarted(AgentRole role, int index, int total);
        void onAgentCompleted(AgentRole role, String output);
        void onPipelineCompleted(RunResult result);
        void onError(AgentRole role, Exception error);
    }

    public interface Cancellation extends ModelProvider.CancellationToken { }

    public static final class RunResult {
        private final String runId;
        private final List<AgentOutput> outputs;
        RunResult(String runId, List<AgentOutput> outputs) {
            this.runId = runId;
            this.outputs = Collections.unmodifiableList(new ArrayList<>(outputs));
        }
        public String getRunId() { return runId; }
        public List<AgentOutput> getOutputs() { return outputs; }
    }

    public static final class AgentOutput {
        private final String taskId;
        private final AgentRole role;
        private final String content;
        AgentOutput(String taskId, AgentRole role, String content) {
            this.taskId = taskId;
            this.role = role;
            this.content = content;
        }
        public String getTaskId() { return taskId; }
        public AgentRole getRole() { return role; }
        public String getContent() { return content; }
    }

    private final AgentProviderRouter providerRouter;

    public AgentOrchestrator(ModelProvider provider) {
        this(new AgentProviderRouter(provider), true);
    }

    private AgentOrchestrator(AgentProviderRouter providerRouter, boolean routed) {
        if (providerRouter == null) throw new IllegalArgumentException("provider router is required");
        this.providerRouter = providerRouter;
    }

    /** Creates an orchestrator that can route different roles to separate model deployments. */
    public static AgentOrchestrator usingRouter(AgentProviderRouter providerRouter) {
        return new AgentOrchestrator(providerRouter, true);
    }

    /** Backward-compatible pipeline API; each role depends on the previous role. */
    public RunResult run(String projectBrief, List<AgentRole> pipeline,
                         Cancellation cancellation, Listener listener) throws Exception {
        return run(projectBrief, AgentTaskGraph.sequential(pipeline), cancellation, listener);
    }

    /**
     * Runs independent tasks concurrently only when every selected provider
     * declares that concurrent requests are safe. Dependency outputs are
     * published only after their task completes successfully.
     */
    public RunResult run(String projectBrief, AgentTaskGraph graph,
                         Cancellation cancellation, Listener listener) throws Exception {
        if (projectBrief == null || projectBrief.trim().isEmpty()) {
            throw new IllegalArgumentException("Project brief is empty");
        }
        if (graph == null) throw new IllegalArgumentException("Agent task graph is required");
        List<AgentTaskGraph.Task> tasks = graph.getExecutionOrder();
        String runId = UUID.randomUUID().toString();
        Map<String, ModelProvider> providersByTaskId = new LinkedHashMap<>();
        boolean parallelSafe = tasks.size() > 1;

        for (AgentTaskGraph.Task task : tasks) {
            ModelProvider provider = providerRouter.providerFor(task.getRole());
            if (!provider.isReady()) {
                throw new IllegalStateException("Model provider is not ready for "
                    + task.getRole().getTitle() + ": " + provider.getDisplayName());
            }
            providersByTaskId.put(task.getId(), provider);
            parallelSafe &= provider.supportsParallelRequests();
        }

        if (parallelSafe) {
            return runParallel(projectBrief, tasks, runId, providersByTaskId, cancellation, listener);
        }

        List<AgentOutput> outputs = new ArrayList<>();
        Map<String, AgentOutput> outputsByTaskId = new LinkedHashMap<>();
        for (int i = 0; i < tasks.size(); i++) {
            AgentTaskGraph.Task task = tasks.get(i);
            AgentOutput output = executeTask(
                projectBrief, task, i, tasks.size(), providersByTaskId.get(task.getId()),
                outputsByTaskId, cancellation, listener
            );
            outputs.add(output);
            outputsByTaskId.put(task.getId(), output);
        }
        if (isCancelled(cancellation)) throw new InterruptedException("Agent run cancelled");
        RunResult result = new RunResult(runId, outputs);
        if (listener != null) listener.onPipelineCompleted(result);
        return result;
    }

    private RunResult runParallel(
        String projectBrief,
        List<AgentTaskGraph.Task> tasks,
        String runId,
        Map<String, ModelProvider> providersByTaskId,
        Cancellation cancellation,
        Listener listener
    ) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(
            Math.min(MAX_PARALLEL_TASKS, tasks.size())
        );
        Map<String, AgentOutput> outputsByTaskId = new ConcurrentHashMap<>();
        AtomicBoolean abort = new AtomicBoolean(false);
        Cancellation combinedCancellation = () -> abort.get() || isCancelled(cancellation);
        Map<String, CompletableFuture<AgentOutput>> futuresByTaskId = new LinkedHashMap<>();
        List<CompletableFuture<AgentOutput>> allFutures = new ArrayList<>();
        try {
            for (int i = 0; i < tasks.size(); i++) {
                final int taskIndex = i;
                final AgentTaskGraph.Task task = tasks.get(i);
                List<CompletableFuture<AgentOutput>> dependencies = new ArrayList<>();
                for (String dependency : task.getDependencies()) {
                    CompletableFuture<AgentOutput> dependencyFuture = futuresByTaskId.get(dependency);
                    if (dependencyFuture == null) {
                        throw new IllegalStateException("Dependency future is missing: " + dependency);
                    }
                    dependencies.add(dependencyFuture);
                }
                CompletableFuture<?>[] dependencyArray =
                    dependencies.toArray(new CompletableFuture<?>[0]);
                CompletableFuture<AgentOutput> future = CompletableFuture
                    .allOf(dependencyArray)
                    .thenApplyAsync(ignored -> {
                        try {
                            return executeTask(
                                projectBrief, task, taskIndex, tasks.size(),
                                providersByTaskId.get(task.getId()), outputsByTaskId,
                                combinedCancellation, listener
                            );
                        } catch (Exception error) {
                            throw new CompletionException(error);
                        }
                    }, executor);
                future.whenComplete((value, error) -> {
                    if (error != null) abort.set(true);
                });
                futuresByTaskId.put(task.getId(), future);
                allFutures.add(future);
            }

            CompletableFuture<Void> all = CompletableFuture.allOf(
                allFutures.toArray(new CompletableFuture<?>[0])
            );
            while (!all.isDone()) {
                if (isCancelled(cancellation)) {
                    abort.set(true);
                    cancelAll(allFutures);
                    throw new InterruptedException("Agent run cancelled");
                }
                try {
                    all.get(200, TimeUnit.MILLISECONDS);
                } catch (TimeoutException ignored) {
                    // Poll cancellation while independent tasks are running.
                }
            }
            all.join();
            if (isCancelled(cancellation)) throw new InterruptedException("Agent run cancelled");

            List<AgentOutput> outputs = new ArrayList<>();
            for (AgentTaskGraph.Task task : tasks) {
                AgentOutput output = outputsByTaskId.get(task.getId());
                if (output == null) {
                    throw new IllegalStateException("Agent output is missing: " + task.getId());
                }
                outputs.add(output);
            }
            RunResult result = new RunResult(runId, outputs);
            if (listener != null) listener.onPipelineCompleted(result);
            return result;
        } catch (ExecutionException | CompletionException error) {
            abort.set(true);
            cancelAll(allFutures);
            Throwable cause = error.getCause() == null ? error : error.getCause();
            while (cause instanceof CompletionException && cause.getCause() != null) {
                cause = cause.getCause();
            }
            if (cause instanceof InterruptedException) {
                Thread.currentThread().interrupt();
                throw (InterruptedException) cause;
            }
            if (cause instanceof Exception) throw (Exception) cause;
            throw new IllegalStateException("Agent task failed", cause);
        } catch (CancellationException error) {
            abort.set(true);
            cancelAll(allFutures);
            throw new InterruptedException("Agent run cancelled");
        } catch (InterruptedException error) {
            abort.set(true);
            cancelAll(allFutures);
            Thread.currentThread().interrupt();
            throw error;
        } finally {
            executor.shutdownNow();
        }
    }

    private AgentOutput executeTask(
        String projectBrief,
        AgentTaskGraph.Task task,
        int index,
        int total,
        ModelProvider provider,
        Map<String, AgentOutput> outputsByTaskId,
        Cancellation cancellation,
        Listener listener
    ) throws Exception {
        AgentRole role = task.getRole();
        if (isCancelled(cancellation)) throw new InterruptedException("Agent run cancelled");
        if (listener != null) listener.onAgentStarted(role, index + 1, total);
        try {
            List<ChatTurn> context = new ArrayList<>();
            context.add(new ChatTurn(ChatTurn.Role.USER,
                "YÊU CẦU GỐC CỦA NGƯỜI DÙNG:\n" + projectBrief.trim()
                + "\n\nĐẦU RA CỦA CÁC TASK PHỤ THUỘC:\n"
                + renderDependencyOutputs(task, outputsByTaskId)
                + "\n\nMã task: " + task.getId()
                + "\nHãy thực hiện đúng nhiệm vụ của vai trò hiện tại. Giữ nguyên yêu cầu gốc."));
            String answer = provider.generate(role.buildSystemPrompt(), context, cancellation);
            if (isCancelled(cancellation)) throw new InterruptedException("Agent run cancelled");
            if (answer == null || answer.trim().isEmpty()) {
                throw new IllegalStateException("Provider returned an empty response");
            }
            String normalizedAnswer = answer.trim();
            if (normalizedAnswer.length() > MAX_AGENT_OUTPUT_CHARS) {
                normalizedAnswer = normalizedAnswer.substring(0, MAX_AGENT_OUTPUT_CHARS)
                    + "\n[Agent output truncated to keep downstream context bounded.]";
            }
            AgentOutput output = new AgentOutput(task.getId(), role, normalizedAnswer);
            outputsByTaskId.put(task.getId(), output);
            if (listener != null) listener.onAgentCompleted(role, output.content);
            return output;
        } catch (Exception error) {
            if (listener != null && !(error instanceof InterruptedException)) {
                listener.onError(role, error);
            }
            throw error;
        }
    }

    private void cancelAll(List<CompletableFuture<AgentOutput>> futures) {
        for (CompletableFuture<AgentOutput> future : futures) future.cancel(true);
    }

    private boolean isCancelled(Cancellation cancellation) {
        return cancellation != null && cancellation.isCancellationRequested();
    }

    private String renderDependencyOutputs(
            AgentTaskGraph.Task task, Map<String, AgentOutput> outputsByTaskId) {
        if (task.getDependencies().isEmpty()) return "(Task này không có phụ thuộc)";
        StringBuilder text = new StringBuilder();
        for (String dependency : task.getDependencies()) {
            AgentOutput output = outputsByTaskId.get(dependency);
            if (output == null) {
                throw new IllegalStateException("Dependency output is missing: " + dependency);
            }
            text.append("\n--- ").append(dependency).append(" / ")
                .append(output.role.getTitle()).append(" ---\n")
                .append(output.content).append("\n");
        }
        return text.toString();
    }
}
