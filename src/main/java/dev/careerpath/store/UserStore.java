package dev.careerpath.store;

import dev.careerpath.util.Json;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tiny file-backed store keyed by an anonymous client id (generated in the browser).
 * Holds saved professions and quiz history. Writes are atomic (temp file + move).
 */
public final class UserStore {
    private static final int MAX_CLIENTS = 10_000;
    private static final int MAX_SAVED = 100;
    private static final int MAX_QUIZ_HISTORY = 20;

    private final Path file;
    private final Map<String, Object> clients = new LinkedHashMap<>();

    private boolean persistWarned;

    public UserStore(Path dataDir) {
        Path dir = dataDir;
        try {
            Files.createDirectories(dir);
            if (!Files.isWritable(dir)) throw new IOException("not writable");
        } catch (IOException e) {
            // Read-only or foreign-owned volume (common in containers): keep working with a temp dir
            try {
                dir = Files.createTempDirectory("careerpath-data");
                System.err.println("[store] " + dataDir + " is not writable, using " + dir + " (data is not durable)");
            } catch (IOException e2) {
                throw new IllegalStateException("Cannot create data dir " + dataDir, e2);
            }
        }
        this.file = dir.resolve("store.json");
        load();
    }

    @SuppressWarnings("unchecked")
    private void load() {
        if (!Files.exists(file)) return;
        try {
            Map<String, Object> root = Json.parseObject(Files.readString(file, StandardCharsets.UTF_8));
            clients.putAll(Json.map(root, "clients"));
        } catch (Exception e) {
            System.err.println("[store] could not read " + file + ", starting empty: " + e.getMessage());
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> client(String id, boolean create) {
        Object c = clients.get(id);
        if (c instanceof Map<?, ?> m) return (Map<String, Object>) m;
        if (!create) return null;
        if (clients.size() >= MAX_CLIENTS) throw new IllegalStateException("Store is full");
        Map<String, Object> fresh = new LinkedHashMap<>();
        fresh.put("saved", new ArrayList<Object>());
        fresh.put("quiz", new ArrayList<Object>());
        clients.put(id, fresh);
        return fresh;
    }

    public synchronized List<String> saved(String clientId) {
        Map<String, Object> c = client(clientId, false);
        List<String> out = new ArrayList<>();
        if (c != null) for (Object o : Json.list(c, "saved")) out.add((String) o);
        return out;
    }

    /** @return false when the per-client limit is reached. */
    @SuppressWarnings("unchecked")
    public synchronized boolean save(String clientId, String professionId) {
        Map<String, Object> c = client(clientId, true);
        List<Object> list = (List<Object>) c.get("saved");
        if (list.contains(professionId)) return true;
        if (list.size() >= MAX_SAVED) return false;
        list.add(professionId);
        persist();
        return true;
    }

    @SuppressWarnings("unchecked")
    public synchronized void unsave(String clientId, String professionId) {
        Map<String, Object> c = client(clientId, false);
        if (c == null) return;
        ((List<Object>) c.get("saved")).remove(professionId);
        persist();
    }

    @SuppressWarnings("unchecked")
    public synchronized void addQuizResult(String clientId, Map<String, Object> result) {
        Map<String, Object> c = client(clientId, true);
        List<Object> list = (List<Object>) c.get("quiz");
        Map<String, Object> rec = new LinkedHashMap<>(result);
        rec.put("at", java.time.Instant.now().toString());
        list.add(0, rec);
        while (list.size() > MAX_QUIZ_HISTORY) list.remove(list.size() - 1);
        persist();
    }

    public synchronized List<Object> quizHistory(String clientId) {
        Map<String, Object> c = client(clientId, false);
        return c == null ? List.of() : new ArrayList<>(Json.list(c, "quiz"));
    }

    private void persist() {
        try {
            Path tmp = file.resolveSibling("store.json.tmp");
            Map<String, Object> root = new LinkedHashMap<>();
            root.put("clients", clients);
            Files.writeString(tmp, Json.write(root), StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            // Never fail a user request because of storage: data stays in memory for this run
            if (!persistWarned) {
                persistWarned = true;
                System.err.println("[store] cannot write " + file + ", keeping data in memory only: " + e.getMessage());
            }
        }
    }
}
