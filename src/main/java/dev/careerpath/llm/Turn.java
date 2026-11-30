package dev.careerpath.llm;

/** One chat turn; role is "user" or "assistant". */
public record Turn(String role, String text) {}
