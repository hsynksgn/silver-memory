package com.example.aihire.repository;

import com.example.aihire.entity.AiCallLog;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * AI çağrı kayıtları (ai_call_logs) için veri erişimi.
 * Şimdilik yalnızca kayıt eklemek için kullanılır; temel CRUD metotları JpaRepository'den gelir.
 */
public interface AiCallLogRepository extends JpaRepository<AiCallLog, Long> {
}
