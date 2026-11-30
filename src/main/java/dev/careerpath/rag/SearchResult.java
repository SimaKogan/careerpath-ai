package dev.careerpath.rag;

import java.util.List;

/**
 * @param coverage share of distinct query terms found in the top hits (0..1);
 *                 used as an off-topic guard before calling an LLM.
 */
public record SearchResult(List<Hit> hits, List<String> queryTerms, double coverage) {}
