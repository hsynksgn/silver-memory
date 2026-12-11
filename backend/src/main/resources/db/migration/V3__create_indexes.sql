-- =====================================================================
-- V3: İndeksler
-- =====================================================================

-- ---------------------------------------------------------------------
-- Kısmi (partial) unique indeksler: iş kurallarını veritabanı seviyesinde korur
-- ---------------------------------------------------------------------

-- Bir aday aynı ilana yalnızca bir kez başvurabilir.
-- candidate_id'si boş olan (İK'nın yüklediği) başvurular bu kuralın dışındadır.
CREATE UNIQUE INDEX uk_candidate_job
    ON applications (candidate_id, job_id)
    WHERE candidate_id IS NOT NULL;

-- Aynı PDF (aynı SHA-256 özeti) aynı ilana ikinci kez yüklenemez.
CREATE UNIQUE INDEX uk_job_cv_hash
    ON applications (job_id, cv_hash);

-- Bir başvuru için aynı anda yalnızca bir aktif (IN_PROGRESS) mülakat oturumu olabilir.
CREATE UNIQUE INDEX uk_active_session
    ON interview_sessions (application_id)
    WHERE status = 'IN_PROGRESS';

-- ---------------------------------------------------------------------
-- Vektör indeksleri (HNSW): en yakın komşu aramasını hızlandırır.
-- vector_cosine_ops: sorgularda kullanılan <=> (kosinüs uzaklığı) operatörüyle eşleşir.
-- ---------------------------------------------------------------------
CREATE INDEX idx_jobs_embedding  ON job_postings USING hnsw (embedding vector_cosine_ops);
CREATE INDEX idx_users_embedding ON users        USING hnsw (profile_embedding vector_cosine_ops);
CREATE INDEX idx_apps_embedding  ON applications USING hnsw (cv_embedding vector_cosine_ops);

-- ---------------------------------------------------------------------
-- Sık kullanılan filtreler ve yabancı anahtar aramaları
-- ---------------------------------------------------------------------
CREATE INDEX idx_apps_job_status     ON applications (job_id, status);
CREATE INDEX idx_apps_candidate      ON applications (candidate_id);
CREATE INDEX idx_apps_batch          ON applications (batch_id);
CREATE INDEX idx_jobs_active         ON job_postings (is_active) WHERE is_active = TRUE;
CREATE INDEX idx_jobs_recruiter      ON job_postings (recruiter_id);
CREATE INDEX idx_batches_recruiter   ON batch_uploads (recruiter_id);
CREATE INDEX idx_sessions_app        ON interview_sessions (application_id);
CREATE INDEX idx_ai_logs_created     ON ai_call_logs (created_at);
