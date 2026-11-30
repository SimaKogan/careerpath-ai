package dev.careerpath.llm;

import dev.careerpath.rag.Hit;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Offline generator: no model is called. It selects the sentences from the retrieved
 * passages that best overlap the question and cites each one, so answers are always
 * grounded in the knowledge base. Used by default and as the fallback for the LLM.
 */
public final class ExtractiveGenerator implements AnswerGenerator {
    private static final int MAX_SENTENCES = 4;
    private static final int MAX_PER_CHUNK = 2;

    @Override
    public Answer generate(String question, List<Hit> context, List<Turn> history, GenLocale loc) {
        var an = loc.analyzer();
        Set<String> q = new HashSet<>(an.tokens(question));

        record Cand(int n, String sentence, double score) {}
        List<Cand> cands = new ArrayList<>();
        for (int i = 0; i < context.size(); i++) {
            Hit h = context.get(i);
            List<String> sentences = an.sentences(h.chunk().text());
            for (int s = 0; s < sentences.size(); s++) {
                String sent = sentences.get(s);
                Set<String> st = new HashSet<>(an.tokens(sent));
                long overlap = st.stream().filter(q::contains).count();
                double score = overlap * 2.0 + (1.0 / (i + 1)) + (s == 0 ? 0.25 : 0);
                cands.add(new Cand(i + 1, sent, score));
            }
        }
        cands.sort((a, b) -> Double.compare(b.score(), a.score()));

        List<Cand> picked = new ArrayList<>();
        int[] perChunk = new int[context.size() + 2];
        for (Cand c : cands) {
            if (picked.size() >= MAX_SENTENCES) break;
            if (perChunk[c.n()] >= MAX_PER_CHUNK) continue;
            picked.add(c);
            perChunk[c.n()]++;
        }
        picked.sort((a, b) -> Integer.compare(a.n(), b.n()));

        StringBuilder sb = new StringBuilder(loc.extractiveHeader()).append('\n');
        for (Cand c : picked) {
            sb.append("• ").append(c.sentence().trim()).append(" [").append(c.n()).append("]\n");
        }
        return new Answer(sb.toString().trim(), mode(), model(), null);
    }

    @Override public String mode() { return "extractive"; }
    @Override public String model() { return "extractive-bm25"; }
}
