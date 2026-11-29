-- ─────────────────────────────────────────────────────────────────────────────
-- Module core — V6 (P07, FUS-NFR11): the history filtered on an object type over « Toutes les dates ».
--
-- The app now opens the action history on every date; its « Objet » filter (entity_type) without an entity id was
-- served by idx_audit_log_entity (entity_type, entity_id), which cannot give the newest rows first. This index walks
-- one object type newest first, so a page is the first rows of the index. The free-text search (q) is bounded to the
-- last 365 days by the adapter when no start date is given (AuditLogRepositoryAdapter), rather than a trigram index on
-- a label that is partly computed (employee-name fallback).
-- Foundation script: idempotent forever (executed at registration and again by Flyway). No data change.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V7__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SET LOCAL lock_timeout = '10s';

CREATE INDEX IF NOT EXISTS idx_audit_log_entity_occurred ON audit_log (entity_type, occurred_at DESC);
