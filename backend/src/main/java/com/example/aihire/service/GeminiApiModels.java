package com.example.aihire.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * Gemini REST API yanıtlarının yalnızca kullanılan alanları.
 * Bilinmeyen alanlar yok sayılır; böylece Google yanıta yeni alan eklediğinde kod bozulmaz.
 */
public final class GeminiApiModels {

    private GeminiApiModels() {
    }

    /** {@code models/{model}:generateContent} yanıtı. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GenerateContentResponse(
            List<Candidate> candidates,
            UsageMetadata usageMetadata,
            PromptFeedback promptFeedback
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Candidate(Content content, String finishReason) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Content(List<Part> parts, String role) {
    }

    /** @param thought "düşünme" modellerinde iç akıl yürütme parçası; çıktıya dahil edilmez */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Part(String text, Boolean thought) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UsageMetadata(Integer promptTokenCount, Integer candidatesTokenCount, Integer totalTokenCount) {
    }

    /** @param blockReason istem güvenlik filtresine takıldıysa dolu */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PromptFeedback(String blockReason) {
    }

    /** {@code models/{model}:embedContent} yanıtı. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EmbedContentResponse(ContentEmbedding embedding) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ContentEmbedding(float[] values) {
    }
}
