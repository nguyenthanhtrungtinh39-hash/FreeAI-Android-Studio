package com.example.freeai;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * Applies user-approved text changes as a bounded workspace transaction.
 * Every existing file is backed up and checked against the exact content
 * shown to the user before any replacement is written.
 */
public final class WorkspacePatchApplier {
    private static final int MAX_FILES = 20;
    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final int MAX_TOTAL_BYTES = 10 * 1024 * 1024;

    private WorkspacePatchApplier() { }

    public interface WorkspaceAccess {
        boolean exists(String relativePath) throws Exception;
        String readText(String relativePath) throws Exception;
        void writeText(String relativePath, String content) throws Exception;
        boolean delete(String relativePath) throws Exception;
    }

    public static final class Change {
        public final String path;
        /** Exact original content, or null when the file must not yet exist. */
        public final String expectedContent;
        public final String replacementContent;

        public Change(String path, String expectedContent, String replacementContent) {
            this.path = path;
            this.expectedContent = expectedContent;
            this.replacementContent = replacementContent;
        }
    }

    public static final class Result {
        private final List<String> changedPaths;
        private final String backupDirectory;

        private Result(List<String> changedPaths, String backupDirectory) {
            this.changedPaths = Collections.unmodifiableList(new ArrayList<>(changedPaths));
            this.backupDirectory = backupDirectory;
        }

        public List<String> getChangedPaths() { return changedPaths; }
        public String getBackupDirectory() { return backupDirectory; }
    }

    private static final class PreparedChange {
        final String path;
        final String original;
        final String replacement;
        final String backupPath;

        PreparedChange(String path, String original, String replacement, String backupPath) {
            this.path = path;
            this.original = original;
            this.replacement = replacement;
            this.backupPath = backupPath;
        }
    }

    public static Result apply(WorkspaceAccess workspace, List<Change> changes,
                               boolean userApproved) throws Exception {
        if (workspace == null) throw new IllegalArgumentException("Workspace is required");
        if (!userApproved) throw new SecurityException("User approval is required before applying changes");
        if (changes == null || changes.isEmpty() || changes.size() > MAX_FILES) {
            throw new IllegalArgumentException("Patch must contain between 1 and " + MAX_FILES + " files");
        }

        String backupDirectory = ".pyzagent-backups/patch-" + UUID.randomUUID();
        Set<String> seen = new HashSet<>();
        List<PreparedChange> prepared = new ArrayList<>();
        int totalBytes = 0;

        // Validate every path, snapshot and size before changing any source file.
        for (Change change : changes) {
            if (change == null || change.path == null || change.replacementContent == null) {
                throw new IllegalArgumentException("Patch contains an incomplete file change");
            }
            String path = validatePath(change.path);
            if (!seen.add(path)) throw new IllegalArgumentException("Duplicate path in patch: " + path);

            int replacementBytes = utf8Length(change.replacementContent);
            if (replacementBytes > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("Replacement exceeds 2 MiB: " + path);
            }
            totalBytes += replacementBytes;
            if (change.expectedContent != null) {
                int expectedBytes = utf8Length(change.expectedContent);
                if (expectedBytes > MAX_FILE_BYTES) {
                    throw new IllegalArgumentException("Original exceeds 2 MiB patch limit: " + path);
                }
                totalBytes += expectedBytes;
            }
            if (totalBytes > MAX_TOTAL_BYTES) {
                throw new IllegalArgumentException("Patch exceeds 10 MiB total text limit");
            }

            boolean exists = workspace.exists(path);
            String original = exists ? workspace.readText(path) : null;
            if (change.expectedContent == null) {
                if (exists) throw new IllegalStateException("File already exists; refresh before applying: " + path);
            } else if (!exists || !change.expectedContent.equals(original)) {
                throw new IllegalStateException("File changed since preview; refresh before applying: " + path);
            }
            String backupPath = original == null ? null : backupDirectory + "/" + path + ".bak";
            prepared.add(new PreparedChange(path, original, change.replacementContent, backupPath));
        }

        // Persist all backups before the first source file is changed.
        for (PreparedChange change : prepared) {
            if (change.original != null) {
                workspace.writeText(change.backupPath, change.original);
            }
        }

        List<PreparedChange> attempted = new ArrayList<>();
        try {
            for (PreparedChange change : prepared) {
                // Include the current entry before writing so rollback also covers a failed write.
                attempted.add(change);
                workspace.writeText(change.path, change.replacement);
            }
        } catch (Exception failure) {
            Exception rollbackFailure = null;
            for (int i = attempted.size() - 1; i >= 0; i--) {
                PreparedChange change = attempted.get(i);
                try {
                    if (change.original == null) workspace.delete(change.path);
                    else workspace.writeText(change.path, change.original);
                } catch (Exception restoreError) {
                    if (rollbackFailure == null) rollbackFailure = restoreError;
                    else rollbackFailure.addSuppressed(restoreError);
                }
            }
            if (rollbackFailure != null) {
                IllegalStateException error = new IllegalStateException(
                    "Patch failed and rollback was incomplete. Original backups remain at "
                        + backupDirectory, failure);
                error.addSuppressed(rollbackFailure);
                throw error;
            }
            throw new IllegalStateException(
                "Patch failed; attempted changes were rolled back. Backups remain at "
                    + backupDirectory, failure);
        }

        List<String> paths = new ArrayList<>();
        for (PreparedChange change : prepared) paths.add(change.path);
        return new Result(paths, backupDirectory);
    }

    public static String validatePath(String path) {
        if (path == null) throw new IllegalArgumentException("File path is required");
        String normalized = path.replace('\\', '/').trim();
        if (normalized.isEmpty() || normalized.length() > 512 || normalized.indexOf(0) >= 0
            || normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw new SecurityException("Invalid workspace path");
        }
        String[] parts = normalized.split("/", -1);
        for (String part : parts) {
            if (part.isEmpty() || part.equals(".") || part.equals("..")) {
                throw new SecurityException("Invalid workspace path segment");
            }
        }
        rejectSensitivePath(normalized);
        return normalized;
    }

    private static int utf8Length(String value) {
        return value.getBytes(StandardCharsets.UTF_8).length;
    }

    private static void rejectSensitivePath(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        if (lower.startsWith(".pyzagent") || lower.contains("/.pyzagent")) {
            throw new SecurityException("Agent-managed paths cannot be patched");
        }
        String[] blocked = {
            ".env", "secret", "credential", "password", "keystore", "signing",
            "local.properties", "gradle.properties", "google-services.json",
            ".npmrc", ".netrc", ".pem", ".p12", ".pfx", ".jks", ".key",
            ".crt", ".cer", ".der", ".p8", ".mobileprovision", ".ssh",
            "id_rsa", "id_ed25519", "authorized_keys", "known_hosts",
            "private_key", "service-account", "service_account",
            "firebase-adminsdk", "client_secret", "api_key", "apikey", "oauth"
        };
        for (String marker : blocked) {
            if (lower.contains(marker)) {
                throw new SecurityException("Sensitive file paths cannot be patched: " + path);
            }
        }
    }
}
