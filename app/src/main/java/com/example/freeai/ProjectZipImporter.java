package com.example.freeai;

import android.content.ContentResolver;
import android.net.Uri;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Safely imports text source files from a project ZIP into the app-private workspace. */
public final class ProjectZipImporter {
    private static final int MAX_FILES = 800;
    private static final int MAX_FILE_BYTES = 2 * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 30L * 1024L * 1024L;

    private ProjectZipImporter() { }

    public static int importTextFiles(ContentResolver resolver, Uri uri,
                                      WorkspaceFileManager workspace) throws Exception {
        int imported = 0;
        long total = 0;
        try (InputStream raw = resolver.openInputStream(uri)) {
            if (raw == null) throw new IllegalArgumentException("Không đọc được ZIP");
            try (ZipInputStream zip = new ZipInputStream(new BufferedInputStream(raw))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (entry.isDirectory()) continue;
                    String path = normalize(entry.getName());
                    if (!isTextSource(path)) continue;
                    if (++imported > MAX_FILES) throw new IllegalArgumentException("ZIP có quá nhiều tệp văn bản");
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buffer = new byte[8192];
                    int count, fileBytes = 0;
                    while ((count = zip.read(buffer)) != -1) {
                        fileBytes += count;
                        total += count;
                        if (fileBytes > MAX_FILE_BYTES) throw new IllegalArgumentException("Tệp vượt giới hạn 2 MB: " + path);
                        if (total > MAX_TOTAL_BYTES) throw new IllegalArgumentException("Tổng dữ liệu vượt giới hạn 30 MB");
                        out.write(buffer, 0, count);
                    }
                    workspace.writeText(path, new String(out.toByteArray(), StandardCharsets.UTF_8));
                    zip.closeEntry();
                }
            }
        }
        return imported;
    }

    private static String normalize(String raw) {
        String path = raw == null ? "" : raw.replace('\\', '/');
        while (path.startsWith("./")) path = path.substring(2);
        if (path.startsWith("/") || path.matches("^[A-Za-z]:.*")) {
            throw new SecurityException("Đường dẫn tuyệt đối trong ZIP không được phép");
        }
        for (String part : path.split("/")) {
            if ("..".equals(part) || ".".equals(part)) {
                throw new SecurityException("ZIP chứa đường dẫn không an toàn");
            }
        }
        if (path.trim().isEmpty()) throw new SecurityException("Tên tệp trống");
        return path;
    }

    private static boolean isTextSource(String path) {
        String lower = path.toLowerCase(Locale.ROOT);
        // Do not import common local credentials or signing material into the agent workspace.
        String[] sensitive = {".env", "secret", "credential", "password", "keystore", "signing",
            "local.properties", "gradle.properties", "google-services.json", ".npmrc", ".netrc",
            ".pem", ".p12", ".pfx", ".jks", ".key", ".crt", ".cer", ".der", ".p8",
            ".mobileprovision", ".ssh", "id_rsa", "id_ed25519", "authorized_keys",
            "known_hosts", "private_key", "service-account", "service_account",
            "firebase-adminsdk", "client_secret", "api_key", "apikey", "oauth"};
        for (String marker : sensitive) if (lower.contains(marker)) return false;
        if (lower.equals("dockerfile") || lower.endsWith("/dockerfile")
            || lower.equals("makefile") || lower.endsWith("/makefile")) return true;
        String[] extensions = {".java", ".kt", ".kts", ".xml", ".gradle", ".properties",
            ".json", ".md", ".txt", ".yml", ".yaml", ".pro", ".toml", ".sh", ".py",
            ".js", ".jsx", ".ts", ".tsx", ".css", ".html", ".sql", ".c", ".cc", ".cpp",
            ".h", ".hpp", ".go", ".rs", ".swift", ".dart", ".rb", ".php", ".cs",
            ".scala", ".vue", ".svelte", ".proto", ".graphql"};
        for (String ext : extensions) if (lower.endsWith(ext)) return true;
        return false;
    }
}
