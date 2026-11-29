-- P07 review — V95's second rule flagged every company holding a REGISTRATION event to FREE, but the refonte also
-- registers on FREE (TenantFactory, trial switched off): such a company is new, not a V1 one. The rule is now: a company
-- comes from V1 when it was created before the refonte's first public migration (V28) was installed, or when it holds a
-- REGISTRATION event to PREMIUM_TRIAL, PREMIUM or FREE that happened before that install.
--
-- This script unflags only the companies V95 flagged through that path wrongly: created after the V28 install, holding
-- a REGISTRATION to FREE after it, and no V1-era registration before it. A company flagged by hand (SQL, the bench)
-- through another path is left as it is.
--
-- Time zone: flyway_schema_history.installed_on is a timestamp WITHOUT time zone written in the session zone of the
-- run that installed V28 (the JVM zone the JDBC driver sends). It is read here as Africa/Douala time, the zone the Keevo
-- servers run in; were they on UTC, the error is one hour, which only matters for a company registered within that
-- hour around the refonte's first deploy.
--
-- The flag is SQL-only (no code path changes it). After unflagging a company whose plan-derived module rows were
-- already synced as ACTIVE (a plan change since V95), run the module backfill (super-admin) so its PLAN rows follow
-- the plan again; in production V95 and this script run in the same deploy, before any sync.
WITH v28 AS (
    SELECT (h.installed_on AT TIME ZONE 'Africa/Douala') AS at
    FROM public.flyway_schema_history h
    WHERE h.version = '28' AND h.success
    ORDER BY h.installed_rank
    LIMIT 1
)
UPDATE public.tenants t
SET migrated_from_v1 = false
FROM v28
WHERE t.migrated_from_v1
  AND t.created_at >= v28.at
  AND EXISTS (SELECT 1 FROM public.tenant_plan_events e
              WHERE e.tenant_id = t.id AND e.cause = 'REGISTRATION' AND e.to_plan = 'FREE'
                AND e.occurred_at >= v28.at)
  AND NOT EXISTS (SELECT 1 FROM public.tenant_plan_events e
                  WHERE e.tenant_id = t.id AND e.cause = 'REGISTRATION'
                    AND e.to_plan IN ('PREMIUM_TRIAL', 'PREMIUM', 'FREE')
                    AND e.occurred_at < v28.at);
