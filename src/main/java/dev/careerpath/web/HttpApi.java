package dev.careerpath.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.careerpath.Config;
import dev.careerpath.i18n.Lang;
import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.kb.Profession;
import dev.careerpath.llm.AnswerGenerator;
import dev.careerpath.llm.Turn;
import dev.careerpath.service.LangServices;
import dev.careerpath.store.UserStore;
import dev.careerpath.util.Json;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.zip.GZIPOutputStream;
import java.io.ByteArrayOutputStream;
import java.util.regex.Pattern;

/** REST API + static frontend on top of the JDK's built-in HTTP server (virtual threads). */
public final class HttpApi {
    private static final int MAX_BODY = 64 * 1024;
    private static final Pattern CLIENT_ID = Pattern.compile("^[A-Za-z0-9_-]{8,64}$");
    private static final String CSP = "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; "
        + "script-src 'self'; connect-src 'self'; base-uri 'none'; frame-ancestors 'none'";

    record Req(String method, String path, Map<String, String> query, Map<String, String> params,
               String body, String clientId, String ip, Lang lang) {
        Map<String, Object> json() {
            if (body == null || body.isBlank()) throw new ApiException(400, "Request body is required");
            try {
                return Json.parseObject(body);
            } catch (Json.JsonException e) {
                throw new ApiException(400, "Invalid JSON body");
            }
        }

        String requireClient() {
            if (clientId == null) throw new ApiException(400, "Missing or invalid X-Client-Id header");
            return clientId;
        }
    }

    interface Handler { Object handle(Req r) throws Exception; }

    private record Route(String method, String[] segs, Handler handler) {}

    private final Config config;
    private final Map<Lang, LangServices> services;
    private final UserStore store;
    private final AnswerGenerator generator;
    private final StaticFiles statics;
    private final RateLimiter advisorLimit = new RateLimiter(20, 60_000);
    private final List<Route> routes = new ArrayList<>();
    private final long startedAt = System.currentTimeMillis();
    private HttpServer server;

    public HttpApi(Config config, Map<Lang, LangServices> services, UserStore store, AnswerGenerator generator) {
        this.config = config;
        this.services = services;
        this.store = store;
        this.generator = generator;
        this.statics = new StaticFiles(config.staticDir());
        registerRoutes();
    }

    // ------------------------------------------------------------------ routes

    private void registerRoutes() {
        get("/api/health", r -> {
            Map<String, Object> llm = new LinkedHashMap<>();
            llm.put("mode", generator.mode());
            llm.put("model", generator.model());
            llm.put("vertexConfigured", config.vertexEnabled());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("status", "ok");
            m.put("llm", llm);
            m.put("languages", List.of("ru", "en", "he"));
            m.put("professions", svc(r).kb().professions().size());
            m.put("chunks", svc(r).kb().chunks().size());
            m.put("uptimeSec", (System.currentTimeMillis() - startedAt) / 1000);
            return m;
        });

        get("/api/stats", r -> svc(r).catalog().stats());

        get("/api/professions", r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("items", svc(r).catalog().list(r.query().get("category"), r.query().get("q"), r.query().get("sort")));
            return m;
        });

        get("/api/professions/{id}", r -> svc(r).catalog().detail(r.params().get("id")));

        post("/api/advisor", r -> {
            if (!advisorLimit.allow(r.ip())) throw new ApiException(429, Json.str(Json.map(svc(r).kb().meta(), "advisor"), "rateLimit", "Too many requests"));
            Map<String, Object> body = r.json();
            Object q = body.get("question");
            if (!(q instanceof String question)) throw new ApiException(400, "question must be a string");
            return svc(r).advisor().ask(question, parseHistory(body.get("history")));
        });

        get("/api/quiz/questions", r -> Map.of("questions", svc(r).quiz().questions()));

        post("/api/quiz/score", r -> {
            Map<String, Object> body = r.json();
            Object answers = body.get("answers");
            if (!(answers instanceof Map<?, ?>)) throw new ApiException(400, "answers must be an object");
            @SuppressWarnings("unchecked") Map<String, Object> a = (Map<String, Object>) answers;
            boolean exclude = !Boolean.FALSE.equals(body.get("excludeDeclining"));
            Map<String, Object> result = svc(r).quiz().score(a, exclude);
            if (r.clientId() != null && Boolean.TRUE.equals(body.get("save"))) {
                store.addQuizResult(r.clientId(), result);
            }
            return result;
        });

        get("/api/quiz/history", r -> Map.of("items", store.quizHistory(r.requireClient())));

