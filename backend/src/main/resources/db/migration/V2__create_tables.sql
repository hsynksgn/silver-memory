-- =====================================================================
-- V2: Tablolar, yabancı anahtarlar ve CHECK kısıtları
--
-- Silme davranışları (KVKK "silme hakkı" ile uyumlu):
--   * Kullanıcı silinince ilanları, başvuruları ve batch kayıtları da silinir (CASCADE).
--   * İlan silinince o ilana ait başvurular ve batch'ler silinir (CASCADE).
--   * Başvuru silinince mülakat oturumları ve turları silinir (CASCADE).
--   * Batch kaydı silinirse başvurular kalır, sadece batch bağlantısı boşalır (SET NULL).
-- Diskteki PDF dosyalarının silinmesi servis katmanının görevidir.
-- =====================================================================

-- ---------------------------------------------------------------------
-- users: Aday (CANDIDATE) ve İK uzmanı (RECRUITER) hesapları
-- ---------------------------------------------------------------------
CREATE TABLE users (
    id                      BIGSERIAL PRIMARY KEY,
    full_name               VARCHAR(100) NOT NULL,
    email                   VARCHAR(150) NOT NULL,                -- servis katmanında küçük harfe çevrilir
    password                VARCHAR(255) NOT NULL,                -- BCrypt hash, asla düz metin değil
    role                    VARCHAR(20)  NOT NULL,
    title                   VARCHAR(100),
    profile_cv_text         TEXT,                                 -- adayın profil CV metni
    profile_cv_file_key     VARCHAR(100),                         -- depolamadaki PDF dosyasının anahtarı
    profile_embedding       vector(768),                          -- ilan önerileri için profil vektörü
    kvkk_consent_at         TIMESTAMPTZ  NOT NULL,                -- zorunlu aydınlatma + açık rıza zamanı
    talent_pool_consent     BOOLEAN      NOT NULL DEFAULT FALSE,  -- isteğe bağlı yetenek havuzu rızası
    talent_pool_consent_at  TIMESTAMPTZ,
    created_at              TIMESTAMPTZ  NOT NULL,
    updated_at              TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT chk_users_role CHECK (role IN ('CANDIDATE', 'RECRUITER'))
);

-- ---------------------------------------------------------------------
-- job_postings: İK uzmanlarının yayınladığı iş ilanları
-- ---------------------------------------------------------------------
CREATE TABLE job_postings (
    id                    BIGSERIAL PRIMARY KEY,
    recruiter_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    title                 VARCHAR(150) NOT NULL,
    company_name          VARCHAR(100) NOT NULL,
    description           TEXT         NOT NULL,
    required_skills       JSONB        NOT NULL,                 -- örn. ["Java","Spring Boot"]
    min_experience_years  INTEGER      NOT NULL,
    is_active             BOOLEAN      NOT NULL DEFAULT TRUE,
    embedding             vector(768),                           -- semantik eşleştirme vektörü
    created_at            TIMESTAMPTZ  NOT NULL,
    updated_at            TIMESTAMPTZ  NOT NULL,
    closed_at             TIMESTAMPTZ,
    CONSTRAINT chk_jobs_experience CHECK (min_experience_years BETWEEN 0 AND 40),
    CONSTRAINT chk_jobs_skills_array CHECK (jsonb_typeof(required_skills) = 'array')
);

