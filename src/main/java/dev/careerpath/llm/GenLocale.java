package dev.careerpath.llm;

import dev.careerpath.rag.Analyzer;
import dev.careerpath.util.Json;

import java.util.Map;

/** Language-specific pieces that answer generators need (taken from the knowledge-base text files). */
public record GenLocale(Analyzer analyzer, String extractiveHeader, String systemPrompt,
                        String contextLabel, String questionLabel, String fallbackWarning) {

    public static GenLocale from(Analyzer analyzer, Map<String, Object> advisor) {
        return new GenLocale(analyzer,
            Json.str(advisor, "extractiveHeader", ""), Json.str(advisor, "prompt", ""),
            Json.str(advisor, "contextLabel", "Context"), Json.str(advisor, "questionLabel", "Question"),
            Json.str(advisor, "fallbackWarning", ""));
    }
}
