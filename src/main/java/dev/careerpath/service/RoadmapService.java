package dev.careerpath.service;

import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.kb.Profession;
import dev.careerpath.rag.Analyzer;
import dev.careerpath.web.ApiException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Skill-gap analysis: compares the user's skills with a profession and estimates the remaining learning time. */
public final class RoadmapService {
    private static final int BASELINE_HOURS_PER_WEEK = 10;
    private final KnowledgeBase kb;
    private final Analyzer an;

    public RoadmapService(KnowledgeBase kb, Analyzer an) { this.kb = kb; this.an = an; }

    public Map<String, Object> build(String professionId, List<String> userSkills, int hoursPerWeek) {
        Profession p = kb.find(professionId).orElseThrow(() -> new ApiException(404, "Profession not found"));
        if (hoursPerWeek < 1 || hoursPerWeek > 60) throw new ApiException(400, "hoursPerWeek must be between 1 and 60");
        if (userSkills.size() > 100) throw new ApiException(400, "Too many skills");

        List<String> known = new ArrayList<>();
        List<String> missing = new ArrayList<>();
        for (String skill : p.skills()) {
            (hasSkill(userSkills, skill) ? known : missing).add(skill);
        }

        List<Map<String, Object>> steps = new ArrayList<>();
        int remainingBaseWeeks = 0;
        for (Profession.Step s : p.path()) {
            long covered = s.covers().stream().filter(c -> hasSkill(userSkills, c)).count();
            boolean done = !s.covers().isEmpty() && covered * 2 >= s.covers().size();
            if (!done) remainingBaseWeeks += s.weeks();
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("title", s.title());
            m.put("detail", s.detail());
            m.put("weeks", s.weeks());
            m.put("covers", s.covers());
            m.put("status", done ? "done" : "todo");
            steps.add(m);
        }

        int weeks = (int) Math.ceil(remainingBaseWeeks * (double) BASELINE_HOURS_PER_WEEK / hoursPerWeek);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("professionId", p.id());
        out.put("title", p.title());
        out.put("readiness", p.skills().isEmpty() ? 0 : (int) Math.round(100.0 * known.size() / p.skills().size()));
        out.put("known", known);
        out.put("missing", missing);
        out.put("steps", steps);
        out.put("hoursPerWeek", hoursPerWeek);
        out.put("remainingWeeks", weeks);
        return out;
    }

    boolean hasSkill(List<String> userSkills, String skill) {
        Set<String> target = new HashSet<>(an.tokens(skill));
        for (String u : userSkills) {
            if (an.normalize(u).trim().equals(an.normalize(skill).trim())) return true;
            Set<String> ut = new HashSet<>(an.tokens(u));
            if (ut.isEmpty() || target.isEmpty()) continue;
            Set<String> inter = new HashSet<>(ut);
            inter.retainAll(target);
            if ((double) inter.size() / Math.min(ut.size(), target.size()) >= 0.6) return true;
        }
        return false;
    }
}
