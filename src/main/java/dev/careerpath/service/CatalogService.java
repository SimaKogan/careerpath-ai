package dev.careerpath.service;

import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.kb.Profession;
import dev.careerpath.rag.HybridIndex;
import dev.careerpath.rag.Hit;
import dev.careerpath.web.ApiException;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CatalogService {
    private final KnowledgeBase kb;
    private final HybridIndex index;

    public CatalogService(KnowledgeBase kb, HybridIndex index) {
        this.kb = kb;
        this.index = index;
    }

    public Map<String, Object> card(Profession p) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", p.id());
        m.put("title", p.title());
        m.put("category", p.category());
        m.put("categoryLabel", kb.categoryLabel(p.category()));
        m.put("icon", p.icon());
        m.put("summary", p.summary());
        m.put("automationRisk", p.automationRisk());
        m.put("demand", p.demand());
        m.put("salary", p.salary());
        m.put("growth", p.growth());
        m.put("skills", p.skills().subList(0, Math.min(4, p.skills().size())));
        return m;
    }

    public List<Map<String, Object>> list(String category, String q, String sort) {
        List<Profession> base = new ArrayList<>();
        Map<String, Integer> relevance = new LinkedHashMap<>();
        String query = q == null ? "" : q.trim();

        if (!query.isEmpty()) {
            String nq = index.analyzer().normalize(query);
            for (Profession p : kb.professions()) {
                if (index.analyzer().normalize(p.title()).contains(nq)) relevance.merge(p.id(), 1000, Integer::sum);
            }
            int rank = 0;
            for (Hit h : index.search(query, 60).hits()) {
                relevance.putIfAbsent(h.chunk().professionId(), 100 - rank++);
            }
            for (String id : relevance.keySet()) kb.find(id).ifPresent(base::add);
        } else {
            base.addAll(kb.professions());
        }

        if (category != null && !category.isBlank() && !"all".equals(category)) {
            if (!KnowledgeBase.CATEGORIES.contains(category)) throw new ApiException(400, "Unknown category");
            base.removeIf(p -> !p.category().equals(category));
        }

        Comparator<Profession> cmp = switch (sort == null ? "" : sort) {
            case "demand" -> Comparator.comparingInt(Profession::demand).reversed();
            case "salary" -> Comparator.comparingInt(Profession::salary).reversed();
            case "risk" -> Comparator.comparingInt(Profession::automationRisk);
            case "title" -> Comparator.comparing(Profession::title, Collator.getInstance(kb.lang().locale()));
            default -> null;
        };
        if (cmp != null) base.sort(cmp);

        List<Map<String, Object>> out = new ArrayList<>();
        for (Profession p : base) out.add(card(p));
        return out;
    }

    public Map<String, Object> detail(String id) {
        Profession p = kb.find(id).orElseThrow(() -> new ApiException(404, "Profession not found"));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("profession", p);
        m.put("categoryLabel", kb.categoryLabel(p.category()));
        m.put("related", related(p));
        return m;
    }

    private List<Map<String, Object>> related(Profession p) {
        record Scored(Profession p, double s) {}
        List<Scored> list = new ArrayList<>();
        for (Profession o : kb.professions()) {
            if (o.id().equals(p.id())) continue;
            double s = cosine(p.riasec(), o.riasec());
            if (o.category().equals(p.category())) s += 0.05;
            long shared = o.skills().stream().filter(x -> p.skills().contains(x)).count();
            s += shared * 0.05;
            list.add(new Scored(o, s));
        }
        list.sort((a, b) -> Double.compare(b.s(), a.s()));
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < Math.min(3, list.size()); i++) out.add(card(list.get(i).p()));
        return out;
    }

    public Map<String, Object> stats() {
        Map<String, Object> categories = new LinkedHashMap<>();
        for (String c : List.of("old", "stable", "new")) {
            List<Profession> ps = kb.professions().stream().filter(p -> p.category().equals(c)).toList();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("label", kb.categoryLabel(c));
            m.put("count", ps.size());
            m.put("avgRisk", Math.round(ps.stream().mapToInt(Profession::automationRisk).average().orElse(0)));
            m.put("avgDemand", Math.round(ps.stream().mapToInt(Profession::demand).average().orElse(0) * 10) / 10.0);
            categories.put(c, m);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("professions", kb.professions().size());
        out.put("chunks", index.size());
        out.put("categories", categories);
        return out;
    }

    static double cosine(List<Integer> a, List<Integer> b) {
        double dot = 0, na = 0, nb = 0;
        for (int i = 0; i < a.size(); i++) {
            dot += a.get(i) * b.get(i);
            na += a.get(i) * a.get(i);
            nb += b.get(i) * b.get(i);
        }
        return (na == 0 || nb == 0) ? 0 : dot / (Math.sqrt(na) * Math.sqrt(nb));
    }
}
