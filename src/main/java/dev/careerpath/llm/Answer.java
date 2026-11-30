package dev.careerpath.llm;

/**
 * @param mode    "vertex-ai", "extractive" or "extractive-fallback"
 * @param model   model identifier when an LLM produced the text, else a descriptive label
 * @param warning set when the preferred generator failed and a fallback was used
 */
public record Answer(String text, String mode, String model, String warning) {}