        post("/api/compare", r -> {
            Object ids = r.json().get("ids");
            if (!(ids instanceof List<?> list) || list.size() < 2 || list.size() > 3) {
                throw new ApiException(400, "ids must contain 2 or 3 profession ids");
            }
            List<Profession> out = new ArrayList<>();
            for (Object id : list) {
                if (!(id instanceof String s)) throw new ApiException(400, "ids must be strings");
                out.add(svc(r).kb().find(s).orElseThrow(() -> new ApiException(404, "Profession not found: " + s)));
            }
            return Map.of("items", out);
        });

        post("/api/roadmap", r -> {
            Map<String, Object> body = r.json();
            Object pid = body.get("professionId");
            if (!(pid instanceof String id)) throw new ApiException(400, "professionId must be a string");
            List<String> skills = new ArrayList<>();
            for (Object o : Json.list(body, "skills")) {
                if (o instanceof String s && s.length() <= 120) skills.add(s);
            }
            return svc(r).roadmap().build(id, skills, Json.integer(body, "hoursPerWeek", 10));
        });

        get("/api/saved", r -> {
            List<Map<String, Object>> items = new ArrayList<>();
            for (String id : store.saved(r.requireClient())) svc(r).kb().find(id).ifPresent(p -> items.add(svc(r).catalog().card(p)));
            return Map.of("items", items);
        });

        route("PUT", "/api/saved/{id}", r -> {
            String cid = r.requireClient();
            String id = r.params().get("id");
            svc(r).kb().find(id).orElseThrow(() -> new ApiException(404, "Profession not found"));
            if (!store.save(cid, id)) throw new ApiException(409, "Saved list is full (max 100)");
            return Map.of("saved", store.saved(cid));
        });