-- ---------------------------------------------------------------------
-- batch_uploads: İK'nın toplu CV yükleme işlerinin ilerleme kaydı
-- ---------------------------------------------------------------------
CREATE TABLE batch_uploads (
    id                   BIGSERIAL PRIMARY KEY,
    recruiter_id         BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    job_id               BIGINT      NOT NULL REFERENCES job_postings (id) ON DELETE CASCADE,
    total_files          INTEGER     NOT NULL,
    completed_count      INTEGER     NOT NULL DEFAULT 0,
    failed_count         INTEGER     NOT NULL DEFAULT 0,
    duplicate_count      INTEGER     NOT NULL DEFAULT 0,
    status               VARCHAR(30) NOT NULL,
    consent_declared_at  TIMESTAMPTZ NOT NULL,                   -- İK'nın açık rıza beyanı
    created_at           TIMESTAMPTZ NOT NULL,
    finished_at          TIMESTAMPTZ,
    CONSTRAINT chk_batch_status CHECK (status IN ('PROCESSING', 'COMPLETED', 'COMPLETED_WITH_ERRORS')),
    CONSTRAINT chk_batch_total CHECK (total_files BETWEEN 1 AND 15),
    CONSTRAINT chk_batch_counts CHECK (completed_count >= 0 AND failed_count >= 0 AND duplicate_count >= 0)
);

-- ---------------------------------------------------------------------
-- applications: Başvurular (adayın kendi başvurusu veya İK'nın toplu yüklemesi)
-- ---------------------------------------------------------------------
CREATE TABLE applications (
    id                              BIGSERIAL PRIMARY KEY,
    job_id                          BIGINT       NOT NULL REFERENCES job_postings (id) ON DELETE CASCADE,
    candidate_id                    BIGINT       REFERENCES users (id) ON DELETE CASCADE,       -- RECRUITER_UPLOAD'da boş
    batch_id                        BIGINT       REFERENCES batch_uploads (id) ON DELETE SET NULL,
    source                          VARCHAR(20)  NOT NULL,
    candidate_full_name             VARCHAR(100),
    candidate_email                 VARCHAR(150),
    cv_file_key                     VARCHAR(100) NOT NULL,       -- orijinal PDF'in depolama anahtarı
    cv_hash                         CHAR(64)     NOT NULL,       -- PDF içeriğinin SHA-256 özeti (hex)
    cv_raw_text                     TEXT         NOT NULL,
    cv_embedding                    vector(768),
    talent_pool_consent             BOOLEAN      NOT NULL DEFAULT FALSE,
    ai_match_score                  INTEGER,
    ai_score_rationale              TEXT,
    ai_matched_skills               JSONB,
    ai_strengths                    JSONB,
    ai_missing_skills               JSONB,
    ai_summary                      TEXT,
    career_roadmap                  JSONB,                       -- 4 haftalık plan (nesne dizisi)
    project_verification_questions  JSONB,                       -- 3 soru (metin dizisi)
    suspicious_score                BOOLEAN      NOT NULL DEFAULT FALSE,  -- skor/yetkinlik tutarsızlığı uyarısı
    ai_model_version                VARCHAR(50),
    analysis_attempts               INTEGER      NOT NULL DEFAULT 0,
    error_message                   TEXT,
    status                          VARCHAR(30)  NOT NULL,
    version                         BIGINT       NOT NULL DEFAULT 0,       -- optimistic lock (@Version)
    applied_at                      TIMESTAMPTZ  NOT NULL,
    analyzed_at                     TIMESTAMPTZ,
    decided_at                      TIMESTAMPTZ,
    CONSTRAINT chk_app_source CHECK (source IN ('SELF_APPLIED', 'RECRUITER_UPLOAD')),
    CONSTRAINT chk_app_status CHECK (status IN ('PROCESSING', 'ANALYZED', 'FAILED', 'SHORTLISTED', 'REJECTED', 'WITHDRAWN')),
    CONSTRAINT chk_app_score CHECK (ai_match_score IS NULL OR ai_match_score BETWEEN 0 AND 100),
    -- Adayın kendi başvurusunda candidate_id zorunludur
    CONSTRAINT chk_source_candidate CHECK (
        (source = 'SELF_APPLIED' AND candidate_id IS NOT NULL) OR source = 'RECRUITER_UPLOAD'
    ),
    -- İK yüklemeleri yetenek havuzuna asla dahil edilmez
    CONSTRAINT chk_upload_no_pool CHECK (source = 'SELF_APPLIED' OR talent_pool_consent = FALSE),
    CONSTRAINT chk_app_attempts CHECK (analysis_attempts >= 0)
);

-- ---------------------------------------------------------------------
-- interview_sessions: Adaptif mülakat simülasyonu oturumları
-- ---------------------------------------------------------------------
CREATE TABLE interview_sessions (
    id                     BIGSERIAL PRIMARY KEY,
    application_id         BIGINT      NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    current_difficulty     VARCHAR(20) NOT NULL,
    current_turn           INTEGER     NOT NULL DEFAULT 1,
    overall_score          INTEGER,
    summary_feedback       TEXT,
    status                 VARCHAR(20) NOT NULL,
    shared_with_recruiter  BOOLEAN     NOT NULL DEFAULT FALSE,
    version                BIGINT      NOT NULL DEFAULT 0,
    started_at             TIMESTAMPTZ NOT NULL,
    completed_at           TIMESTAMPTZ,
    expires_at             TIMESTAMPTZ,
    CONSTRAINT chk_session_difficulty CHECK (current_difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT chk_session_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'EXPIRED')),
    CONSTRAINT chk_session_turn CHECK (current_turn BETWEEN 1 AND 5),
    CONSTRAINT chk_session_score CHECK (overall_score IS NULL OR overall_score BETWEEN 0 AND 100)
);

