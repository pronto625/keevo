-- ─────────────────────────────────────────────────────────────────────────────
-- Module inventory — V4 (Story P04, parité V1, FUS-NFR11): time index of the company-wide movement journal.
--
-- GET /api/v1/stock/movements without a store or product filter reads the newest movements of the whole company
-- (ORDER BY occurred_at DESC, id DESC LIMIT n). The existing indexes lead with product_id or store_id, so that page
-- scanned and sorted the table; this one makes it an index range scan. Store / product filters keep using
-- idx_stock_movements_store / idx_stock_movements_product.
-- Foundation script: idempotent forever (executed at registration and again by Flyway). No data change.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V5__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SET LOCAL lock_timeout = '10s';

CREATE INDEX IF NOT EXISTS idx_stock_movements_occurred_at ON stock_movements (occurred_at DESC, id DESC);
