-- P07 decision 1 (owner, 29/11/2026) — « les fonctionnalités gratuites de V1 restent gratuites pour les entreprises
-- venues de V1 ». public.tenants.migrated_from_v1 marks a company that used Keevo V1: on the free plan it keeps the
-- modules alerts, report-config, advanced-reports, profitability and counting, and V1's limit of 3 employees
-- (V1Grandfathering, read by the module registry with the plan, and by the plan views).
--
-- Backfill, set-based and idempotent (only rows still false):
--   * a company created before the refonte's first public migration (V28) was installed — V1 ended at V27. Flyway's
--     installed_on is a timestamp WITHOUT time zone written in the session time zone of the run that installed it
--     (the JVM zone the JDBC driver sends): it is read back in the current session time zone, the same server and
--     configuration; when V28 is not in the history (a fresh database: it is installed with this script, after every
--     tenant), nothing is flagged by this rule;
--   * or a company holding a V1-era plan event: a REGISTRATION to PREMIUM_TRIAL, PREMIUM or FREE (the refonte
--     registers on its own trial plans).
-- Companies created afterwards default to false. Never unset here: a super-admin may flag or unflag a company by hand.
ALTER TABLE public.tenants ADD COLUMN IF NOT EXISTS migrated_from_v1 BOOLEAN NOT NULL DEFAULT false;

UPDATE public.tenants t
SET migrated_from_v1 = true
WHERE NOT t.migrated_from_v1
  AND (
        t.created_at < (SELECT h.installed_on AT TIME ZONE current_setting('TimeZone')
                        FROM public.flyway_schema_history h
                        WHERE h.version = '28' AND h.success
                        ORDER BY h.installed_rank
                        LIMIT 1)
     OR EXISTS (SELECT 1 FROM public.tenant_plan_events e
                WHERE e.tenant_id = t.id AND e.cause = 'REGISTRATION'
                  AND e.to_plan IN ('PREMIUM_TRIAL', 'PREMIUM', 'FREE'))
      );
