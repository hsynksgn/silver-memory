package com.example.aihire.dto.request;

/**
 * Herkese açık ilan listesinin filtreleri ({@code GET /api/jobs?title=&company=&skill=&maxExperience=}).
 * Tüm alanlar isteğe bağlıdır; boş bırakılan filtre uygulanmaz.
 *
 * @param title         başlıkta geçen metin (büyük/küçük harf duyarsız)
 * @param company       şirket adında geçen metin
 * @param skill         aranan yetkinliklerden biri (tam eşleşme, büyük/küçük harf duyarsız)
 * @param maxExperience en fazla bu kadar yıl deneyim isteyen ilanlar
 */
public record JobSearchCriteria(String title, String company, String skill, Integer maxExperience) {
}
