package com.example.freeai;

import java.util.List;

/** Routes each specialist role to the currently loaded on-device GGUF model. */
public final class LocalModelProvider implements ModelProvider {
    @Override public String getId() { return "local-gguf"; }
    @Override public String getDisplayName() { return "Local GGUF (llama.cpp)"; }
    @Override public boolean isReady() { return LocalLlmBridge.isLoaded(); }

    @Override
    public String generate(String systemPrompt, List<ChatTurn> conversation,
                           CancellationToken cancellationToken) throws Exception {
        if (cancellationToken != null && cancellationToken.isCancellationRequested()) {
            throw new InterruptedException("Agent run cancelled");
        }
        StringBuilder prompt = new StringBuilder();
        if (conversation != null) {
            for (ChatTurn turn : conversation) {
                if (turn == null) continue;
                prompt.append("\n[").append(turn.getRole().name()).append("]\n")
                      .append(turn.getContent()).append("\n");
            }
        }
        if (cancellationToken != null && cancellationToken.isCancellationRequested()) {
            throw new InterruptedException("Agent run cancelled");
        }
        return LocalLlmBridge.generateWithSystemPrompt(systemPrompt, prompt.toString());
    }
}
