package dev.careerpath.web;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

/** Serves the built frontend from the classpath (production) or a folder (development). */
final class StaticFiles {
    private static final Map<String, String> TYPES = Map.ofEntries(
        Map.entry("html", "text/html; charset=utf-8"),
        Map.entry("js", "text/javascript; charset=utf-8"),
        Map.entry("css", "text/css; charset=utf-8"),
        Map.entry("json", "application/json; charset=utf-8"),
        Map.entry("svg", "image/svg+xml"),
        Map.entry("png", "image/png"),
        Map.entry("ico", "image/x-icon"),
        Map.entry("txt", "text/plain; charset=utf-8"),
        Map.entry("map", "application/json"));

    record Asset(byte[] bytes, String contentType, boolean immutable) {}

    private final String dir;

    StaticFiles(String dir) { this.dir = dir; }

    /** @return the asset, or null if it does not exist. Unknown extension-less paths fall back to index.html. */
    Asset load(String urlPath) throws IOException {
        String p = urlPath.equals("/") ? "/index.html" : urlPath;
        if (p.contains("..") || p.contains("\\") || p.contains("\0")) return null;
        Asset a = read(p);
        if (a == null && !p.substring(p.lastIndexOf('/') + 1).contains(".")) a = read("/index.html");
        return a;
    }

    private Asset read(String p) throws IOException {
        byte[] bytes;
        if (dir != null) {
            Path root = Path.of(dir).toAbsolutePath().normalize();
            Path f = root.resolve(p.substring(1)).normalize();
            if (!f.startsWith(root) || !Files.isRegularFile(f)) return null;
            bytes = Files.readAllBytes(f);
        } else {
            try (InputStream in = StaticFiles.class.getResourceAsStream("/static" + p)) {
                if (in == null) return null;
                bytes = in.readAllBytes();
            }
        }
        String ext = p.contains(".") ? p.substring(p.lastIndexOf('.') + 1).toLowerCase() : "";
        return new Asset(bytes, TYPES.getOrDefault(ext, "application/octet-stream"), p.startsWith("/assets/"));
    }
}
