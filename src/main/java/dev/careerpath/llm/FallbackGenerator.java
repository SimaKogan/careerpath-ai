package dev.careerpath.llm;

import dev.careerpath.rag.Hit;

import java.util.List;

/** Tries the primary generator and degrades gracefully to the fallback on any failure. */
public final class FallbackGenerator implements AnswerGenerator {
    private final AnswerGenerator primary;
    private final AnswerGenerator fallback;

    public FallbackGenerator(AnswerGenerator primary, AnswerGenerator fallback) {
        this.primary = primary;
        this.fallback = fallback;
    }

    @Override
    public Answer generate(String question, List<Hit> context, List<Turn> history, GenLocale loc) throws Exception {
        try {
            return primary.generate(question, context, history, loc);
        } catch (Exception e) {
            System.err.println("[llm] " + primary.mode() + " failed, using fallback: " + e.getMessage());
            Answer a = fallback.generate(question, context, history, loc);
            return new Answer(a.text(), "extractive-fallback", a.model(),
                loc.fallbackWarning());
        }
    }

    @Override public String mode() { return primary.mode(); }
    @Override public String model() { return primary.model(); }
}
