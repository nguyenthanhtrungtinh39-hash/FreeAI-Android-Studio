package com.example.freeai;

public final class ModelProviderFactory {
    private ModelProviderFactory() { }

    public static ModelProvider create(String endpoint, String modelName) {
        return create(endpoint, modelName, "");
    }

    public static ModelProvider create(String endpoint, String modelName, String bearerToken) {
        if (endpoint != null && !endpoint.trim().isEmpty()) {
            String normalized = endpoint.trim();
            if (normalized.contains("generativelanguage.googleapis.com")) {
                return new GeminiProvider(normalized,
                    modelName == null || modelName.trim().isEmpty() ? "gemini-flash-latest" : modelName.trim(),
                    bearerToken);
            }
            return new OpenAiCompatibleProvider(normalized,
                modelName == null || modelName.trim().isEmpty() ? "pyz" : modelName.trim(),
                bearerToken);
        }
        return new LocalModelProvider();
    }
}
