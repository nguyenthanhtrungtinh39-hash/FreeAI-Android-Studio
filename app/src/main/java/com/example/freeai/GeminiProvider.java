package com.example.freeai;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** Google Gemini generateContent provider. API keys are supplied from encrypted local storage. */
public final class GeminiProvider implements ModelProvider {
    private final String endpoint;
    private final String model;
    private final String apiKey;

    public GeminiProvider(String endpoint, String model, String apiKey) {
        if (endpoint == null || !endpoint.startsWith("https://")
                || !endpoint.contains("generativelanguage.googleapis.com")) {
            throw new IllegalArgumentException("Gemini endpoint HTTPS không hợp lệ");
        }
        this.endpoint = endpoint;
        this.model = model == null || model.trim().isEmpty() ? "gemini-flash-latest" : model.trim();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
    }

    @Override public String getId() { return "google-gemini"; }
    @Override public String getDisplayName() { return "Google Gemini · " + model; }
    @Override public boolean isReady() { return !apiKey.isEmpty(); }

    @Override
    public String generate(String systemPrompt, List<ChatTurn> conversation,
                           CancellationToken cancellationToken) throws Exception {
        if (apiKey.isEmpty()) throw new IllegalStateException("Chưa lưu API key Gemini. Mở Models → Google Gemini.");
        if (cancellationToken != null && cancellationToken.isCancellationRequested())
            throw new InterruptedException("Request cancelled");

        HttpURLConnection connection = (HttpURLConnection) new URL(endpoint).openConnection();
        try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(120000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("x-goog-api-key", apiKey);

            JSONObject body = new JSONObject();
            if (systemPrompt != null && !systemPrompt.trim().isEmpty()) {
                body.put("systemInstruction", new JSONObject().put("parts",
                    new JSONArray().put(new JSONObject().put("text", systemPrompt))));
            }
            JSONArray contents = new JSONArray();
            if (conversation != null) {
                for (ChatTurn turn : conversation) {
                    if (turn == null) continue;
                    String role = turn.getRole() == ChatTurn.Role.ASSISTANT ? "model" : "user";
                    contents.put(new JSONObject().put("role", role).put("parts",
                        new JSONArray().put(new JSONObject().put("text", turn.getContent()))));
                }
            }
            if (contents.length() == 0)
                throw new IllegalArgumentException("Gemini cần ít nhất một tin nhắn người dùng");
            body.put("contents", contents);
            byte[] payload = body.toString().getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream out = connection.getOutputStream()) { out.write(payload); }

            if (cancellationToken != null && cancellationToken.isCancellationRequested())
                throw new InterruptedException("Request cancelled");
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                ? connection.getInputStream() : connection.getErrorStream();
            StringBuilder response = new StringBuilder();
            if (stream != null) {
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                }
            }
            if (status < 200 || status >= 300)
                throw new IllegalStateException("Gemini HTTP " + status + ": "
                    + response.substring(0, Math.min(600, response.length())));
            JSONObject root = new JSONObject(response.toString());
            JSONArray candidates = root.optJSONArray("candidates");
            if (candidates == null || candidates.length() == 0)
                throw new IllegalStateException("Gemini không trả về candidates");
            JSONObject candidate = candidates.getJSONObject(0);
            JSONObject content = candidate.optJSONObject("content");
            JSONArray parts = content == null ? null : content.optJSONArray("parts");
            StringBuilder answer = new StringBuilder();
            if (parts != null) {
                for (int i = 0; i < parts.length(); i++) {
                    String partText = parts.getJSONObject(i).optString("text", "");
                    if (!partText.isEmpty()) {
                        if (answer.length() > 0) answer.append("\n");
                        answer.append(partText);
                    }
                }
            }
            if (answer.toString().trim().isEmpty())
                throw new IllegalStateException("Gemini trả về câu trả lời rỗng");
            return answer.toString().trim();
        } finally {
            connection.disconnect();
        }
    }
}
