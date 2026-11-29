-- ─────────────────────────────────────────────────────────────────────────────
-- Module pos — V5 (P05 K10, FUS-NFR11): partial index of the sales waiting for validation.
--
-- The product list tells, for each draft product, the store of its pending sale(s) (one grouped query per page:
-- sales PENDING_VALIDATION joined to sale_items by idx_sale_items_sale_id). Pending sales are a handful among all the
-- sales: this partial index keeps that read an index scan instead of a scan of the whole sales table.
-- Foundation script: idempotent forever (executed at registration and again by Flyway). No data change.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V6__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SET LOCAL lock_timeout = '10s';

CREATE INDEX IF NOT EXISTS idx_sales_pending_validation ON sales (store_id) WHERE status = 'PENDING_VALIDATION';
