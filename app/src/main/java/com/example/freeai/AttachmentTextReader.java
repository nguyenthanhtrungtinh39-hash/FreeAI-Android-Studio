package com.example.freeai;

import android.content.ContentResolver;
import android.content.Context;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Reads small, explicitly recognized text attachments for chat context. */
public final class AttachmentTextReader {
    private static final int MAX_BYTES = 48 * 1024;
    private static final int MAX_CHARS = 12000;

    private AttachmentTextReader() { }

    static boolean isSupportedTextFile(String displayName, String mimeType) {
        String name = displayName == null ? "" : displayName.toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String extension = dot >= 0 ? name.substring(dot + 1) : "";
        String[] allowed = {
            "txt", "md", "markdown", "java", "kt", "kts", "xml", "json",
            "yaml", "yml", "csv", "properties", "gradle", "py", "js", "ts",
            "html", "css", "sh", "sql", "log", "toml", "c", "cc", "cpp",
            "h", "hpp", "go", "rs", "swift", "dart"
        };
        for (String item : allowed) if (item.equals(extension)) return true;
        if (mimeType == null) return false;
        String mime = mimeType.toLowerCase(Locale.ROOT);
        return mime.startsWith("text/")
            || mime.equals("application/json")
            || mime.equals("application/xml")
            || mime.equals("application/yaml")
            || mime.equals("application/x-yaml");
    }

    public static String readText(Context context, Uri uri, String displayName) throws IOException {
        if (context == null || uri == null) throw new IllegalArgumentException("Attachment is missing");
        ContentResolver resolver = context.getContentResolver();
        String mime = resolver.getType(uri);
        if (!isSupportedTextFile(displayName, mime)) {
            throw new IOException("Định dạng này không phải tệp văn bản được hỗ trợ");
        }

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) throw new IOException("Không mở được tệp đính kèm");
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > MAX_BYTES) {
                    throw new IOException("Tệp vượt giới hạn 48 KB cho ngữ cảnh chat");
                }
                output.write(buffer, 0, count);
            }
        }
        byte[] bytes = output.toByteArray();
        for (byte value : bytes) {
            if (value == 0) throw new IOException("Tệp có vẻ là dữ liệu nhị phân, không thể đọc như văn bản");
        }
        String content = new String(bytes, StandardCharsets.UTF_8);
        if (content.length() > MAX_CHARS) content = content.substring(0, MAX_CHARS);
        return content;
    }
}
