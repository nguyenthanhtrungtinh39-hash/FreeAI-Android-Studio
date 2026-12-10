package com.example.freeai;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/** Strict parser for model-proposed workspace replacements. */
public final class WorkspacePatchParser {
    private WorkspacePatchParser() { }

    public static List<WorkspacePatchApplier.Change> parse(
        String raw, Map<String, String> originals
    ) throws Exception {
        if (raw == null || originals == null || originals.isEmpty()) {
            throw new IllegalArgumentException("Patch output and original files are required");
        }
        JSONObject root = new JSONObject(stripCodeFence(raw));
        if (root.has("error")) {
            throw new IllegalStateException(root.optString("error", "Model refused the patch"));
        }
        if (root.length() != 1 || !root.has("changes")) {
            throw new IllegalArgumentException("Model did not return the required JSON patch");
        }
        JSONArray array = root.getJSONArray("changes");
        if (array.length() != originals.size()) {
            throw new IllegalArgumentException("Patch file count does not match the requested files");
        }

        Set<String> seen = new HashSet<>();
        List<WorkspacePatchApplier.Change> changes = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.getJSONObject(i);
            if (item.length() != 2 || !item.has("path") || !item.has("replacement")) {
                throw new IllegalArgumentException("Each change must contain only path and replacement");
            }
            String path = WorkspacePatchApplier.validatePath(item.getString("path"));
            if (!originals.containsKey(path)) {
                throw new SecurityException("Model proposed a file outside the approved list: " + path);
            }
            if (!seen.add(path)) {
                throw new IllegalArgumentException("Model repeated a file path: " + path);
            }
            changes.add(new WorkspacePatchApplier.Change(
                path, originals.get(path), item.getString("replacement")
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
}