-- ---------------------------------------------------------------------
-- interview_turns: Oturumdaki her soru-cevap turu (1..5)
-- ---------------------------------------------------------------------
CREATE TABLE interview_turns (
    id                     BIGSERIAL PRIMARY KEY,
    session_id             BIGINT       NOT NULL REFERENCES interview_sessions (id) ON DELETE CASCADE,
    turn_number            INTEGER      NOT NULL,
    difficulty             VARCHAR(20)  NOT NULL,
    referenced_cv_project  VARCHAR(200),
    question_text          TEXT         NOT NULL,
    candidate_answer       TEXT,
    ai_score               INTEGER,
    ai_feedback            JSONB,                                -- {correctPoints, missedConcepts, idealApproach}
    asked_at               TIMESTAMPTZ  NOT NULL,
    answered_at            TIMESTAMPTZ,
    time_spent_seconds     INTEGER,
    CONSTRAINT uk_session_turn UNIQUE (session_id, turn_number),
    CONSTRAINT chk_turn_number CHECK (turn_number BETWEEN 1 AND 5),
    CONSTRAINT chk_turn_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    CONSTRAINT chk_turn_score CHECK (ai_score IS NULL OR ai_score BETWEEN 0 AND 100),
    CONSTRAINT chk_turn_answer_length CHECK (candidate_answer IS NULL OR char_length(candidate_answer) <= 5000),
    CONSTRAINT chk_turn_time CHECK (time_spent_seconds IS NULL OR time_spent_seconds >= 0)
);

-- ---------------------------------------------------------------------
-- ai_call_logs: AI çağrılarının maliyet/performans kaydı.
-- KVKK gereği prompt veya yanıt İÇERİĞİ (kişisel veri) burada SAKLANMAZ.
-- ---------------------------------------------------------------------
CREATE TABLE ai_call_logs (
    id             BIGSERIAL PRIMARY KEY,
    operation      VARCHAR(30) NOT NULL,
    model          VARCHAR(50) NOT NULL,
    prompt_tokens  INTEGER,
    output_tokens  INTEGER,
    latency_ms     INTEGER     NOT NULL,
    success        BOOLEAN     NOT NULL,
    http_status    INTEGER,
    retry_count    INTEGER     NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_ai_operation CHECK (operation IN
        ('CV_ANALYSIS', 'QUICK_ANALYSIS', 'INTERVIEW_QUESTION', 'INTERVIEW_EVALUATION', 'EMBEDDING'))
);
