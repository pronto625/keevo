-- ─────────────────────────────────────────────────────────────────────────────
-- Module inventory — V5 (P07, S2): the other store of a transfer movement.
--
--   * stock_movements.counterpart_store_id — destination store on TRANSFER_OUT, source store on TRANSFER_IN, NULL for
--     every other movement; written by StockOperationService from now on, read by the movement journal (LEFT JOIN
--     stores → « Transfert envoyé → Boutique X »). Nullable, no foreign key (stores are never deleted; README rule):
--     ADD COLUMN is metadata-only, no table rewrite.
--
--   * Best-effort backfill of the transfer movements written before P07 (the spec asks it in this script; idempotent:
--     only rows still NULL, so the double run of registration and every later run change nothing more), two
--     set-based statements:
--       1. the transfer itself (stock_transfers): same product, same quantity, this store as source (TRANSFER_OUT,
--          closest transfer within [-2 min, +2 min] of its creation) or as destination (TRANSFER_IN, the closest
--          transfer created before the reception, up to 30 days);
--       2. still NULL: the audit entry STOCK_ADJUSTED of the same movement — same product, same store, direction told
--          by its metadata key (destinationStoreName / sourceStoreName), closest in time within [-5 s, +2 min] — and
--          the store bearing that name when exactly one store does. No JSON cast of value_after (text): a legacy
--          non-JSON value can never abort the upgrade.
--     A movement without a match stays NULL (the app shows it without the other store, as before).
--
-- MIGRATION POLICY: once applied, never edit this file — a change is a new V6__… script.
-- ─────────────────────────────────────────────────────────────────────────────
SET LOCAL lock_timeout = '10s';

ALTER TABLE stock_movements ADD COLUMN IF NOT EXISTS counterpart_store_id UUID;

WITH by_transfer AS (
    SELECT DISTINCT ON (m.id)
           m.id AS movement_id,
           CASE WHEN m.movement_type = 'TRANSFER_OUT' THEN t.destination_store_id ELSE t.source_store_id END
               AS counterpart
    FROM stock_movements m
    JOIN stock_transfers t
      ON t.product_id = m.product_id
     AND t.quantity = abs(m.quantity_change)
     AND ((m.movement_type = 'TRANSFER_OUT' AND t.source_store_id = m.store_id
           AND t.occurred_at BETWEEN m.occurred_at - INTERVAL '2 minutes' AND m.occurred_at + INTERVAL '2 minutes')
       OR (m.movement_type = 'TRANSFER_IN' AND t.destination_store_id = m.store_id
           AND t.occurred_at BETWEEN m.occurred_at - INTERVAL '30 days' AND m.occurred_at + INTERVAL '2 minutes'))
    WHERE m.movement_type IN ('TRANSFER_OUT', 'TRANSFER_IN')
      AND m.counterpart_store_id IS NULL
    ORDER BY m.id, abs(extract(EPOCH FROM (t.occurred_at - m.occurred_at)))
)
UPDATE stock_movements m
SET counterpart_store_id = x.counterpart
FROM by_transfer x
WHERE m.id = x.movement_id
  AND x.counterpart <> m.store_id
  AND m.counterpart_store_id IS NULL;

WITH matched AS (
    SELECT DISTINCT ON (m.id)
           m.id AS movement_id,
           m.store_id,
           COALESCE(a.metadata ->> 'destinationStoreName', a.metadata ->> 'sourceStoreName') AS store_name
    FROM stock_movements m
    JOIN audit_log a
      ON a.action = 'STOCK_ADJUSTED'
     AND a.entity_id = m.product_id
     AND a.store_id = m.store_id
     AND a.occurred_at BETWEEN m.occurred_at - INTERVAL '5 seconds' AND m.occurred_at + INTERVAL '2 minutes'
     AND ((m.movement_type = 'TRANSFER_OUT' AND a.metadata ? 'destinationStoreName')
       OR (m.movement_type = 'TRANSFER_IN' AND a.metadata ? 'sourceStoreName'))
    WHERE m.movement_type IN ('TRANSFER_OUT', 'TRANSFER_IN')
      AND m.counterpart_store_id IS NULL
    ORDER BY m.id, abs(extract(EPOCH FROM (a.occurred_at - m.occurred_at)))
),
unique_stores AS (
    SELECT st.name, min(CAST(st.id AS text)) AS id
    FROM stores st
    GROUP BY st.name
    HAVING count(*) = 1
)
UPDATE stock_movements m
SET counterpart_store_id = CAST(u.id AS uuid)
FROM matched x
JOIN unique_stores u ON u.name = x.store_name
WHERE m.id = x.movement_id
  AND CAST(u.id AS uuid) <> x.store_id
  AND m.counterpart_store_id IS NULL;
