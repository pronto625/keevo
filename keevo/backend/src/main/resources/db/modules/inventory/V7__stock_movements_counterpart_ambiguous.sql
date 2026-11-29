-- ─────────────────────────────────────────────────────────────────────────────
-- Module inventory — V7 (P07 review, S2): V5's backfill must only keep unique matches.
--
-- V5 step 1 chose the closest transfer when several matched a movement (same product, quantity and store within the
-- window): with two transfers of the same product and quantity to different stores, the movement could get the wrong
-- counterpart. V5 is released (applied on the bench), so this script clears those guesses: a TRANSFER_OUT / IN movement
-- older than V5's own run whose matching transfers name more than one counterpart store gets NULL back (the app then
-- shows the movement without the other store). Movements written since V5 carry the counterpart set by the code and
-- are never touched. V5's audit fallback (step 2) already kept unique store names only.
--
-- « Older than V5's run » = occurred_at before flyway_history_inventory.installed_on of version 5, a timestamp without
-- time zone read as Africa/Douala time (the zone the Keevo servers run in). Inside the registration transaction (a new
-- tenant: no history table yet, no movement) the script does nothing. Idempotent.
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V8__… script.
-- ─────────────────────────────────────────────────────────────────────────────
SET LOCAL lock_timeout = '10s';

DO $$
DECLARE
    v5_at timestamptz;
BEGIN
    IF to_regclass('flyway_history_inventory') IS NULL THEN
        RETURN;
    END IF;
    EXECUTE 'SELECT installed_on AT TIME ZONE ''Africa/Douala'' FROM flyway_history_inventory '
         || 'WHERE version = ''5'' AND success ORDER BY installed_rank LIMIT 1' INTO v5_at;
    IF v5_at IS NULL THEN
        RETURN;
    END IF;
    UPDATE stock_movements m
    SET counterpart_store_id = NULL
    WHERE m.counterpart_store_id IS NOT NULL
      AND m.movement_type IN ('TRANSFER_OUT', 'TRANSFER_IN')
      AND m.occurred_at < v5_at
      AND (SELECT count(DISTINCT CASE WHEN m.movement_type = 'TRANSFER_OUT' THEN t.destination_store_id
                                      ELSE t.source_store_id END)
           FROM stock_transfers t
           WHERE t.product_id = m.product_id
             AND t.quantity = abs(m.quantity_change)
             AND ((m.movement_type = 'TRANSFER_OUT' AND t.source_store_id = m.store_id
                   AND t.occurred_at BETWEEN m.occurred_at - INTERVAL '2 minutes' AND m.occurred_at + INTERVAL '2 minutes')
               OR (m.movement_type = 'TRANSFER_IN' AND t.destination_store_id = m.store_id
                   AND t.occurred_at BETWEEN m.occurred_at - INTERVAL '30 days' AND m.occurred_at + INTERVAL '2 minutes'))
          ) > 1;
END $$;
