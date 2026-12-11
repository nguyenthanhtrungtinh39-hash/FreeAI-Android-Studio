package com.example.freeai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.Test;

public class OpenAiCompatibleProviderTest {
    @Test
    public void readsUtf8ResponseWithinConfiguredLimit() throws Exception {
        byte[] body = "Xin chào PYZ".getBytes(StandardCharsets.UTF_8);
        assertEquals("Xin chào PYZ", OpenAiCompatibleProvider.readBoundedResponse(
            new ByteArrayInputStream(body), body.length
        ));
    }

    @Test
    public void rejectsResponseThatExceedsConfiguredLimit() throws Exception {
        byte[] body = "12345".getBytes(StandardCharsets.UTF_8);
        try {
            OpenAiCompatibleProvider.readBoundedResponse(
                new ByteArrayInputStream(body), 4
            );
            fail("Expected oversized response to be rejected");
        } catch (IOException expected) {
            assertEquals(true, expected.getMessage().contains("client limit"));
        }
    }

    @Test
    public void handlesMissingResponseBody() throws Exception {
        assertEquals("", OpenAiCompatibleProvider.readBoundedResponse(null, 16));
    }
}
