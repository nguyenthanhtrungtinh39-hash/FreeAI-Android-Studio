package com.example.freeai;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;

/**
 * Routes each specialist role to an explicitly configured provider.
 * Unmapped roles use the default provider. This enables separate self-hosted
 * model deployments without coupling the orchestrator to a vendor SDK.
 */
public final class AgentProviderRouter {
    private final ModelProvider defaultProvider;
    private final Map<AgentRole, ModelProvider> roleProviders;

    public AgentProviderRouter(ModelProvider defaultProvider) {
        this(defaultProvider, Collections.<AgentRole, ModelProvider>emptyMap());
    }

    public AgentProviderRouter(
            ModelProvider defaultProvider,
            Map<AgentRole, ModelProvider> roleProviders) {
        if (defaultProvider == null) {
            throw new IllegalArgumentException("Default model provider is required");
        }
        if (roleProviders == null) {
            throw new IllegalArgumentException("Role provider map is required");
        }
        this.defaultProvider = defaultProvider;
        EnumMap<AgentRole, ModelProvider> copy = new EnumMap<>(AgentRole.class);
        for (Map.Entry<AgentRole, ModelProvider> entry : roleProviders.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                throw new IllegalArgumentException("Role and provider overrides must not be null");
            }
            copy.put(entry.getKey(), entry.getValue());
        }
        this.roleProviders = Collections.unmodifiableMap(copy);
    }

    public ModelProvider providerFor(AgentRole role) {
        if (role == null) throw new IllegalArgumentException("Agent role is required");
        return roleProviders.getOrDefault(role, defaultProvider);
    }

    public boolean isReady(AgentRole role) {
        ModelProvider provider = providerFor(role);
        return provider.isReady();
    }

    public String describe(AgentRole role) {
        return providerFor(role).getDisplayName();
    }
}
