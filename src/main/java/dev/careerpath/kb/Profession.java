package dev.careerpath.kb;

import dev.careerpath.util.Json;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A profession in one language: language-neutral facts merged with localized text. */
public record Profession(
    String id, String title, String category, String icon, String summary,
    int automationRisk, int demand, int salary, String growth, String growthCode,
    List<Integer> riasec, List<String> skills, String education,
    Map<String, String> sections, List<Step> path) {

    public record Step(String title, String detail, int weeks, List<String> covers) {}

    /**
     * @param base   language-neutral entry from professions.json
     * @param text   localized entry from text.{lang}.json
     * @param growth localized trend labels (code → label)
     */
    @SuppressWarnings("unchecked")
    static Profession merge(Map<String, Object> base, Map<String, Object> text, Map<String, Object> growth) {
        String id = Json.str(base, "id", "");
        List<Integer> riasec = new ArrayList<>();
        for (Object o : Json.list(base, "riasec")) riasec.add(((Number) o).intValue());
        if (riasec.size() != 6) throw new IllegalStateException("riasec must have 6 values: " + id);

        List<String> skills = new ArrayList<>();
        for (Object o : Json.list(text, "skills")) skills.add((String) o);

        Map<String, String> sections = new LinkedHashMap<>();
        for (var e : Json.map(text, "sections").entrySet()) sections.put(e.getKey(), (String) e.getValue());

        List<Object> baseSteps = Json.list(base, "path");
        List<Object> textSteps = Json.list(text, "path");
        if (baseSteps.size() != textSteps.size()) throw new IllegalStateException("path length mismatch: " + id);
        List<Step> path = new ArrayList<>();
        for (int i = 0; i < baseSteps.size(); i++) {
            Map<String, Object> b = (Map<String, Object>) baseSteps.get(i);
            Map<String, Object> t = (Map<String, Object>) textSteps.get(i);
            List<String> covers = new ArrayList<>();
            for (Object c : Json.list(b, "covers")) {
                int idx = ((Number) c).intValue();
                if (idx < 0 || idx >= skills.size()) throw new IllegalStateException("covers index out of range: " + id);
                covers.add(skills.get(idx));
            }
            path.add(new Step(Json.str(t, "title", ""), Json.str(t, "detail", ""), Json.integer(b, "weeks", 4), covers));
        }

        String growthCode = Json.str(base, "growth", "stable");
        return new Profession(
            id, Json.str(text, "title", id), Json.str(base, "category", ""), Json.str(base, "icon", ""),
            Json.str(text, "summary", ""),
            Json.integer(base, "automationRisk", 50), Json.integer(base, "demand", 3), Json.integer(base, "salary", 3),
            Json.str(growth, growthCode, growthCode), growthCode, riasec, skills, Json.str(text, "education", ""),
            sections, path);
    }
}
