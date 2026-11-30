package dev.careerpath.service;

import dev.careerpath.kb.KnowledgeBase;
import dev.careerpath.rag.HybridIndex;

/** Everything that depends on the content language, built once per language at startup. */
public record LangServices(KnowledgeBase kb, HybridIndex index, CatalogService catalog, AdvisorService advisor,
                           QuizService quiz, RoadmapService roadmap) {}