        route("DELETE", "/api/saved/{id}", r -> {
            String cid = r.requireClient();
            store.unsave(cid, r.params().get("id"));
            return Map.of("saved", store.saved(cid));
        });
    }

    private LangServices svc(Req r) { return services.get(r.lang()); }

    private static List<Turn> parseHistory(Object h) {
        List<Turn> out = new ArrayList<>();
        if (h == null) return out;
        if (!(h instanceof List<?> list)) throw new ApiException(400, "history must be an array");
        for (Object o : list) {
            if (!(o instanceof Map<?, ?> m) || !(m.get("role") instanceof String role) || !(m.get("text") instanceof String text)) {
                throw new ApiException(400, "history items need string role and text");
            }
            if (!role.equals("user") && !role.equals("assistant")) throw new ApiException(400, "Invalid history role");
            out.add(new Turn(role, text.length() > 2000 ? text.substring(0, 2000) : text));
        }
        return out;
    }

    private void get(String pattern, Handler h) { route("GET", pattern, h); }
    private void post(String pattern, Handler h) { route("POST", pattern, h); }
    private void route(String method, String pattern, Handler h) {
        routes.add(new Route(method, pattern.substring(1).split("/"), h));
    }

    // ------------------------------------------------------------------ lifecycle

    public int start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(config.port()), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", this::handle);
        server.start();
        return server.getAddress().getPort();
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    // ------------------------------------------------------------------ request handling

    private void handle(HttpExchange ex) throws IOException {
        long t0 = System.nanoTime();
        int status = 500;
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        try {
            ex.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            ex.getResponseHeaders().set("Referrer-Policy", "no-referrer");
            ex.getResponseHeaders().set("X-Frame-Options", "DENY");
            if (config.allowedOrigin() != null) {
                ex.getResponseHeaders().set("Access-Control-Allow-Origin", config.allowedOrigin());
                ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, X-Client-Id, X-Lang");
                ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
                ex.getResponseHeaders().set("Vary", "Origin");
            }
            if ("OPTIONS".equals(method)) {
                status = 204;
                ex.sendResponseHeaders(204, -1);
            } else if (path.startsWith("/api/")) {
                status = handleApi(ex, method, path);
            } else if ("GET".equals(method) || "HEAD".equals(method)) {
                status = handleStatic(ex, path);
            } else {
                status = sendJson(ex, 405, Map.of("error", "Method not allowed"));
            }
        } catch (Throwable t) {
            System.err.println("[http] unexpected error on " + method + " " + path + ": " + t);
            try { status = sendJson(ex, 500, Map.of("error", "Internal server error")); } catch (Exception ignored) { }
        } finally {
            ex.close();
            System.out.printf("%s %s -> %d (%d ms)%n", method, path, status, (System.nanoTime() - t0) / 1_000_000);
        }
    }

    private int handleApi(HttpExchange ex, String method, String path) throws IOException {
        String[] segs = path.substring(1).split("/");
        boolean pathMatched = false;
        for (Route route : routes) {
            Map<String, String> params = match(route.segs(), segs);
            if (params == null) continue;
            pathMatched = true;
            if (!route.method().equals(method)) continue;
            try {
                Req req = new Req(method, path, parseQuery(ex.getRequestURI().getRawQuery()), params,
                    readBody(ex), clientId(ex), ip(ex), lang(ex));
                Object result = route.handler().handle(req);
                return sendJson(ex, 200, result);
            } catch (ApiException e) {
                if (e.status() == 429) ex.getResponseHeaders().set("Retry-After", "60");
                return sendJson(ex, e.status(), Map.of("error", e.getMessage()));
            } catch (Exception e) {
                System.err.println("[api] " + method + " " + path + " failed: " + e);
                return sendJson(ex, 500, Map.of("error", "Internal server error"));
            }
        }
        return pathMatched
            ? sendJson(ex, 405, Map.of("error", "Method not allowed"))
            : sendJson(ex, 404, Map.of("error", "Not found"));
    }

    private int handleStatic(HttpExchange ex, String path) throws IOException {
        StaticFiles.Asset a = statics.load(path);
        if (a == null) return sendJson(ex, 404, Map.of("error", "Not found"));
        boolean html = a.contentType().startsWith("text/html");
        ex.getResponseHeaders().set("Content-Type", a.contentType());
        ex.getResponseHeaders().set("Cache-Control", html ? "no-cache" : "public, max-age=300");
        ex.getResponseHeaders().set("Vary", "Accept-Encoding");
        if (html) ex.getResponseHeaders().set("Content-Security-Policy", CSP);
        byte[] bytes = a.bytes();
        String ae = ex.getRequestHeaders().getFirst("Accept-Encoding");
        if (ae != null && ae.contains("gzip") && bytes.length > 1024 && compressible(a.contentType())) {
            bytes = gzipCache.computeIfAbsent(path + "#" + bytes.length, k -> gzip(a.bytes()));
            ex.getResponseHeaders().set("Content-Encoding", "gzip");
        }
        if ("HEAD".equals(ex.getRequestMethod())) {
            ex.sendResponseHeaders(200, -1);
            ex.close();
            return 200;
        }
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
        return 200;
    }

    private final Map<String, byte[]> gzipCache = new ConcurrentHashMap<>();

    private static boolean compressible(String type) {
        return type.startsWith("text/") || type.contains("json") || type.contains("svg");
    }

    private static byte[] gzip(byte[] in) {
        try (ByteArrayOutputStream bos = new ByteArrayOutputStream(); GZIPOutputStream gz = new GZIPOutputStream(bos)) {
            gz.write(in);
            gz.finish();
            return bos.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private int sendJson(HttpExchange ex, int status, Object body) throws IOException {
        byte[] bytes = Json.write(body).getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        if ("HEAD".equals(ex.getRequestMethod())) {
            ex.sendResponseHeaders(status, -1);
            ex.close();
            return status;
        }
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
        return status;
    }

    private static Map<String, String> match(String[] pattern, String[] actual) {
        if (pattern.length != actual.length) return null;
        Map<String, String> params = new LinkedHashMap<>();
        for (int i = 0; i < pattern.length; i++) {
            if (pattern[i].startsWith("{") && pattern[i].endsWith("}")) {
                if (actual[i].isEmpty()) return null;
                params.put(pattern[i].substring(1, pattern[i].length() - 1),
                    URLDecoder.decode(actual[i], StandardCharsets.UTF_8));
            } else if (!pattern[i].equals(actual[i])) {
                return null;
            }
        }
        return params;
    }

    private static Map<String, String> parseQuery(String raw) {
        Map<String, String> q = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return q;
        for (String pair : raw.split("&")) {
            int eq = pair.indexOf('=');
            String k = URLDecoder.decode(eq < 0 ? pair : pair.substring(0, eq), StandardCharsets.UTF_8);
            String v = eq < 0 ? "" : URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
            q.putIfAbsent(k, v);
        }
        return q;
    }

    private static String readBody(HttpExchange ex) throws IOException {
        String m = ex.getRequestMethod();
        if (!m.equals("POST") && !m.equals("PUT")) return null;
        byte[] bytes = ex.getRequestBody().readNBytes(MAX_BODY + 1);
        if (bytes.length > MAX_BODY) throw new ApiException(413, "Request body too large");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static Lang lang(HttpExchange ex) {
        String h = ex.getRequestHeaders().getFirst("X-Lang");
        if (h == null) {
            String raw = ex.getRequestURI().getRawQuery();
            if (raw != null) h = parseQuery(raw).get("lang");
        }
        return Lang.parse(h, Lang.DEFAULT);
    }

    private static String clientId(HttpExchange ex) {
        String id = ex.getRequestHeaders().getFirst("X-Client-Id");
        return (id != null && CLIENT_ID.matcher(id).matches()) ? id : null;
    }

    private String ip(HttpExchange ex) {
        if (config.trustProxy()) {
            String xff = ex.getRequestHeaders().getFirst("X-Forwarded-For");
            if (xff != null && !xff.isBlank()) return xff.split(",")[0].trim();
        }
        return ex.getRemoteAddress().getAddress().getHostAddress();
    }
}
