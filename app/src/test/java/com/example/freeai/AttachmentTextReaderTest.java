package com.example.freeai;

import org.junit.Test;
import static org.junit.Assert.*;

public class AttachmentTextReaderTest {
    @Test
    public void recognizesCommonSourceAndTextFiles() {
        assertTrue(AttachmentTextReader.isSupportedTextFile("MainActivity.java", null));
        assertTrue(AttachmentTextReader.isSupportedTextFile("notes.md", null));
        assertTrue(AttachmentTextReader.isSupportedTextFile("config", "text/plain"));
        assertTrue(AttachmentTextReader.isSupportedTextFile("data.json", "application/json"));
    }

    @Test
    public void rejectsBinaryAndUnknownFiles() {
        assertFalse(AttachmentTextReader.isSupportedTextFile("app.apk", "application/vnd.android.package-archive"));
        assertFalse(AttachmentTextReader.isSupportedTextFile("photo.png", "image/png"));
        assertFalse(AttachmentTextReader.isSupportedTextFile("unknown.data", null));
    }
}
