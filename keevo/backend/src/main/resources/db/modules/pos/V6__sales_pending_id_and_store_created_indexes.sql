-- ─────────────────────────────────────────────────────────────────────────────
-- Module pos — V6 (P05 review, FUS-NFR11): two indexes for the P05 reads.
--
-- 1. idx_sales_pending_validation_id — the draft products' pending-sale store (one grouped query per product list)
--    joins sale_items to the pending sales by sales.id: a partial index on (id) carrying store_id serves that join
--    (V5's key, store_id, is not the lookup column; V5 stays as released).
-- 2. idx_sales_store_created_at — the earliest sale a day closure counts reads two bounded branches: the window on
--    (store_id, occurred_at) (existing idx_sales_store_occurred_at) and the late offline sales on (store_id,
--    created_at), which had no index.
-- Foundation script: idempotent forever (executed at registration and again by Flyway). No data change.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V7__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SET LOCAL lock_timeout = '10s';

CREATE INDEX IF NOT EXISTS idx_sales_pending_validation_id ON sales (id) INCLUDE (store_id)
    WHERE status = 'PENDING_VALIDATION';

CREATE INDEX IF NOT EXISTS idx_sales_store_created_at ON sales (store_id, created_at);
