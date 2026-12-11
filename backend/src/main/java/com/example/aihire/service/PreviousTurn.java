package com.example.aihire.service;

/**
 * Önceki bir mülakat turunun istemde kullanılan özeti; aynı projeyi / konuyu tekrar sormamak için.
 *
 * @param turnNumber          tur numarası
 * @param referencedCvProject sorulan proje
 * @param question            soru metni
 */
public record PreviousTurn(int turnNumber, String referencedCvProject, String question) {
}
