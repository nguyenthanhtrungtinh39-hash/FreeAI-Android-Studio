package com.example.freeai;

public final class ModelProviderFactory {
    private ModelProviderFactory() { }

    public static ModelProvider create(String endpoint, String modelName) {
        return create(endpoint, modelName, "");
    }

    public static ModelProvider create(String endpoint, String modelName, String bearerToken) {
        if (endpoint != null && !endpoint.trim().isEmpty()) {
            return new OpenAiCompatibleProvider(endpoint.trim(),
                modelName == null || modelName.trim().isEmpty() ? "pyz" : modelName.trim(),
                bearerToken);
        }
        return new LocalModelProvider();
    }
}
