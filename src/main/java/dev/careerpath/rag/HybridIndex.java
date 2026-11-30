package dev.careerpath.rag;

import dev.careerpath.kb.Chunk;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Hybrid lexical retriever.
 * <ul>
 *   <li>BM25 over stemmed terms (exact-ish matching, rare words matter more).</li>
 *   <li>TF-IDF cosine over character trigrams (robust to typos and word forms).</li>
 *   <li>Reciprocal Rank Fusion (k=60) merges both rankings.</li>
 * </ul>
 */
public final class HybridIndex {
    private static final double K1 = 1.5, B = 0.75;
    private static final int RRF_K = 60;

    private final Analyzer analyzer;
    private final List<Chunk> chunks;
    private final List<Map<String, Integer>> tf = new ArrayList<>();
    private final List<Set<String>> termSets = new ArrayList<>();
    private final List<Set<String>> titleTerms = new ArrayList<>();
    /** Weight of the "query names this profession" signal relative to the RRF scores (~0.033 max). */
    private static final double TITLE_WEIGHT = 0.08;
    private final int[] len;
    private final double avgLen;
    private final Map<String, Integer> df = new HashMap<>();

    private final List<Map<String, Double>> gramVec = new ArrayList<>();
    private final double[] gramNorm;
    private final Map<String, Double> gramIdf = new HashMap<>();

    public HybridIndex(List<Chunk> chunks, Analyzer analyzer) {
        this.analyzer = analyzer;
        this.chunks = List.copyOf(chunks);
        int n = chunks.size();
        len = new int[n];
        long total = 0;

        Map<String, Integer> gramDf = new HashMap<>();
        List<Map<String, Integer>> rawGrams = new ArrayList<>();

        for (int i = 0; i < n; i++) {
            List<String> terms = analyzer.tokens(chunks.get(i).indexText());
            Map<String, Integer> counts = new HashMap<>();
            for (String t : terms) counts.merge(t, 1, Integer::sum);
            tf.add(counts);
            termSets.add(counts.keySet());
            titleTerms.add(new HashSet<>(analyzer.tokens(chunks.get(i).title())));
            len[i] = terms.size();
            total += terms.size();
            for (String t : counts.keySet()) df.merge(t, 1, Integer::sum);

            Map<String, Integer> g = grams(terms);
            rawGrams.add(g);
            for (String k : g.keySet()) gramDf.merge(k, 1, Integer::sum);
        }
        avgLen = n == 0 ? 1 : (double) total / n;

        for (var e : gramDf.entrySet()) {
            gramIdf.put(e.getKey(), Math.log(1.0 + (double) n / e.getValue()));
        }
        gramNorm = new double[n];
        for (int i = 0; i < n; i++) {
            Map<String, Double> vec = new HashMap<>();
            double sq = 0;
            for (var e : rawGrams.get(i).entrySet()) {
                double w = (1 + Math.log(e.getValue())) * gramIdf.get(e.getKey());
                vec.put(e.getKey(), w);
                sq += w * w;
            }
            gramVec.add(vec);
            gramNorm[i] = Math.sqrt(sq);
        }
    }

    public int size() { return chunks.size(); }

    public Analyzer analyzer() { return analyzer; }

    public SearchResult search(String query, int k) {
        List<String> qTerms = analyzer.tokens(query);
        List<String> distinct = new ArrayList<>(new LinkedHashSet<>(qTerms));
        if (distinct.isEmpty() || chunks.isEmpty()) return new SearchResult(List.of(), distinct, 0);

        int n = chunks.size();
        double[] bm = new double[n];
        for (String t : distinct) {
            Integer d = df.get(t);
            if (d == null) continue;
            double idf = Math.log(1 + (n - d + 0.5) / (d + 0.5));
            for (int i = 0; i < n; i++) {
                Integer f = tf.get(i).get(t);
                if (f == null) continue;
                bm[i] += idf * (f * (K1 + 1)) / (f + K1 * (1 - B + B * len[i] / avgLen));
            }
        }

        Map<String, Integer> qg = grams(qTerms);
        Map<String, Double> qVec = new HashMap<>();
        double qSq = 0;
        for (var e : qg.entrySet()) {
            Double idf = gramIdf.get(e.getKey());
            if (idf == null) continue;
            double w = (1 + Math.log(e.getValue())) * idf;
            qVec.put(e.getKey(), w);
            qSq += w * w;
        }
        double qNorm = Math.sqrt(qSq);
        double[] cos = new double[n];
        if (qNorm > 0) {
            for (int i = 0; i < n; i++) {
                if (gramNorm[i] == 0) continue;
                double dot = 0;
                Map<String, Double> dv = gramVec.get(i);
                for (var e : qVec.entrySet()) {
                    Double w = dv.get(e.getKey());
                    if (w != null) dot += w * e.getValue();
                }
                cos[i] = dot / (qNorm * gramNorm[i]);
            }
        }

        double[] fused = new double[n];
        addRrf(fused, bm);
        addRrf(fused, cos);

        // Title signal: how much of the query's information (idf mass) is explained by the
        // profession named in the chunk's title. Makes "навыки ИИ-инженера" prefer that profession.
        double queryMass = 0;
        for (String t : distinct) queryMass += idf(t, n);
        if (queryMass > 0) {
            for (int i = 0; i < n; i++) {
                double matched = 0;
                for (String t : titleTerms.get(i)) if (distinct.contains(t)) matched += idf(t, n);
                if (matched > 0) fused[i] += TITLE_WEIGHT * matched / queryMass;
            }
        }

        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < n; i++) if (fused[i] > 0) order.add(i);
        order.sort(Comparator.comparingDouble((Integer i) -> fused[i]).reversed());

        List<Hit> hits = new ArrayList<>();
        for (int r = 0; r < Math.min(k, order.size()); r++) {
            int i = order.get(r);
            hits.add(new Hit(chunks.get(i), round(bm[i]), round(cos[i]), round(fused[i]), r + 1));
        }

        // coverage over the top 3 hits
        Set<String> seen = new HashSet<>();
        for (int r = 0; r < Math.min(3, hits.size()); r++) {
            int idx = chunks.indexOf(hits.get(r).chunk());
            seen.addAll(termSets.get(idx));
        }
        int matched = 0;
        for (String t : distinct) if (seen.contains(t)) matched++;
        double coverage = (double) matched / distinct.size();

        return new SearchResult(hits, distinct, round(coverage));
    }

    private double idf(String term, int n) {
        Integer d = df.get(term);
        return d == null ? 0 : Math.log(1 + (n - d + 0.5) / (d + 0.5));
    }

    private static void addRrf(double[] fused, double[] scores) {
        Integer[] idx = new Integer[scores.length];
        for (int i = 0; i < idx.length; i++) idx[i] = i;
        java.util.Arrays.sort(idx, (a, b) -> Double.compare(scores[b], scores[a]));
        int rank = 1;
        for (Integer i : idx) {
            if (scores[i] <= 0) break;
            fused[i] += 1.0 / (RRF_K + rank++);
        }
    }

    private static Map<String, Integer> grams(List<String> terms) {
        Map<String, Integer> g = new HashMap<>();
        for (String t : terms) {
            String p = "^" + t + "$";
            for (int i = 0; i + 3 <= p.length(); i++) g.merge(p.substring(i, i + 3), 1, Integer::sum);
        }
        return g;
    }

    private static double round(double v) { return Math.round(v * 1000.0) / 1000.0; }
}
