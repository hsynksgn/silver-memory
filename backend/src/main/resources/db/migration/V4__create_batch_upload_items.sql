-- =====================================================================
-- V4: Toplu yüklemede dosya bazında sonuç tablosu
--
-- Neden gerekli: batch_uploads yalnızca sayaç tutar. Okunamayan (PDF değil, taranmış, şifreli) veya
-- daha önce yüklenmiş (DUPLICATE) dosyalar için başvuru kaydı oluşmadığından, "hangi dosyaya ne oldu"
-- bilgisi başka hiçbir yerde saklanamaz. GET /api/batches/{id} dosya bazında sonucu buradan döner.
--
-- Başvuru oluşan dosyalarda analiz durumu (ANALYZED/FAILED, skor) başvurudan okunur; burada tekrar
-- tutulmaz (tek doğru kaynak applications tablosudur).
-- =====================================================================
CREATE TABLE batch_upload_items (
    id              BIGSERIAL PRIMARY KEY,
    batch_id        BIGINT       NOT NULL REFERENCES batch_uploads (id) ON DELETE CASCADE,
    file_name       VARCHAR(255) NOT NULL,                       -- istemcinin gönderdiği ad (yalnızca gösterim için)
    status          VARCHAR(20)  NOT NULL,
    application_id  BIGINT       REFERENCES applications (id) ON DELETE SET NULL,
    error_message   TEXT,
    created_at      TIMESTAMPTZ  NOT NULL,
    processed_at    TIMESTAMPTZ,
    CONSTRAINT chk_batch_item_status CHECK (status IN ('PENDING', 'PROCESSED', 'FAILED', 'DUPLICATE'))
);

CREATE INDEX idx_batch_items_batch ON batch_upload_items (batch_id);
