package com.example.freeai;

import java.util.List;

/**
 * Provider boundary. Implementations may wrap a local GGUF runtime or an
 * explicitly configured remote service. No provider is considered ready
 * until its implementation can actually load and run a model.
 */
public interface ModelProvider {
    String getId();
    String getDisplayName();
    boolean isReady();

    String generate(String systemPrompt, List<ChatTurn> conversation,
                    CancellationToken cancellationToken) throws Exception;

    interface CancellationToken {
        boolean isCancellationRequested();
    }
}
