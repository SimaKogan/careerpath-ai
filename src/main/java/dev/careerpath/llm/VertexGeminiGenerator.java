package dev.careerpath.llm;

import dev.careerpath.rag.Hit;
import dev.careerpath.util.Json;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Grounded generation with Gemini on Vertex AI (REST, generateContent).
 * The prompt contains only retrieved passages; the model is instructed to cite
 * them as [n] and to refuse to answer beyond the context.
 */
public final class VertexGeminiGenerator implements AnswerGenerator {
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String endpoint;
    private final String model;
    private final AccessTokenProvider tokens;

    public VertexGeminiGenerator(String baseUrl, String project, String location, String model, AccessTokenProvider tokens) {
        String base = (baseUrl == null || baseUrl.isBlank())
            ? "https://" + location + "-aiplatform.googleapis.com" : baseUrl.replaceAll("/+$", "");
        this.endpoint = base + "/v1/projects/" + project + "/locations/" + location
            + "/publishers/google/models/" + model + ":generateContent";
        this.model = model;
        this.tokens = tokens;
    }

    @Override
    public Answer generate(String question, List<Hit> context, List<Turn> history, GenLocale loc) throws Exception {
        String body = Json.write(buildRequest(question, context, history, loc));
        HttpRequest req = HttpRequest.newBuilder(URI.create(endpoint))
            .timeout(Duration.ofSeconds(25))
            .header("Authorization", "Bearer " + tokens.token())
            .header("Content-Type", "application/json; charset=utf-8")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (resp.statusCode() != 200) {
            String b = resp.body() == null ? "" : resp.body();
            throw new IOException("Vertex AI returned HTTP " + resp.statusCode() + ": " + b.substring(0, Math.min(300, b.length())));
        }
        return new Answer(parseText(resp.body()), mode(), model, null);
    }

    static Map<String, Object> buildRequest(String question, List<Hit> context, List<Turn> history, GenLocale loc) {
        StringBuilder ctx = new StringBuilder(loc.contextLabel()).append(":\n");
        for (int i = 0; i < context.size(); i++) {
            var c = context.get(i).chunk();
            ctx.append('[').append(i + 1).append("] (").append(c.title()).append(" · ").append(c.sectionLabel()).append(") ")
                .append(c.text()).append('\n');
        }
        ctx.append("\n").append(loc.questionLabel()).append(": ").append(question);

        List<Object> contents = new ArrayList<>();
        for (Turn t : history) {
            String txt = t.text().length() > 600 ? t.text().substring(0, 600) : t.text();
            contents.add(content("assistant".equals(t.role()) ? "model" : "user", txt));
        }
        contents.add(content("user", ctx.toString()));

        Map<String, Object> req = new LinkedHashMap<>();
        req.put("systemInstruction", Map.of("parts", List.of(Map.of("text", loc.systemPrompt()))));
        req.put("contents", contents);
        req.put("generationConfig", Map.of("temperature", 0.3, "maxOutputTokens", 900));
        return req;
    }

    private static Map<String, Object> content(String role, String text) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("role", role);
        m.put("parts", List.of(Map.of("text", text)));
        return m;
    }

    @SuppressWarnings("unchecked")
    static String parseText(String responseBody) throws IOException {
        Map<String, Object> root = Json.parseObject(responseBody);
        List<Object> cands = Json.list(root, "candidates");
        if (cands.isEmpty()) throw new IOException("Vertex AI returned no candidates");
        Map<String, Object> first = (Map<String, Object>) cands.get(0);
        List<Object> parts = Json.list(Json.map(first, "content"), "parts");
        StringBuilder sb = new StringBuilder();
        for (Object p : parts) {
            if (p instanceof Map<?, ?> pm && pm.get("text") instanceof String s) sb.append(s);
        }
        String text = sb.toString().trim();
        if (text.isEmpty()) throw new IOException("Vertex AI returned an empty answer (finishReason="
            + Json.str(first, "finishReason", "?") + ")");
        return text;
    }

    @Override public String mode() { return "vertex-ai"; }
    @Override public String model() { return model; }
}
