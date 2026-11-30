package dev.careerpath.kb;

import dev.careerpath.i18n.Lang;
import dev.careerpath.util.Json;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The knowledge base in one language. Language-neutral numbers live in {@code professions.json};
 * all words live in {@code text.<lang>.json}, which also holds UI-independent strings (quiz, advisor).
 */
public final class KnowledgeBase {
    public static final List<String> CATEGORIES = List.of("old", "stable", "new");
    private static final List<String> SECTION_ORDER = List.of("overview", "day", "outlook", "entry", "risks");

    private final Lang lang;
    private final Map<String, Object> meta;
    private final List<Profession> professions;
    private final Map<String, Profession> byId = new LinkedHashMap<>();
    private final List<Chunk> chunks = new ArrayList<>();

    public KnowledgeBase(Lang lang, Map<String, Object> meta, List<Profession> professions) {
        this.lang = lang;
        this.meta = meta;
        this.professions = List.copyOf(professions);
        for (Profession p : professions) {
            if (byId.put(p.id(), p) != null) throw new IllegalStateException("Duplicate profession id: " + p.id());
            buildChunks(p);
        }
    }

    public static KnowledgeBase loadBundled(Lang lang) {
        try {
            Map<String, Object> base = readJson("/data/professions.json");
            Map<String, Object> text = readJson("/data/text." + lang.code() + ".json");
            Map<String, Object> meta = Json.map(text, "meta");
            Map<String, Object> texts = Json.map(text, "professions");
            Map<String, Object> growth = Json.map(meta, "growth");

            List<Profession> list = new ArrayList<>();
            for (Object o : Json.list(base, "professions")) {
                @SuppressWarnings("unchecked") Map<String, Object> b = (Map<String, Object>) o;
                String id = Json.str(b, "id", "");
                Map<String, Object> t = Json.map(texts, id);
                if (t.isEmpty()) throw new IllegalStateException("No " + lang.code() + " text for profession " + id);
                list.add(Profession.merge(b, t, growth));
            }
            return new KnowledgeBase(lang, meta, list);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read knowledge base", e);
        }
    }

    private static Map<String, Object> readJson(String resource) throws IOException {
        try (InputStream in = KnowledgeBase.class.getResourceAsStream(resource)) {
            if (in == null) throw new IllegalStateException(resource + " not found on classpath");
            return Json.parseObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private void buildChunks(Profession p) {
        Map<String, Object> labels = Json.map(meta, "sections");
        for (String key : SECTION_ORDER) {
            String text = p.sections().get(key);
            if (text == null || text.isBlank()) continue;
            chunks.add(new Chunk(p.id() + "#" + key, p.id(), p.title(), key, Json.str(labels, key, key), text));
        }
        List<Object> demand = Json.list(meta, "demand");
        List<Object> salary = Json.list(meta, "salary");
        String facts = Json.str(meta, "facts", "")
            .replace("{category}", categoryLabel(p.category()))
            .replace("{skills}", String.join(", ", p.skills()))
            .replace("{education}", p.education())
            .replace("{demand}", String.valueOf(demand.get(clamp(p.demand()))))
            .replace("{demandN}", String.valueOf(p.demand()))
            .replace("{salary}", String.valueOf(salary.get(clamp(p.salary()))))
            .replace("{salaryN}", String.valueOf(p.salary()))
            .replace("{growth}", p.growth())
            .replace("{risk}", String.valueOf(p.automationRisk()));
        chunks.add(new Chunk(p.id() + "#facts", p.id(), p.title(), "facts", Json.str(labels, "facts", "facts"), facts));
    }

    private static int clamp(int v) { return Math.max(1, Math.min(5, v)); }

    public Lang lang() { return lang; }
    public Map<String, Object> meta() { return meta; }
    public String categoryLabel(String code) { return Json.str(Json.map(meta, "categories"), code, code); }
    public List<Profession> professions() { return professions; }
    public List<Chunk> chunks() { return chunks; }
    public Optional<Profession> find(String id) { return Optional.ofNullable(byId.get(id)); }
}
