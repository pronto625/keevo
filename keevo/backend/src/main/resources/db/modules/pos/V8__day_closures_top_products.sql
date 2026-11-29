-- ─────────────────────────────────────────────────────────────────────────────
-- Module pos — V8 (P07, C-10): the best sellers of a day closure, frozen with the rest of its summary.
--
-- day_closures.top_products — JSON text [{productName, quantity, revenue}] (≤ 3, COMPLETED sales of the closure,
-- most units first), written by CloseDayService; NULL for a closure made before P07 (the read path computes it then).
-- Nullable: ADD COLUMN is metadata-only. Mirrored on the public template table by public V97 (boot validation).
-- Foundation script: idempotent forever (executed at registration and again by Flyway). No data change.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V9__… script.
-- ─────────────────────────────────────────────────────────────────────────────

SET LOCAL lock_timeout = '10s';

ALTER TABLE day_closures ADD COLUMN IF NOT EXISTS top_products TEXT;
