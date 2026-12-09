package com.example.freeai;

import java.util.List;

public final class ModelProviderFactory {
    private ModelProviderFactory() { }
    public static ModelProvider create(String endpoint, String modelName) {
        if (endpoint != null && !endpoint.trim().isEmpty()) {
            return new OpenAiCompatibleProvider(endpoint.trim(),
                modelName == null || modelName.trim().isEmpty() ? "pyz" : modelName.trim());
        }
        return new LocalModelProvider();
    }
}
