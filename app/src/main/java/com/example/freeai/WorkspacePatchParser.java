package com.example.freeai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Strict, dependency-free parser for model-proposed workspace replacements. */
public final class WorkspacePatchParser {
    private static final int MAX_JSON_CHARS = 10 * 1024 * 1024;
    private static final int MAX_JSON_DEPTH = 12;
    private static final int MAX_JSON_STRING_CHARS = 2 * 1024 * 1024;

    private WorkspacePatchParser() { }

    public static List<WorkspacePatchApplier.Change> parse(
        String raw, Map<String, String> originals
    ) throws Exception {
        if (raw == null || originals == null || originals.isEmpty()) {
            throw new IllegalArgumentException("Patch output and original files are required");
        }
        String json = stripCodeFence(raw);
        if (json.length() > MAX_JSON_CHARS) {
            throw new IllegalArgumentException("Patch JSON exceeds 10 MiB");
        }
        Object parsed = new JsonReader(json).parseDocument();
        if (!(parsed instanceof Map)) {
            throw new IllegalArgumentException("Patch root must be a JSON object");
        }
        Map<?, ?> root = (Map<?, ?>) parsed;
        if (root.containsKey("error")) {
            Object error = root.get("error");
            throw new IllegalStateException(
                error instanceof String ? (String) error : "Model refused the patch"
            );
        }
        if (root.size() != 1 || !root.containsKey("changes")) {
            throw new IllegalArgumentException("Model did not return the required JSON patch");
        }
        Object rawChanges = root.get("changes");
        if (!(rawChanges instanceof List)) {
            throw new IllegalArgumentException("Patch changes must be a JSON array");
        }
        List<?> array = (List<?>) rawChanges;
        if (array.size() != originals.size()) {
            throw new IllegalArgumentException("Patch file count does not match the requested files");
        }

        Set<String> seen = new HashSet<>();
        List<WorkspacePatchApplier.Change> changes = new ArrayList<>();
        for (Object rawItem : array) {
            if (!(rawItem instanceof Map)) {
                throw new IllegalArgumentException("Each patch change must be a JSON object");
            }
            Map<?, ?> item = (Map<?, ?>) rawItem;
            if (item.size() != 2 || !item.containsKey("path") || !item.containsKey("replacement")) {
                throw new IllegalArgumentException("Each change must contain only path and replacement");
            }
            Object rawPath = item.get("path");
            Object rawReplacement = item.get("replacement");
            if (!(rawPath instanceof String) || !(rawReplacement instanceof String)) {
                throw new IllegalArgumentException("Patch path and replacement must be strings");
            }
            String path = WorkspacePatchApplier.validatePath((String) rawPath);
            if (!originals.containsKey(path)) {
                throw new SecurityException("Model proposed a file outside the approved list: " + path);
            }
            if (!seen.add(path)) {
                throw new IllegalArgumentException("Model repeated a file path: " + path);
            }
            changes.add(new WorkspacePatchApplier.Change(
                path, originals.get(path), (String) rawReplacement
            ));
        }
        if (seen.size() != originals.size()) {
            throw new IllegalArgumentException("Patch omitted one or more requested files");
        }
        return changes;
    }

    private static String stripCodeFence(String value) {
        String out = value.trim();
        if (out.startsWith("```")) {
            int first = out.indexOf('\n');
            if (first >= 0) out = out.substring(first + 1);
            int last = out.lastIndexOf("```");
            if (last >= 0) out = out.substring(0, last);
        }
        return out.trim();
    }

    private static final class JsonReader {
        private final String source;
        private int index;

        JsonReader(String source) { this.source = source; }

        Object parseDocument() {
            skipWhitespace();
            Object value = parseValue(0);
            skipWhitespace();
            if (index != source.length()) fail("Unexpected content after JSON value");
            return value;
        }

        private Object parseValue(int depth) {
            if (depth > MAX_JSON_DEPTH) fail("JSON nesting is too deep");
            skipWhitespace();
            if (index >= source.length()) return fail("Unexpected end of JSON");
            char c = source.charAt(index);
            if (c == '{') return parseObject(depth + 1);
            if (c == '[') return parseArray(depth + 1);
            if (c == '"') return parseString();
            if (c == 't') return parseLiteral("true", Boolean.TRUE);
            if (c == 'f') return parseLiteral("false", Boolean.FALSE);
            if (c == 'n') return parseLiteral("null", null);
            if (c == '-' || (c >= '0' && c <= '9')) return parseNumber();
            return fail("Unexpected JSON token");
        }

