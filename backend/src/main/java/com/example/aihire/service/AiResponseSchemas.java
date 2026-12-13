package com.example.aihire.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gemini {@code generationConfig.responseSchema} tanımları (Bölüm 6.2).
 * <p>
 * Model bu şemaya uyan JSON üretmeye zorlanır; yine de çıktı sunucuda {@link AiResponseValidator} ile
 * ayrıca doğrulanır (şema desteği her model sürümünde aynı katılıkta değildir).
 * {@code propertyOrdering}, alanların hep aynı sırada üretilmesini sağlar (tutarlı çıktı).
 */
public final class AiResponseSchemas {

    private AiResponseSchemas() {
    }

    /** CV / ilan uyum analizi → {@code AiAnalysisResult}. */
    public static Map<String, Object> analysis() {
        Map<String, Object> week = object(ordered(
                "weekNumber", integer(1, 4),
                "focusTopic", string(),
                "actionableTask", string(),
                "expectedOutcome", string()));
        return object(ordered(
                "candidateName", string(),
                "matchScore", integer(0, 100),
                "scoreRationale", string(),
                "matchedSkills", array(string(), null, null),
                "strengths", array(string(), 2, 6),
                "missingSkills", array(string(), 0, 8),
                "summary", string(),
                "careerRoadmap", array(week, 4, 4),
                "projectVerificationQuestions", array(string(), 3, 3)));
    }

    /** CV kontrolü içerik değerlendirmesi → {@code CvCheckAiResult}. */
    public static Map<String, Object> cvCheck() {
        Map<String, Object> importance = enumOf("REQUIRED", "PREFERRED");
        Map<String, Object> scoreItem = object(ordered(
                "category", enumOf("TECHNICAL_SKILLS", "EXPERIENCE", "EDUCATION", "PROJECTS"),
                "score", integer(0, 100),
                "comment", string()));
        Map<String, Object> requirement = object(ordered(
                "requirement", string(),
                "importance", importance,
                "status", enumOf("MET", "PARTIAL", "MISSING"),
                "evidence", string(),
                "note", string()));
        Map<String, Object> keyword = object(ordered(
                "term", string(),
                "importance", importance));
        Map<String, Object> issue = object(ordered(
                "issue", string(),
                "suggestion", string()));
        Map<String, Object> improvement = object(ordered(
                "priority", enumOf("HIGH", "MEDIUM", "LOW"),
                "title", string(),
                "detail", string(),
                "before", string(),
                "after", string()));
        return object(ordered(
                "verdict", string(),
                "summary", string(),
                "matchScore", integer(0, 100),
                "scoreBreakdown", array(scoreItem, 4, 4),
                "requirements", array(requirement, 3, 12),
                "keywords", array(keyword, 5, 20),
                "contentIssues", array(issue, 0, 6),
                "improvements", array(improvement, 3, 8),
                "interviewQuestions", array(string(), 3, 3)));
    }

    /** Mülakat sorusu → {@code InterviewQuestionResult}. */
    public static Map<String, Object> question() {
        return object(ordered(
                "text", string(),
                "referencedCvProject", string()));
    }

    /** Cevap değerlendirmesi → {@code InterviewEvaluationResult}. */
    public static Map<String, Object> evaluation() {
        return object(ordered(
                "score", integer(0, 100),
                "correctPoints", array(string(), null, null),
                "missedConcepts", array(string(), null, null),
                "idealApproach", string(),
                "nextQuestion", question(),
                "sessionSummary", string()));
    }

    // ---------------- Şema yapı taşları ----------------

    private static Map<String, Object> string() {
        return Map.of("type", "STRING");
    }

    /** Sabit değerli (enum) metin alanı. */
    private static Map<String, Object> enumOf(String... values) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "STRING");
        schema.put("enum", List.of(values));
        return schema;
    }

    private static Map<String, Object> integer(int min, int max) {
        return Map.of("type", "INTEGER", "minimum", min, "maximum", max);
    }

    private static Map<String, Object> array(Map<String, Object> items, Integer minItems, Integer maxItems) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "ARRAY");
        schema.put("items", items);
        if (minItems != null) {
            schema.put("minItems", minItems);
        }
        if (maxItems != null) {
            schema.put("maxItems", maxItems);
        }
        return schema;
    }

    /** Tüm alanları zorunlu ve sıralı bir nesne şeması. */
    private static Map<String, Object> object(LinkedHashMap<String, Object> properties) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "OBJECT");
        schema.put("properties", properties);
        schema.put("required", List.copyOf(properties.keySet()));
        schema.put("propertyOrdering", List.copyOf(properties.keySet()));
        return schema;
    }

    private static LinkedHashMap<String, Object> ordered(Object... keyValues) {
        LinkedHashMap<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}
