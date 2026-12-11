package com.example.aihire.repository;

import com.example.aihire.support.AbstractRepositoryTest;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Flyway migration'larının uygulandığını ve şemanın beklenen yapıda olduğunu doğrular.
 * (Test bağlamının açılabilmesi zaten Hibernate'in ddl-auto=validate kontrolünün geçtiğini gösterir.)
 */
class FlywayMigrationTest extends AbstractRepositoryTest {

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("pgvector eklentisi kurulu")
    void vectorExtensionInstalled() {
        Number count = (Number) entityManager
                .createNativeQuery("SELECT COUNT(*) FROM pg_extension WHERE extname = 'vector'")
                .getSingleResult();
        assertThat(count.intValue()).isEqualTo(1);
    }

    @Test
    @DisplayName("8 tablonun tamamı oluşturulmuş (V4: batch_upload_items)")
    void allTablesExist() {
        @SuppressWarnings("unchecked")
        List<String> tables = entityManager.createNativeQuery("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                """).getResultList();

        assertThat(tables).containsExactlyInAnyOrder(
                "users", "job_postings", "batch_uploads", "applications",
                "interview_sessions", "interview_turns", "ai_call_logs", "batch_upload_items");
    }

    @Test
    @DisplayName("Vektör kolonlarında HNSW indeksleri var")
    void hnswIndexesExist() {
        @SuppressWarnings("unchecked")
        List<String> indexes = entityManager.createNativeQuery("""
                SELECT indexname FROM pg_indexes
                WHERE schemaname = 'public' AND indexdef ILIKE '%USING hnsw%'
                """).getResultList();

        assertThat(indexes).containsExactlyInAnyOrder("idx_jobs_embedding", "idx_users_embedding", "idx_apps_embedding");
    }
}
