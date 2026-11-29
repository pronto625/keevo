-- ─────────────────────────────────────────────────────────────────────────────
-- Module inventory — V4 (Story P04, parité V1): intentionally empty.
--
-- First version created idx_stock_movements_occurred_at (occurred_at DESC, id DESC) for the company-wide movement
-- journal (GET /api/v1/stock/movements) with a plain CREATE INDEX inside the migration transaction, which blocks
-- writes on a big stock_movements table. P04 review: the journal now orders by (occurred_at DESC, CAST(id AS text)
-- DESC) and walks backward idx_stock_movements_sync_keyset (occurred_at, (id::text)), the keyset pull index listed in
-- SyncKeysetIndex and built CONCURRENTLY by SyncKeysetIndexJob — no new index is needed. The script is kept (as a
-- no-op) so the version stays in the history of the schemas that already applied it (their Flyway checksum was
-- repaired); the index it left there is unused and harmless.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V5__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SELECT 1;
