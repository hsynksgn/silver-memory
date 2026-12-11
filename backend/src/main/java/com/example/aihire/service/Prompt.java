package com.example.aihire.service;

/**
 * Yapay zekâya gönderilecek iki parçalı istem.
 * <p>
 * Talimatlar yalnızca {@code systemInstruction}'da, kullanıcıdan gelen veriler (CV, ilan, cevap) yalnızca
 * {@code userContent}'te ve sınırlayıcı etiketler arasında bulunur (prompt injection önlemi, Bölüm 6.3).
 *
 * @param systemInstruction model talimatları (Gemini {@code systemInstruction} alanı)
 * @param userContent       değerlendirilecek veri (Gemini {@code contents} alanı)
 */
public record Prompt(String systemInstruction, String userContent) {

    /** CV ve cevap metinleri kişisel veri içerir; loglara düşmesin diye yalnızca uzunluklar yazılır. */
    @Override
    public String toString() {
        return "Prompt[system=" + systemInstruction.length() + " karakter, user=" + userContent.length() + " karakter]";
    }
}
