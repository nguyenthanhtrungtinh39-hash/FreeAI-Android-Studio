package com.example.freeai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Executes dependency-aware specialist tasks through role-routed providers.
 * Roles can use separate configured deployments; execution remains sequential.
 */
public final class AgentOrchestrator {
    private static final int MAX_AGENT_OUTPUT_CHARS = 6000;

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

    /** Executes tasks in topological order and passes only declared dependency outputs. */
    public RunResult run(String projectBrief, AgentTaskGraph graph,
                         Cancellation cancellation, Listener listener) throws Exception {
        if (projectBrief == null || projectBrief.trim().isEmpty()) {
            throw new IllegalArgumentException("Project brief is empty");
        }
        if (graph == null) throw new IllegalArgumentException("Agent task graph is required");
        List<AgentTaskGraph.Task> tasks = graph.getExecutionOrder();
        String runId = UUID.randomUUID().toString();
        List<AgentOutput> outputs = new ArrayList<>();
        Map<String, AgentOutput> outputsByTaskId = new LinkedHashMap<>();
        for (int i = 0; i < tasks.size(); i++) {
            if (isCancelled(cancellation)) {
                throw new InterruptedException("Agent run cancelled");
            }
            AgentTaskGraph.Task task = tasks.get(i);
            AgentRole role = task.getRole();
            ModelProvider provider = providerRouter.providerFor(role);
            if (!provider.isReady()) {
                throw new IllegalStateException("Model provider is not ready for "
                    + role.getTitle() + ": " + provider.getDisplayName());
            }
            if (listener != null) listener.onAgentStarted(role, i + 1, tasks.size());

            List<ChatTurn> context = new ArrayList<>();
            context.add(new ChatTurn(ChatTurn.Role.USER,
                "YÊU CẦU GỐC CỦA NGƯỜI DÙNG:\n" + projectBrief.trim()
                + "\n\nĐẦU RA CỦA CÁC TASK PHỤ THUỘC:\n"
                + renderDependencyOutputs(task, outputsByTaskId)
                + "\n\nMã task: " + task.getId()
                + "\nHãy thực hiện đúng nhiệm vụ của vai trò hiện tại. Giữ nguyên yêu cầu gốc."));
            try {
                String answer = provider.generate(role.buildSystemPrompt(), context, cancellation);
                if (isCancelled(cancellation)) {
                    throw new InterruptedException("Agent run cancelled");
                }
                if (answer == null || answer.trim().isEmpty()) {
                    throw new IllegalStateException("Provider returned an empty response");
                }
                String normalizedAnswer = answer.trim();
                if (normalizedAnswer.length() > MAX_AGENT_OUTPUT_CHARS) {
                    normalizedAnswer = normalizedAnswer.substring(0, MAX_AGENT_OUTPUT_CHARS)
                        + "\\n[Agent output truncated to keep downstream context bounded.]";
                }
                AgentOutput output = new AgentOutput(task.getId(), role, normalizedAnswer);
                outputs.add(output);
                outputsByTaskId.put(task.getId(), output);
                if (listener != null) listener.onAgentCompleted(role, output.content);
            } catch (Exception error) {
                if (listener != null && !(error instanceof InterruptedException)) {
                    listener.onError(role, error);
                }
                throw error;
            }
        }
        if (isCancelled(cancellation)) {
            throw new InterruptedException("Agent run cancelled");
        }
        RunResult result = new RunResult(runId, outputs);
        if (listener != null) listener.onPipelineCompleted(result);
        return result;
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
