-- =========================================================================
-- P4: Matching domain — match_scores table.
-- Holds Jaccard-based recommendation scores produced by MatchingService and
-- by the daily Spring Batch job (MatchingJobConfig).
--
-- The table stores (user_id, project_id) without FK constraints so that the
-- matching domain does not own referential integrity (recomputed on churn).
-- Uniqueness on (user_id, project_id) enables upsert semantics.
-- =========================================================================

CREATE TABLE match_scores (
    id              BIGSERIAL        PRIMARY KEY,
    user_id         BIGINT           NOT NULL,
    project_id      BIGINT           NOT NULL,
    score           DOUBLE PRECISION NOT NULL,
    tech_score      DOUBLE PRECISION NOT NULL,
    level_score     DOUBLE PRECISION NOT NULL,
    role_score      DOUBLE PRECISION NOT NULL,
    activity_score  DOUBLE PRECISION NOT NULL,
    reasons         VARCHAR(1000),
    calculated_at   TIMESTAMP        NOT NULL,
    created_at      TIMESTAMP        NOT NULL,
    updated_at      TIMESTAMP        NOT NULL,
    CONSTRAINT uk_match_scores_user_project UNIQUE (user_id, project_id)
);

CREATE INDEX idx_match_scores_user_score
    ON match_scores (user_id, score DESC);

CREATE INDEX idx_match_scores_project_score
    ON match_scores (project_id, score DESC);
