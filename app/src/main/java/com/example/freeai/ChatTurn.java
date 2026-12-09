package com.example.freeai;

/** Immutable chat turn passed between the UI, orchestrator and model providers. */
public final class ChatTurn {
    public enum Role { SYSTEM, USER, ASSISTANT }

    private final Role role;
    private final String content;
    private final long createdAt;

    public ChatTurn(Role role, String content) {
        if (role == null) throw new IllegalArgumentException("role is required");
        this.role = role;
        this.content = content == null ? "" : content;
        this.createdAt = System.currentTimeMillis();
    }

    public Role getRole() { return role; }
    public String getContent() { return content; }
    public long getCreatedAt() { return createdAt; }
}
