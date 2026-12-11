package com.example.aihire.repository;

import com.example.aihire.entity.InterviewTurn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

/**
 * Mülakat turları (interview_turns) için veri erişimi.
 */
public interface InterviewTurnRepository extends JpaRepository<InterviewTurn, Long> {

    /** Oturumun belirli numaralı turunu bulur (cevap gönderilirken mevcut turu bulmak için). */
    Optional<InterviewTurn> findBySessionIdAndTurnNumber(Long sessionId, int turnNumber);
}
