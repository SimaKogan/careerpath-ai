package dev.careerpath.rag;

import dev.careerpath.kb.Chunk;

/** A retrieved chunk with the component scores that produced its rank. */
public record Hit(Chunk chunk, double bm25, double ngram, double score, int rank) {}
