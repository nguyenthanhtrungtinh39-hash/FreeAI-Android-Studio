package com.example.freeai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.LinkedHashMap;
import java.util.List;
import org.junit.Test;

public class WorkspacePatchParserTest {
    private LinkedHashMap<String, String> originals() {
        LinkedHashMap<String, String> files = new LinkedHashMap<>();
        files.put("src/A.java", "class A {}");
        files.put("src/B.java", "class B {}");
        return files;
    }

    @Test
    public void parsesStrictMultiFileJsonAndPreservesExpectedOriginals() throws Exception {
        String json = "{\"changes\":["
            + "{\"path\":\"src/A.java\",\"replacement\":\"class A {\\n int x; }\"},"
            + "{\"path\":\"src/B.java\",\"replacement\":\"class B {\\n int y; }\"}"
            + "]}";
        List<WorkspacePatchApplier.Change> changes =
            WorkspacePatchParser.parse(json, originals());

        assertEquals(2, changes.size());
        assertEquals("src/A.java", changes.get(0).path);
        assertEquals("class A {}", changes.get(0).expectedContent);
        assertTrue(changes.get(0).replacementContent.contains("\n"));
        assertEquals("src/B.java", changes.get(1).path);
    }

    @Test
    public void acceptsJsonInsideAMarkdownFence() throws Exception {
        String json = "```json\n{\"changes\":["
            + "{\"path\":\"src/A.java\",\"replacement\":\"A2\"},"
            + "{\"path\":\"src/B.java\",\"replacement\":\"B2\"}"
            + "]}\n```";
        assertEquals(2, WorkspacePatchParser.parse(json, originals()).size());
    }

    @Test
    public void rejectsPathsOutsideTheApprovedSet() throws Exception {
        assertRejected(
            "{\"changes\":["
                + "{\"path\":\"src/A.java\",\"replacement\":\"A2\"},"
                + "{\"path\":\"src/C.java\",\"replacement\":\"C2\"}"
                + "]}",
            SecurityException.class
        );
    }

    @Test
    public void rejectsTraversalAndSensitivePaths() throws Exception {
        assertRejected(
            "{\"changes\":["
                + "{\"path\":\"../outside.java\",\"replacement\":\"x\"},"
                + "{\"path\":\"src/B.java\",\"replacement\":\"B2\"}"
                + "]}",
            SecurityException.class
        );
        assertRejected(
            "{\"changes\":["
                + "{\"path\":\".env\",\"replacement\":\"secret\"},"
                + "{\"path\":\"src/B.java\",\"replacement\":\"B2\"}"
                + "]}",
            SecurityException.class
        );
    }

    @Test
    public void rejectsDuplicatePathsAndUnexpectedFields() throws Exception {
        assertRejected(
            "{\"changes\":["
                + "{\"path\":\"src/A.java\",\"replacement\":\"A2\"},"
                + "{\"path\":\"src/A.java\",\"replacement\":\"A3\"}"
                + "]}",
            IllegalArgumentException.class
        );
        assertRejected(
            "{\"changes\":["
                + "{\"path\":\"src/A.java\",\"replacement\":\"A2\",\"command\":\"run\"},"
                + "{\"path\":\"src/B.java\",\"replacement\":\"B2\"}"
                + "]}",
            IllegalArgumentException.class
        );
    }

    @Test
    public void rejectsDuplicateJsonKeysAndOversizedArrays() throws Exception {
        assertRejected(
            "{\\"changes\\":["
                + "{\\"path\\":\\"src/A.java\\",\\"path\\":\\"src/B.java\\",\\"replacement\\":\\"A2\\"},"
                + "{\\"path\\":\\"src/B.java\\",\\"replacement\\":\\"B2\\"}"
                + "]}",
            IllegalArgumentException.class
        );
        StringBuilder tooMany = new StringBuilder("{\\"changes\\":[");
        for (int i = 0; i < 21; i++) {
            if (i > 0) tooMany.append(',');
            tooMany.append("null");
        }
        tooMany.append("]}");
        assertRejected(tooMany.toString(), IllegalArgumentException.class);
    }

    @Test
    public void rejectsMissingFilesExtraRootKeysAndModelErrors() throws Exception {
        assertRejected(
            "{\"changes\":[{\"path\":\"src/A.java\",\"replacement\":\"A2\"}]}",
            IllegalArgumentException.class
        );
        assertRejected(
            "{\"changes\":[],\"extra\":true}",
            IllegalArgumentException.class
        );
        assertRejected("{\"error\":\"insufficient context\"}", IllegalStateException.class);
        assertRejected("not json", Exception.class);
    }

    private void assertRejected(String json, Class<? extends Exception> type) throws Exception {
        try {
            WorkspacePatchParser.parse(json, originals());
            fail("Expected invalid patch JSON to be rejected");
        } catch (Exception expected) {
            assertTrue(type.isInstance(expected));
        }
    }
}
