package com.example.aihire.statemachine;

/**
 * Başvuru durumunu değiştirmek isteyen taraf.
 * Aynı geçiş bir taraf için geçerli, diğeri için geçersiz olabilir
 * (örn. ANALYZED -> SHORTLISTED yalnızca İK'nın kararıdır).
 */
public enum TransitionActor {
    /** Arka plandaki analiz işi */
    SYSTEM,
    /** İlan sahibi İK uzmanı */
    RECRUITER,
    /** Başvuru sahibi aday */
    CANDIDATE
}
