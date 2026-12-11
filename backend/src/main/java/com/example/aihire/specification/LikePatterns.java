package com.example.aihire.specification;

import java.util.Locale;

/**
 * Kullanıcı girdisinden güvenli SQL LIKE deseni üretir.
 * <p>
 * {@code %} ve {@code _} LIKE'ta joker karakterdir; kaçırılmazsa "%" arayan kullanıcı tüm kayıtları
 * eşleştirir. Kaçış karakteri olarak ters eğik çizgi kullanılır ve sorguya {@link #ESCAPE} ile bildirilir.
 */
final class LikePatterns {

    static final char ESCAPE = '\\';

    private LikePatterns() {
    }

    /** "içerir" deseni: {@code %metin%} (küçük harfe çevrilmiş, joker karakterleri kaçırılmış). */
    static String contains(String text) {
        return "%" + escape(lower(text)) + "%";
    }

    static String escape(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /** Locale.ROOT: Türkçe locale'de "I" → "ı" dönüşümü aramayı bozmasın (veritabanı lower() ile tutarlı). */
    static String lower(String text) {
        return text.strip().toLowerCase(Locale.ROOT);
    }

    static boolean hasText(String text) {
        return text != null && !text.isBlank();
    }
}
