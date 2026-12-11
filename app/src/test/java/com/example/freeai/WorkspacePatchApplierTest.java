package com.example.freeai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.UUID;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class WorkspacePatchApplierTest {
    private File temporaryRoot;
    private WorkspaceFileManager workspace;

    @Before
    public void setUp() {
        temporaryRoot = new File(
            System.getProperty("java.io.tmpdir"), "pyz-patch-test-" + UUID.randomUUID()
        );
        workspace = new WorkspaceFileManager(temporaryRoot);
    }

    @After
    public void tearDown() {
        removeRecursively(temporaryRoot);
    }

    @Test
    public void appliesApprovedMultiFilePatchAndKeepsBackups() throws Exception {
        workspace.writeText("src/Main.java", "old main");
        WorkspacePatchApplier.Result result = WorkspacePatchApplier.apply(
            workspace,
            Arrays.asList(
                new WorkspacePatchApplier.Change("src/Main.java", "old main", "new main"),
                new WorkspacePatchApplier.Change("README.md", null, "new readme")
            ),
            true
        );

        assertEquals("new main", workspace.readText("src/Main.java"));
        assertEquals("new readme", workspace.readText("README.md"));
        assertEquals("old main", workspace.readText(
            result.getBackupDirectory() + "/src/Main.java.bak"
        ));
        assertEquals(2, result.getChangedPaths().size());
    }

    @Test
    public void parsesAndAppliesAnApprovedMultiFileModelPatch() throws Exception {
        workspace.writeText("src/A.java", "class A {}");
        workspace.writeText("src/B.java", "class B {}");
        java.util.LinkedHashMap<String, String> originals = new java.util.LinkedHashMap<>();
        originals.put("src/A.java", "class A {}");
        originals.put("src/B.java", "class B {}");
        originals.put("src/NewHelper.java", null);
        String q = String.valueOf((char) 34);
        String json = "{" + q + "changes" + q + ":["
            + "{" + q + "path" + q + ":" + q + "src/A.java" + q + ","
            + q + "replacement" + q + ":" + q + "class A { int a; }" + q + "},"
            + "{" + q + "path" + q + ":" + q + "src/B.java" + q + ","
            + q + "replacement" + q + ":" + q + "class B { int b; }" + q + "},"
            + "{" + q + "path" + q + ":" + q + "src/NewHelper.java" + q + ","
            + q + "replacement" + q + ":" + q + "class NewHelper {}" + q + "}"
            + "]}";
        java.util.List<WorkspacePatchApplier.Change> changes =
            WorkspacePatchParser.parse(json, originals);

        WorkspacePatchApplier.Result result = WorkspacePatchApplier.apply(workspace, changes, true);

        assertEquals("class A { int a; }", workspace.readText("src/A.java"));
        assertEquals("class B { int b; }", workspace.readText("src/B.java"));
        assertEquals("class A {}", workspace.readText(
            result.getBackupDirectory() + "/src/A.java.bak"
        ));
        assertEquals("class B {}", workspace.readText(
            result.getBackupDirectory() + "/src/B.java.bak"
        ));
        assertEquals("class NewHelper {}", workspace.readText("src/NewHelper.java"));
        assertEquals(3, result.getChangedPaths().size());
    }

    @Test
    public void refusesToApplyWithoutExplicitApproval() throws Exception {
        workspace.writeText("a.txt", "old");
        try {
            WorkspacePatchApplier.apply(
                workspace,
                Arrays.asList(new WorkspacePatchApplier.Change("a.txt", "old", "new")),
                false
            );
            fail("Expected approval requirement");
        } catch (SecurityException expected) {
            assertEquals("old", workspace.readText("a.txt"));
        }
    }

    @Test
    public void refusesToOverwriteAFileRequestedAsNew() throws Exception {
        workspace.writeText("new.txt", "someone else's file");
        try {
            WorkspacePatchApplier.apply(
                workspace,
                Arrays.asList(new WorkspacePatchApplier.Change("new.txt", null, "replacement")),
                true
            );
            fail("Expected existing-file conflict");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("already exists"));
            assertEquals("someone else's file", workspace.readText("new.txt"));
        }
    }

    @Test
    public void rejectsStalePreviewWithoutChangingFiles() throws Exception {
        workspace.writeText("a.txt", "newer content");
        try {
            WorkspacePatchApplier.apply(
                workspace,
                Arrays.asList(new WorkspacePatchApplier.Change("a.txt", "old content", "patched")),
                true
            );
            fail("Expected stale preview rejection");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("changed since preview"));
            assertEquals("newer content", workspace.readText("a.txt"));
        }
    }

    @Test
    public void rejectsSensitiveAndUnsafePaths() throws Exception {
        assertRejected(".env", "secret");
        assertRejected("config/credentials.json", "secret");
        assertRejected(".ssh/id_ed25519", "private key");
        assertRejected("config/service_account.json", "private key");
        assertRejected("../outside.txt", "old");
        assertRejected(".pyzagent-backups/manual.bak", "old");
        assertRejected(".pyzagent/state.json", "old");
    }

    @Test
    public void rejectsDuplicatePathsAndOversizedPatch() throws Exception {
        try {
            WorkspacePatchApplier.apply(
                workspace,
                Arrays.asList(
                    new WorkspacePatchApplier.Change("a.txt", null, "one"),
                    new WorkspacePatchApplier.Change("a.txt", null, "two")
                ),
                true
            );
            fail("Expected duplicate path rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("Duplicate"));
        }

        char[] large = new char[2 * 1024 * 1024 + 1];
        Arrays.fill(large, 'x');
        try {
            WorkspacePatchApplier.apply(
                workspace,
                Arrays.asList(new WorkspacePatchApplier.Change("large.txt", null, new String(large))),
                true
            );
            fail("Expected oversized replacement rejection");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("2 MiB"));
        }
    }

    @Test
    public void rollsBackEarlierFilesWhenALaterWriteFails() throws Exception {
        workspace.writeText("a.txt", "old-a");
        workspace.writeText("b.txt", "old-b");
        WorkspacePatchApplier.WorkspaceAccess failing = new WorkspacePatchApplier.WorkspaceAccess() {
            @Override public boolean exists(String path) throws Exception {
                return workspace.exists(path);
            }
            @Override public String readText(String path) throws Exception {
                return workspace.readText(path);
            }
            @Override public boolean delete(String path) throws Exception {
                return workspace.delete(path);
            }
            @Override public void writeText(String path, String content) throws Exception {
                if ("b.txt".equals(path) && "new-b".equals(content)) {
                    throw new IOException("simulated disk failure");
                }
                workspace.writeText(path, content);
            }
        };

        try {
            WorkspacePatchApplier.apply(
                failing,
                Arrays.asList(
                    new WorkspacePatchApplier.Change("a.txt", "old-a", "new-a"),
                    new WorkspacePatchApplier.Change("c.txt", null, "new-c"),
                    new WorkspacePatchApplier.Change("b.txt", "old-b", "new-b")
                ),
                true
            );
            fail("Expected patch failure");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().contains("rolled back"));
            assertEquals("old-a", workspace.readText("a.txt"));
            assertEquals("old-b", workspace.readText("b.txt"));
            assertFalse(workspace.exists("c.txt"));
        }
    }

    private void assertRejected(String path, String original) throws Exception {
        try {
            WorkspacePatchApplier.apply(
                workspace,
                Arrays.asList(new WorkspacePatchApplier.Change(path, null, original)),
                true
            );
            fail("Expected unsafe patch path to be rejected: " + path);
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
