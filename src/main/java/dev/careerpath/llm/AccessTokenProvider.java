package dev.careerpath.llm;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Resolves an OAuth access token for Vertex AI, in this order:
 * 1. VERTEX_ACCESS_TOKEN environment variable (useful for quick tests),
 * 2. the GCE/Cloud Run metadata server (when running on Google Cloud),
 * 3. `gcloud auth print-access-token` (local development after `gcloud auth login`
 *    or `gcloud auth application-default login`).
 * Tokens from 2 and 3 are cached for 45 minutes.
 */
public class AccessTokenProvider {
    private static final long TTL_MS = 45 * 60 * 1000L;

    private final String fixed;
    private String cached;
    private long cachedAt;

    public AccessTokenProvider(Map<String, String> env) {
        String t = env.get("VERTEX_ACCESS_TOKEN");
        this.fixed = (t == null || t.isBlank()) ? null : t.trim();
    }

    public synchronized String token() throws IOException {
        if (fixed != null) return fixed;
        long now = System.currentTimeMillis();
        if (cached != null && now - cachedAt < TTL_MS) return cached;

        String t = fromMetadataServer();
        if (t == null) t = fromGcloud();
        if (t == null || t.isBlank()) {
            throw new IOException("No Google credentials: set VERTEX_ACCESS_TOKEN, run on Google Cloud, or run `gcloud auth login`");
        }
        cached = t.trim();
        cachedAt = now;
        return cached;
    }

    private String fromMetadataServer() {
        try {
            HttpClient c = HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
            HttpRequest r = HttpRequest.newBuilder(URI.create(
                    "http://metadata.google.internal/computeMetadata/v1/instance/service-account/default/token"))
                .header("Metadata-Flavor", "Google").timeout(Duration.ofSeconds(2)).build();
            HttpResponse<String> resp = c.send(r, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() != 200) return null;
            var obj = dev.careerpath.util.Json.parseObject(resp.body());
            Object tok = obj.get("access_token");
            return tok instanceof String s ? s : null;
        } catch (Exception e) {
            return null;
        }
    }

    private String fromGcloud() {
        try {
            Process p = new ProcessBuilder("gcloud", "auth", "print-access-token").redirectErrorStream(false).start();
            if (!p.waitFor(15, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            if (p.exitValue() != 0) return null;
            return new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).trim();
        } catch (Exception e) {
            return null;
        }
    }
}
