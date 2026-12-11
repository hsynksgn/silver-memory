package com.example.aihire.dto.response;

/**
 * Yapay zekânın ürettiği mülakat sorusu (structured output şeması).
 *
 * @param text                soru metni
 * @param referencedCvProject sorunun dayandığı CV projesi (en fazla 200 karakter)
 */
public record InterviewQuestionResult(
        String text,
        String referencedCvProject
) {
}
