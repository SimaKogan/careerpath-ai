package dev.careerpath;

import java.nio.file.Path;
import java.util.Map;

/**
 * Runtime configuration, read from environment variables.
 *
 * PORT             HTTP port (default 8080)
 * DATA_DIR         where user data is stored (default ./data)
 * STATIC_DIR       serve the frontend from this folder instead of the classpath (dev only)
 * ALLOWED_ORIGIN   CORS origin allowed to call the API (default: none, same-origin only)
 * GCP_PROJECT      enables Vertex AI Gemini when set
 * GCP_LOCATION     Vertex AI region (default us-central1)
 * GEMINI_MODEL     model id (default gemini-2.5-flash)
 * VERTEX_BASE_URL  override the Vertex endpoint (tests, proxies)
 * TRUST_PROXY      "true" to use X-Forwarded-For for rate limiting (behind a reverse proxy)
 */
public record Config(int port, Path dataDir, String staticDir, String allowedOrigin,
                     String gcpProject, String gcpLocation, String geminiModel,
                     String vertexBaseUrl, boolean trustProxy, Map<String, String> env) {

    public static Config fromEnv(Map<String, String> env) {
        return new Config(
            Integer.parseInt(env.getOrDefault("PORT", "8080")),
            Path.of(env.getOrDefault("DATA_DIR", "data")),
            blankToNull(env.get("STATIC_DIR")),
            blankToNull(env.get("ALLOWED_ORIGIN")),
            blankToNull(env.get("GCP_PROJECT")),
            env.getOrDefault("GCP_LOCATION", "us-central1"),
            env.getOrDefault("GEMINI_MODEL", "gemini-2.5-flash"),
            blankToNull(env.get("VERTEX_BASE_URL")),
            "true".equalsIgnoreCase(env.getOrDefault("TRUST_PROXY", "false")),
            env);
    }

    public boolean vertexEnabled() { return gcpProject != null; }

    private static String blankToNull(String s) { return (s == null || s.isBlank()) ? null : s.trim(); }
}
