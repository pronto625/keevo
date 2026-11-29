-- ─────────────────────────────────────────────────────────────────────────────
-- Module pos — V7 (P07, FUS-NFR11): the last / previous closure of a store by closure time.
--
-- findLastClosureForStore and findPreviousForStore (« ORDER BY closed_at DESC LIMIT 1 » per store) run on every
-- hourly tick of the automatic closure (and now its catch-up) and on every closure read; idx_day_closures_store_date
-- orders by closure_date, not closed_at, so they sorted every closure of the store. This index serves them directly.
-- Foundation script: idempotent forever (executed at registration and again by Flyway). No data change.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V8__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SET LOCAL lock_timeout = '10s';

CREATE INDEX IF NOT EXISTS idx_day_closures_store_closed ON day_closures (store_id, closed_at DESC);
