-- =========================================================================
-- P3: Rename `applications` -> `project_applications`
-- JPA @Table(name = "project_applications") on ProjectApplication entity.
-- Postgres updates FK references automatically on table rename; we only
-- realign the primary-key index name for consistency.
-- =========================================================================

ALTER TABLE applications RENAME TO project_applications;

ALTER INDEX IF EXISTS applications_pkey RENAME TO project_applications_pkey;
