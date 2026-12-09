package com.example.freeai;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Runs specialist roles through one configured model provider. Roles are
 * separate prompts, not separate foundation models. Sequential execution
 * keeps memory use predictable for on-device inference.
 */
public final class AgentOrchestrator {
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
        private final AgentRole role;
        private final String content;
        AgentOutput(AgentRole role, String content) {
            this.role = role;
            this.content = content;
        }
        public AgentRole getRole() { return role; }
        public String getContent() { return content; }
    }

    private final ModelProvider provider;

    public AgentOrchestrator(ModelProvider provider) {
        if (provider == null) throw new IllegalArgumentException("provider is required");
        this.provider = provider;
    }

    public RunResult run(String projectBrief, List<AgentRole> pipeline,
                         Cancellation cancellation, Listener listener) throws Exception {
        if (projectBrief == null || projectBrief.trim().isEmpty()) {
            throw new IllegalArgumentException("Project brief is empty");
        }
        if (pipeline == null || pipeline.isEmpty()) {
            throw new IllegalArgumentException("Agent pipeline is empty");
        }

        // Snapshot and validate before doing any model work. This prevents a
        // caller mutating the list mid-run or a null-only pipeline succeeding.
        List<AgentRole> roles = new ArrayList<>(pipeline);
        for (AgentRole role : roles) {
            if (role == null) {
                throw new IllegalArgumentException("Agent pipeline contains a null role");
            }
        }
        if (!provider.isReady()) {
            throw new IllegalStateException("Model provider is not ready: " + provider.getDisplayName());
        }

        String runId = UUID.randomUUID().toString();
        List<AgentOutput> outputs = new ArrayList<>();
        for (int i = 0; i < roles.size(); i++) {
            if (isCancelled(cancellation)) {
                throw new InterruptedException("Agent run cancelled");
            }
            AgentRole role = roles.get(i);
            if (listener != null) listener.onAgentStarted(role, i + 1, roles.size());

            List<ChatTurn> context = new ArrayList<>();
            context.add(new ChatTurn(ChatTurn.Role.USER,
                "YÊU CẦU GỐC CỦA NGƯỜI DÙNG:\\n" + projectBrief.trim()
                + "\\n\\nĐẦU RA CÁC AGENT TRƯỚC:\\n" + renderOutputs(outputs)
                + "\\n\\nHãy thực hiện đúng nhiệm vụ của vai trò hiện tại. Giữ nguyên yêu cầu gốc."));
            try {
                String answer = provider.generate(role.buildSystemPrompt(), context, cancellation);
                // A model call may take a long time. Do not publish stale output
                // or report success if cancellation arrived while it was running.
                if (isCancelled(cancellation)) {
                    throw new InterruptedException("Agent run cancelled");
                }
                if (answer == null || answer.trim().isEmpty()) {
                    throw new IllegalStateException("Provider returned an empty response");
                }
                AgentOutput output = new AgentOutput(role, answer.trim());
                outputs.add(output);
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

    private String renderOutputs(List<AgentOutput> outputs) {
        if (outputs.isEmpty()) return "(Chưa có đầu ra trước đó)";
        StringBuilder text = new StringBuilder();
        for (AgentOutput output : outputs) {
            text.append("\\n--- ").append(output.role.getTitle()).append(" ---\\n")
                .append(output.content).append("\\n");
        }
        return text.toString();
    }
}
