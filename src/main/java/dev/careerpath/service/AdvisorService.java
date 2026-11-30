package dev.careerpath.service;

import dev.careerpath.llm.Answer;
import dev.careerpath.llm.AnswerGenerator;
import dev.careerpath.llm.Turn;
import dev.careerpath.rag.HybridIndex;
import dev.careerpath.rag.Hit;
import dev.careerpath.rag.SearchResult;
import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.llm.GenLocale;
import dev.careerpath.util.Json;
import dev.careerpath.web.ApiException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** RAG pipeline: retrieve → guard → generate → return answer with sources. */
public final class AdvisorService {
    static final int TOP_K = 5;
    public static final double MIN_COVERAGE = 0.4;
    static final int MAX_QUESTION = 500;
    static final int MAX_HISTORY = 8;

    private final HybridIndex index;
    private final AnswerGenerator generator;
    private final GenLocale locale;
    private final String guardMessage;

    public AdvisorService(KnowledgeBase kb, HybridIndex index, AnswerGenerator generator) {
        this.index = index;
        this.generator = generator;
        Map<String, Object> advisor = Json.map(kb.meta(), "advisor");
        this.locale = GenLocale.from(index.analyzer(), advisor);
        this.guardMessage = Json.str(advisor, "guard", "");
    }

    public Map<String, Object> ask(String question, List<Turn> history) {
        long t0 = System.nanoTime();
        String q = question == null ? "" : question.trim();
        if (q.isEmpty()) throw new ApiException(400, "Question is empty");
        if (q.length() > MAX_QUESTION) throw new ApiException(400, "Question is too long (max " + MAX_QUESTION + " characters)");
        if (history.size() > MAX_HISTORY) history = history.subList(history.size() - MAX_HISTORY, history.size());

        // Short follow-ups ("and the salary?") borrow the previous user question for retrieval.
        String retrievalQuery = q;
        if (index.analyzer().tokens(q).size() < 3) {
            for (int i = history.size() - 1; i >= 0; i--) {
                if ("user".equals(history.get(i).role())) { retrievalQuery = history.get(i).text() + " " + q; break; }
            }
        }

        SearchResult sr = index.search(retrievalQuery, TOP_K);
        Map<String, Object> out = new LinkedHashMap<>();
        Map<String, Object> retrieval = new LinkedHashMap<>();
        retrieval.put("query", retrievalQuery);
        retrieval.put("terms", sr.queryTerms());
        retrieval.put("coverage", sr.coverage());
        out.put("retrieval", retrieval);

        if (sr.hits().isEmpty() || sr.coverage() < MIN_COVERAGE) {
            out.put("answer", guardMessage);
            out.put("sources", List.of());
            out.put("mode", "guard");
            out.put("model", "none");
            out.put("warning", null);
            out.put("latencyMs", ms(t0));
            return out;
        }

        Answer a;
        try {
            a = generator.generate(q, sr.hits(), history, locale);
        } catch (Exception e) {
            throw new ApiException(502, "Answer generation failed");
        }

        List<Map<String, Object>> sources = new ArrayList<>();
        for (Hit h : sr.hits()) {
            Map<String, Object> s = new LinkedHashMap<>();
            s.put("n", h.rank());
            s.put("professionId", h.chunk().professionId());
            s.put("title", h.chunk().title());
            s.put("section", h.chunk().section());
            s.put("sectionLabel", h.chunk().sectionLabel());
            s.put("snippet", h.chunk().text());
            s.put("bm25", h.bm25());
            s.put("ngram", h.ngram());
            s.put("fused", h.score());
            sources.add(s);
        }
        out.put("answer", a.text());
        out.put("sources", sources);
        out.put("mode", a.mode());
        out.put("model", a.model());
        out.put("warning", a.warning());
        out.put("latencyMs", ms(t0));
        return out;
    }

    private static long ms(long t0) { return (System.nanoTime() - t0) / 1_000_000; }
}
