-- Synchro V1 → refonte, étape 1 (sur la base tampon, AVANT sa mise à niveau par la refonte).
-- Photographie ce qui vient réellement de la V1 : les colonnes de chaque table et la clé primaire de chaque ligne.
-- La fusion ne reprend ensuite que ces lignes-là (jamais une ligne fabriquée par les migrations sur la copie,
-- qui aurait un nouvel identifiant à chaque passage) et ne met à jour que ces colonnes-là.
\set ON_ERROR_STOP on
SET TimeZone = 'UTC';
SET client_min_messages = warning;
DROP SCHEMA IF EXISTS keevo_sync_v1 CASCADE;
CREATE SCHEMA keevo_sync_v1;

CREATE TABLE keevo_sync_v1.cols AS
SELECT c.table_schema::text AS sch, c.table_name::text AS tbl, c.column_name::text AS col
FROM information_schema.columns c
JOIN information_schema.tables t ON t.table_schema = c.table_schema AND t.table_name = c.table_name
WHERE t.table_type = 'BASE TABLE'
  AND c.table_schema NOT IN ('pg_catalog', 'information_schema', 'keevo_sync_v1');

CREATE TABLE keevo_sync_v1.keys (sch text NOT NULL, tbl text NOT NULL, k text NOT NULL);

DO $$
DECLARE
  r record;
  pk text[];
  expr text;
BEGIN
  FOR r IN
    SELECT n.nspname AS sch, c.relname AS tbl, c.oid
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE c.relkind = 'r' AND NOT c.relispartition
      AND n.nspname NOT IN ('pg_catalog', 'information_schema', 'keevo_sync_v1') AND n.nspname NOT LIKE 'pg_%'
  LOOP
    SELECT array_agg(a.attname::text ORDER BY array_position(i.indkey::int2[], a.attnum))
      INTO pk
    FROM pg_index i JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY (i.indkey)
    WHERE i.indrelid = r.oid AND i.indisprimary;
    CONTINUE WHEN pk IS NULL;
    IF array_length(pk, 1) = 1 THEN
      expr := format('%I::text', pk[1]);
    ELSE
      SELECT 'row(' || string_agg(format('%I', x), ', ') || ')::text' INTO expr FROM unnest(pk) x;
    END IF;
    EXECUTE format('INSERT INTO keevo_sync_v1.keys SELECT %L, %L, %s FROM %I.%I', r.sch, r.tbl, expr, r.sch, r.tbl);
  END LOOP;
END $$;

CREATE INDEX ON keevo_sync_v1.keys (sch, tbl);
SELECT count(*) AS lignes_v1 FROM keevo_sync_v1.keys;
