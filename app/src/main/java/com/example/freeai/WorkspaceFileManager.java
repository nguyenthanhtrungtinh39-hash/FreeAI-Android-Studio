package com.example.freeai;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * App-private project workspace. Agent tools can use this class to create,
 * read, update and enumerate project files without asking the user to save
 * each generated file manually.
 *
 * This is the file-operation layer only; it does not itself run an AI model.
 */
public final class WorkspaceFileManager implements WorkspacePatchApplier.WorkspaceAccess {
    private static final int MAX_TEXT_READ_BYTES = 2 * 1024 * 1024;
    private final File root;

    public WorkspaceFileManager(Context context) {
        this(new File(context.getFilesDir(), "agent-workspace"));
    }

    WorkspaceFileManager(File workspaceRoot) {
        root = workspaceRoot;
        if (!root.exists() && !root.mkdirs()) {
            throw new IllegalStateException("Cannot create workspace directory");
        }
    }

    public File getRoot() {
        return root;
    }

    public synchronized void writeText(String relativePath, String content) throws Exception {
        File target = resolve(relativePath);
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Cannot create parent directory");
        }

        File temp = new File(parent, target.getName() + "." + UUID.randomUUID() + ".tmp");
        File backup = new File(parent, target.getName() + "." + UUID.randomUUID() + ".bak");
        try {
            try (FileOutputStream stream = new FileOutputStream(temp);
                 OutputStreamWriter writer = new OutputStreamWriter(stream, StandardCharsets.UTF_8)) {
                writer.write(content == null ? "" : content);
                writer.flush();
                stream.getFD().sync();
            }

            // Never delete the previous version before the replacement is ready.
            if (target.exists()) {
                if (!target.renameTo(backup)) {
                    throw new IllegalStateException("Cannot preserve previous file: " + relativePath);
                }
            }

            if (!temp.renameTo(target)) {
                if (backup.exists() && !backup.renameTo(target)) {
                    throw new IllegalStateException(
                        "Replacement failed; original file is preserved at " + backup.getAbsolutePath());
                }
                throw new IllegalStateException("Cannot finish writing " + relativePath);
            }

            if (backup.exists()) backup.delete();
        } finally {
            if (temp.exists()) temp.delete();
        }
    }

    public synchronized String readText(String relativePath) throws Exception {
        File target = resolve(relativePath);
        if (!target.isFile()) throw new IllegalArgumentException("File not found: " + relativePath);
        try (FileInputStream input = new FileInputStream(target);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int count;
            while ((count = input.read(buffer)) != -1) {
                total += count;
                if (total > MAX_TEXT_READ_BYTES) {
                    throw new IllegalArgumentException(
                        "File exceeds the 2 MiB text-read limit: " + relativePath);
                }
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public synchronized boolean delete(String relativePath) throws Exception {
        File target = resolve(relativePath);
        if (!target.exists()) return false;
        return deleteRecursively(target);
    }

    public synchronized List<String> listFiles() {
        List<String> files = new ArrayList<>();
        collect(root, "", files);
        Collections.sort(files);
        return files;
    }

    public synchronized boolean exists(String relativePath) throws Exception {
        return resolve(relativePath).exists();
    }

    private File resolve(String relativePath) throws Exception {
        if (relativePath == null || relativePath.trim().isEmpty()) {
            throw new IllegalArgumentException("Path is empty");
        }
        String normalized = relativePath.replace((char) 92, '/');
        if (normalized.startsWith("/") || normalized.matches("^[A-Za-z]:.*")) {
            throw new SecurityException("Absolute paths are not allowed");
        }
        String[] parts = normalized.split("/");
        for (String part : parts) {
            if ("..".equals(part) || ".".equals(part) || part.isEmpty()) {
                throw new SecurityException("Unsafe path: " + relativePath);
            }
        }
        File candidate = new File(root, normalized);
        String rootPath = root.getCanonicalPath() + File.separator;
        String candidatePath = candidate.getCanonicalPath();
        if (!candidatePath.startsWith(rootPath)) {
            throw new SecurityException("Path escapes workspace");
        }
        return candidate;
    }

    private void collect(File directory, String prefix, List<String> output) {
        File[] children = directory.listFiles();
        if (children == null) return;
        for (File child : children) {
            if (child.getName().endsWith(".tmp")) continue;
            String path = prefix.isEmpty() ? child.getName() : prefix + "/" + child.getName();
            if (child.isDirectory()) collect(child, path, output);
            else output.add(path);
        }
    }

    private boolean deleteRecursively(File file) {
        if (file.isDirectory()) {
            File[] children = file.listFiles();
            if (children != null) {
                for (File child : children) if (!deleteRecursively(child)) return false;
            }
        }
        return file.delete();
    }
}
