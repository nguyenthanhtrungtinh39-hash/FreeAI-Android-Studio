package com.example.freeai;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Bundled, attributed snapshot of OpenAI-compatible free-tier provider metadata. */
public final class ProviderCatalog {
    private ProviderCatalog() { }

    public static JSONArray loadOpenAiCompatible(Context context) throws Exception {
        try (InputStream input = context.getAssets().open("free_ai_providers.json");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            JSONObject root = new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8));
            JSONArray providers = root.optJSONArray("providers");
            return providers == null ? new JSONArray() : providers;
        }
    }
}
