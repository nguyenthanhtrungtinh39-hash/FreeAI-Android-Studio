package com.example.freeai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class WorkspaceFileManagerTest {
    private File temporaryRoot;
    private WorkspaceFileManager manager;

    @Before
    public void setUp() {
        temporaryRoot = new File(
            System.getProperty("java.io.tmpdir"), "pyz-workspace-test-" + UUID.randomUUID()
        );
        manager = new WorkspaceFileManager(temporaryRoot);
    }

    @After
    public void tearDown() {
        removeRecursively(temporaryRoot);
    }

    @Test
    public void readTextPreservesLineEndingsAndMissingFinalNewline() throws Exception {
        String original = "first line\r\nsecond line";
        manager.writeText("src/Main.java", original);

        assertEquals(original, manager.readText("src/Main.java"));
    }

    @Test
    public void writeAndListFilesStayInsideWorkspace() throws Exception {
        manager.writeText("src/Main.java", "class Main {}");

        assertTrue(manager.exists("src/Main.java"));
        assertEquals(1, manager.listFiles().size());
        assertEquals("src/Main.java", manager.listFiles().get(0));
    }

    @Test
    public void rejectsTraversalAndAbsolutePaths() throws Exception {
        assertRejected("../outside.txt");
        assertRejected("/tmp/outside.txt");
        assertRejected("C:\\outside.txt");
    }

    @Test
    public void readTextRejectsFilesAboveTwoMib() throws Exception {
        char[] content = new char[2 * 1024 * 1024 + 1];
        java.util.Arrays.fill(content, 'x');
        manager.writeText("large.txt", new String(content));

        try {
            manager.readText("large.txt");
            fail("Expected oversized text file to be rejected");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("2 MiB"));
        }
    }

    @Test
    public void deleteRemovesOnlyRequestedWorkspaceEntry() throws Exception {
        manager.writeText("src/Main.java", "class Main {}");
        manager.writeText("notes.txt", "keep");

        assertTrue(manager.delete("src"));
        assertFalse(manager.exists("src/Main.java"));
        assertTrue(manager.exists("notes.txt"));
    }

    private void assertRejected(String path) throws Exception {
        try {
            manager.writeText(path, "outside");
            fail("Expected unsafe path to be rejected: " + path);
        } catch (SecurityException expected) {
            // Expected.
        }
    }

    private static void removeRecursively(File file) {
        if (file == null || !file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) {
            for (File child : children) removeRecursively(child);
        }
        file.delete();
    }
}
