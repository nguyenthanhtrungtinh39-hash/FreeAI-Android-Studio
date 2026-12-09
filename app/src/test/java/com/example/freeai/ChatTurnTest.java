package com.example.freeai;

import org.junit.Test;
import static org.junit.Assert.*;

public class ChatTurnTest {
    @Test public void keepsRoleAndContentImmutable() {
        ChatTurn turn = new ChatTurn(ChatTurn.Role.USER, "hello");
        assertEquals(ChatTurn.Role.USER, turn.getRole());
        assertEquals("hello", turn.getContent());
        assertTrue(turn.getCreatedAt() > 0);
    }

    @Test public void normalizesNullContentToEmptyString() {
        ChatTurn turn = new ChatTurn(ChatTurn.Role.ASSISTANT, null);
        assertEquals("", turn.getContent());
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullRole() {
        new ChatTurn(null, "content");
    }
}
