-- ─────────────────────────────────────────────────────────────────────────────
-- Module inventory — V6 (P07, PIL-06): the movement journal filtered on one actor (GET /stock/movements?actorId=…,
-- opened from a grouped « modifications de stock » notification) walks this index instead of scanning the table.
-- Idempotent; a plain CREATE INDEX (the journal tables of the live tenants are small; see V4 for the trade-off).
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V7__… script.
-- ─────────────────────────────────────────────────────────────────────────────
SET LOCAL lock_timeout = '10s';

CREATE INDEX IF NOT EXISTS idx_stock_movements_actor ON stock_movements (actor_id, occurred_at DESC);
