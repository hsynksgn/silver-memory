package com.example.aihire.enums;

/**
 * Mülakat sorusunun zorluk seviyesi.
 * Zorluk her turda en fazla bir kademe değişir (EASY <-> MEDIUM <-> HARD).
 */
public enum DifficultyLevel {
    EASY,
    MEDIUM,
    HARD;

    /** Bir kademe yukarı çıkar; zaten HARD ise HARD kalır. */
    public DifficultyLevel harder() {
        return this == EASY ? MEDIUM : HARD;
    }

    /** Bir kademe aşağı iner; zaten EASY ise EASY kalır. */
    public DifficultyLevel easier() {
        return this == HARD ? MEDIUM : EASY;
    }
}
