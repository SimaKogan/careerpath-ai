package dev.careerpath.llm;

import dev.careerpath.rag.Hit;

import java.util.List;

/** Produces a grounded answer from retrieved context. */
public interface AnswerGenerator {
    Answer generate(String question, List<Hit> context, List<Turn> history, GenLocale loc) throws Exception;

    /** Mode reported by /api/health when this generator is first in line. */
    String mode();

    String model();
}