        private Map<String, Object> parseObject(int depth) {
            expect('{');
            skipWhitespace();
            Map<String, Object> object = new LinkedHashMap<>();
            if (take('}')) return object;
            while (true) {
                skipWhitespace();
                if (index >= source.length() || source.charAt(index) != '"') {
                    return fail("JSON object key must be a string");
                }
                String key = parseString();
                if (object.containsKey(key)) fail("Duplicate JSON object key");
                if (object.size() >= 32) fail("JSON object has too many keys");
                skipWhitespace();
                expect(':');
                object.put(key, parseValue(depth));
                skipWhitespace();
                if (take('}')) return object;
                expect(',');
            }
        }

        private List<Object> parseArray(int depth) {
            expect('[');
            skipWhitespace();
            List<Object> array = new ArrayList<>();
            if (take(']')) return array;
            while (true) {
                if (array.size() >= 20) fail("JSON array has too many elements");
                array.add(parseValue(depth));
                skipWhitespace();
                if (take(']')) return array;
                expect(',');
            }
        }

        private String parseString() {
            expect('"');
            StringBuilder value = new StringBuilder();
            while (index < source.length()) {
                char c = source.charAt(index++);
                if (c == '"') {
                    if (value.length() > MAX_JSON_STRING_CHARS) {
                        return fail("JSON string exceeds 2 MiB");
                    }
                    return value.toString();
                }
                if (c < 0x20) return fail("Unescaped control character in JSON string");
                if (c != '\\') {
                    value.append(c);
                    continue;
                }
                if (index >= source.length()) return fail("Incomplete JSON escape");
                char escape = source.charAt(index++);
                switch (escape) {
                    case '"': value.append('"'); break;
                    case '\\': value.append('\\'); break;
                    case '/': value.append('/'); break;
                    case 'b': value.append('\b'); break;
                    case 'f': value.append('\f'); break;
                    case 'n': value.append('\n'); break;
                    case 'r': value.append('\r'); break;
                    case 't': value.append('\t'); break;
                    case 'u':
                        if (index + 4 > source.length()) return fail("Incomplete Unicode escape");
                        int code = 0;
                        for (int i = 0; i < 4; i++) {
                            int digit = hexDigit(source.charAt(index++));
                            if (digit < 0) return fail("Invalid Unicode escape");
                            code = (code << 4) | digit;
                        }
                        value.append((char) code);
                        break;
                    default: return fail("Invalid JSON escape");
                }
            }
            return fail("Unterminated JSON string");
        }

        private Object parseNumber() {
            int start = index;
            if (take('-') && index >= source.length()) return fail("Incomplete JSON number");
            if (take('0')) {
                if (index < source.length() && isDigit(source.charAt(index))) {
                    return fail("Leading zero in JSON number");
                }
            } else {
                if (index >= source.length() || source.charAt(index) < '1' || source.charAt(index) > '9') {
                    return fail("Invalid JSON number");
                }
                while (index < source.length() && isDigit(source.charAt(index))) index++;
            }
            if (take('.')) {
                int fractionStart = index;
                while (index < source.length() && isDigit(source.charAt(index))) index++;
                if (fractionStart == index) return fail("Invalid JSON fraction");
            }
            if (take('e') || take('E')) {
                if (!take('+')) take('-');
                int exponentStart = index;
                while (index < source.length() && isDigit(source.charAt(index))) index++;
                if (exponentStart == index) return fail("Invalid JSON exponent");
            }
            if (index - start > 128) return fail("JSON number is too long");
            try {
                return new BigDecimal(source.substring(start, index));
            } catch (NumberFormatException e) {
                return fail("Invalid JSON number");
            }
        }

        private Object parseLiteral(String literal, Object value) {
            if (!source.regionMatches(index, literal, 0, literal.length())) {
                return fail("Invalid JSON literal");
            }
            index += literal.length();
            return value;
        }

        private void skipWhitespace() {
            while (index < source.length()) {
                char c = source.charAt(index);
                if (c == ' ' || c == '\n' || c == '\r' || c == '\t') index++;
                else break;
            }
        }

        private boolean take(char expected) {
            if (index < source.length() && source.charAt(index) == expected) {
                index++;
                return true;
            }
            return false;
        }

        private void expect(char expected) {
            if (!take(expected)) fail("Expected '" + expected + "'");
        }

        private static boolean isDigit(char c) { return c >= '0' && c <= '9'; }

        private static int hexDigit(char c) {
            if (c >= '0' && c <= '9') return c - '0';
            if (c >= 'a' && c <= 'f') return c - 'a' + 10;
            if (c >= 'A' && c <= 'F') return c - 'A' + 10;
            return -1;
        }

        private <T> T fail(String message) {
            throw new IllegalArgumentException(message + " at JSON offset " + index);
        }
    }
}
