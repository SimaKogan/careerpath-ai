package dev.careerpath.service;

import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.kb.Profession;
import dev.careerpath.util.Json;
import dev.careerpath.web.ApiException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interest quiz based on Holland's RIASEC model. Twelve statements (two per dimension)
 * are answered on a 1–5 scale; the resulting interest profile is compared with each
 * profession's RIASEC vector.
 */
public final class QuizService {
    public static final List<String> CODES = List.of("R", "I", "A", "S", "E", "C");
    private static final List<String> DIMS = List.of("R", "I", "A", "S", "E", "C", "R", "I", "A", "S", "E", "C");

    record Question(String id, String dim, String text) {}

    private final KnowledgeBase kb;

    private final List<Question> questions = new ArrayList<>();
    private final Map<String, String> labels = new LinkedHashMap<>();
    private final String whyShared, whyGeneral;

    public QuizService(KnowledgeBase kb) {
        this.kb = kb;
        Map<String, Object> quiz = Json.map(kb.meta(), "quiz");
        List<Object> texts = Json.list(quiz, "questions");
        if (texts.size() != DIMS.size()) throw new IllegalStateException("Quiz needs " + DIMS.size() + " questions in " + kb.lang().code());
        for (int i = 0; i < texts.size(); i++) questions.add(new Question("q" + (i + 1), DIMS.get(i), (String) texts.get(i)));
        for (var e : Json.map(quiz, "dims").entrySet()) labels.put(e.getKey(), (String) e.getValue());
        whyShared = Json.str(quiz, "whyShared", "");
        whyGeneral = Json.str(quiz, "whyGeneral", "");
    }

    public Map<String, String> labels() { return labels; }

    public List<Map<String, Object>> questions() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Question q : questions) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", q.id());
            m.put("text", q.text());
            out.add(m);
        }
        return out;
    }

    /** @param answers question id → value 1..5; every question must be answered. */
    public Map<String, Object> score(Map<String, Object> answers, boolean excludeDeclining) {
        double[] sum = new double[6];
        for (Question q : questions) {
            Object v = answers.get(q.id());
            if (!(v instanceof Number n)) throw new ApiException(400, "Missing answer for " + q.id());
            int x = n.intValue();
            if (x < 1 || x > 5) throw new ApiException(400, "Answer for " + q.id() + " must be between 1 and 5");
            sum[CODES.indexOf(q.dim())] += x;
        }
        double[] user = new double[6];
        List<Map<String, Object>> profile = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            user[i] = (sum[i] - 2) / 8.0; // two questions per dimension: 2..10 → 0..1
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("code", CODES.get(i));
            m.put("label", labels.get(CODES.get(i)));
            m.put("score", (int) Math.round(user[i] * 100));
            profile.add(m);
        }

        List<Integer> userTop = topDims(user, 2);
        record Scored(Profession p, double s) {}
        List<Scored> scored = new ArrayList<>();
        for (Profession p : kb.professions()) {
            if (excludeDeclining && "old".equals(p.category())) continue;
            double[] pv = new double[6];
            for (int i = 0; i < 6; i++) pv[i] = p.riasec().get(i) / 5.0;
            scored.add(new Scored(p, similarity(user, pv)));
        }
        scored.sort((a, b) -> Double.compare(b.s(), a.s()));

        List<Map<String, Object>> matches = new ArrayList<>();
        for (int i = 0; i < Math.min(6, scored.size()); i++) {
            Profession p = scored.get(i).p();
            double[] pv = new double[6];
            for (int d = 0; d < 6; d++) pv[d] = p.riasec().get(d);
            List<String> shared = new ArrayList<>();
            for (int d : topDims(pv, 3)) {
                if (userTop.contains(d)) shared.add(labels.get(CODES.get(d)));
            }
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.id());
            m.put("title", p.title());
            m.put("icon", p.icon());
            m.put("category", p.category());
            m.put("categoryLabel", kb.categoryLabel(p.category()));
            m.put("score", (int) Math.round(scored.get(i).s() * 100));
            m.put("why", shared.isEmpty() ? whyGeneral : whyShared.replace("{list}", String.join(", ", shared)));
            matches.add(m);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("profile", profile);
        out.put("matches", matches);
        return out;
    }

    /** 60% shape similarity (cosine) + 40% closeness of magnitudes. */
    static double similarity(double[] u, double[] p) {
        double dot = 0, nu = 0, np = 0, diff = 0;
        for (int i = 0; i < 6; i++) {
            dot += u[i] * p[i];
            nu += u[i] * u[i];
            np += p[i] * p[i];
            diff += Math.abs(u[i] - p[i]);
        }
        double cos = (nu == 0 || np == 0) ? 0 : dot / (Math.sqrt(nu) * Math.sqrt(np));
        double closeness = 1 - diff / 6.0;
        return Math.max(0, Math.min(1, 0.6 * cos + 0.4 * closeness));
    }

    private static List<Integer> topDims(double[] v, int k) {
        List<Integer> idx = new ArrayList<>();
        for (int i = 0; i < v.length; i++) idx.add(i);
        idx.sort((a, b) -> Double.compare(v[b], v[a]));
        return idx.subList(0, k);
    }
}
