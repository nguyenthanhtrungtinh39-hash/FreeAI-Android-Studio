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

public final class OpenAiCompatibleProvider implements ModelProvider {
    private final String endpoint;
    private final String model;
    private final String bearerToken;

    public OpenAiCompatibleProvider(String endpoint, String model) {
        this(endpoint, model, "");
    }

    public OpenAiCompatibleProvider(String endpoint, String model, String bearerToken) {
        if (endpoint == null || !endpoint.startsWith("https://")) {
            throw new IllegalArgumentException("Endpoint phải dùng HTTPS");
        }
        this.endpoint = endpoint;
        this.model = model;
        this.bearerToken = bearerToken == null ? "" : bearerToken.trim();
    }
    @Override public String getId() { return "self-hosted-openai-compatible"; }
    @Override public String getDisplayName() { return "PYZ self-hosted · " + model; }
    @Override public boolean isReady() { return endpoint.startsWith("https://"); }
    @Override public boolean supportsParallelRequests() { return true; }

    @Override
    public String generate(String systemPrompt, List<ChatTurn> conversation,
                           CancellationToken cancellationToken) throws Exception {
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
            if (!bearerToken.isEmpty())
                connection.setRequestProperty("Authorization", "Bearer " + bearerToken);
            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content", systemPrompt));
            if (conversation != null) {
                for (ChatTurn turn : conversation) {
                    if (turn == null) continue;
                    String role = turn.getRole().name().toLowerCase(java.util.Locale.ROOT);
                    if (!"user".equals(role) && !"assistant".equals(role)) role = "user";
                    messages.put(new JSONObject().put("role", role).put("content", turn.getContent()));
                }
            }
            JSONObject body = new JSONObject().put("model", model).put("messages", messages)
                .put("temperature", 0.2).put("max_tokens", 1024).put("stream", false);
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
                throw new IllegalStateException("Server HTTP " + status + ": "
                    + response.substring(0, Math.min(500, response.length())));
            JSONObject responseJson = new JSONObject(response.toString());
            JSONArray choices = responseJson.optJSONArray("choices");
            if (choices == null || choices.length() == 0)
                throw new IllegalStateException("Server response has no choices");
            JSONObject message = choices.getJSONObject(0).optJSONObject("message");
            String answer = message == null ? "" : message.optString("content", "");
            if (answer.trim().isEmpty()) throw new IllegalStateException("Server returned empty answer");
            JSONArray toolTrace = responseJson.optJSONArray("pyz_tool_trace");
            if (toolTrace != null && toolTrace.length() > 0) {
                StringBuilder traceText = new StringBuilder("\n\n[PYZ đã thử công cụ: ");
                for (int i = 0; i < toolTrace.length(); i++) {
                    if (i > 0) traceText.append(", ");
                    JSONObject item = toolTrace.optJSONObject(i);
                    if (item == null) {
                        traceText.append("invalid");
                        continue;
                    }
                    traceText.append(item.optString("name", "unknown"));
                    traceText.append(item.optBoolean("ok", false) ? " · OK" : " · lỗi");
                }
                traceText.append("]");
                answer = answer.trim() + traceText;
            }
            return answer.trim();
        } finally {
            connection.disconnect();
        }
    }
}
