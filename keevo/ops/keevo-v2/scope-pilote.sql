-- Périmètre de la refonte (décision du 04/12/2026) : seule l'entreprise pilote (kv_11b5zm) et le super-admin
-- +237690399011 viennent de la V1 ; tout le reste repart de zéro dans la refonte.
-- Appliqué (1) à chaque synchro sur la base tampon, avant la photographie des lignes V1, et (2) une fois sur la base
-- de la refonte pour en retirer les comptes de test et les autres super-admins. Tout ou rien, rejouable.
-- Ne jamais exécuter sur keevo_postgres (la V1).
\set ON_ERROR_STOP on
SET client_min_messages = warning;
BEGIN;
-- Lignes d'audit et mouvements en ajout seul (déclencheurs) : contournés pour ce nettoyage uniquement.
SET LOCAL session_replication_role = replica;

CREATE TEMP TABLE keep_t ON COMMIT DROP AS
  SELECT id FROM public.tenants WHERE schema_name IN ('public', 'kv_11b5zm');
DO $$ BEGIN
  IF (SELECT count(*) FROM keep_t) <> 2 THEN RAISE EXCEPTION 'pilote ou espace super-admin introuvable'; END IF;
END $$;
CREATE TEMP TABLE drop_t ON COMMIT DROP AS
  SELECT id, schema_name, code FROM public.tenants WHERE id NOT IN (SELECT id FROM keep_t);
-- valeurs texte possibles d'une colonne tenant_id (identifiant, schéma ou code)
CREATE TEMP TABLE drop_txt ON COMMIT DROP AS
  SELECT id::text AS v FROM drop_t UNION SELECT schema_name FROM drop_t UNION SELECT code FROM drop_t;

-- comptes gardés : membres du pilote + le super-admin retenu
CREATE TEMP TABLE keep_u ON COMMIT DROP AS
  SELECT u.id FROM public.users u
  WHERE u.phone_number = '+237690399011'
     OR EXISTS (SELECT 1 FROM public.user_tenant_memberships m JOIN public.tenants t ON t.id = m.tenant_id
                WHERE m.user_id = u.id AND t.schema_name = 'kv_11b5zm');
CREATE TEMP TABLE drop_u ON COMMIT DROP AS
  SELECT id FROM public.users WHERE id NOT IN (SELECT id FROM keep_u);
-- numéros dont toute trace part (comptes retirés)
CREATE TEMP TABLE drop_phone ON COMMIT DROP AS
  SELECT phone_number AS p FROM public.users WHERE id IN (SELECT id FROM drop_u) AND phone_number IS NOT NULL
  UNION SELECT '+237655328018' UNION SELECT '+237681522412';

DO $$
DECLARE r record; n bigint;
BEGIN
  -- lignes globales des entreprises retirées
  FOR r IN SELECT table_name, column_name FROM information_schema.columns
           WHERE table_schema = 'public' AND column_name IN ('tenant_id', 'target_tenant_id') AND table_name <> 'tenants'
             AND table_name IN (SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE')
  LOOP
    EXECUTE format('DELETE FROM public.%I WHERE %I::text IN (SELECT v FROM drop_txt)', r.table_name, r.column_name);
  END LOOP;
  -- lignes des comptes retirés
  FOR r IN SELECT table_name, column_name FROM information_schema.columns
           WHERE table_schema = 'public' AND column_name IN ('user_id', 'invited_user_id') AND table_name <> 'users'
             AND table_name IN (SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE')
  LOOP
    EXECUTE format('DELETE FROM public.%I WHERE %I IN (SELECT id FROM drop_u)', r.table_name, r.column_name);
  END LOOP;
  -- traces par numéro (codes à usage unique, conversations, invitations…)
  FOR r IN SELECT c.table_name, c.column_name FROM information_schema.columns c
           WHERE c.table_schema = 'public' AND c.table_name <> 'users'
             AND c.column_name IN ('phone', 'phone_number', 'identifier', 'contact_phone', 'recipient', 'recipient_phone', 'to_phone')
             AND c.data_type IN ('character varying', 'text')
             AND c.table_name IN (SELECT table_name FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE')
  LOOP
    EXECUTE format('DELETE FROM public.%I WHERE %I IN (SELECT p FROM drop_phone)', r.table_name, r.column_name);
    GET DIAGNOSTICS n = ROW_COUNT;
    IF n > 0 THEN RAISE WARNING 'public.%.% : % ligne(s) retirée(s) par numéro', r.table_name, r.column_name, n; END IF;
  END LOOP;
  -- schémas des entreprises retirées
  FOR r IN SELECT schema_name FROM drop_t WHERE schema_name <> 'public'
           AND EXISTS (SELECT 1 FROM pg_namespace WHERE nspname = drop_t.schema_name) LOOP
    EXECUTE format('DROP SCHEMA %I CASCADE', r.schema_name);
  END LOOP;
END $$;

DELETE FROM public.users   WHERE id IN (SELECT id FROM drop_u);
DELETE FROM public.tenants WHERE id IN (SELECT id FROM drop_t);
-- état de synchro des lignes retirées (base de la refonte seulement)
DO $$ BEGIN
  IF to_regclass('keevo_sync.row_state') IS NOT NULL THEN
    DELETE FROM keevo_sync.row_state WHERE sch IN (SELECT schema_name FROM drop_t);
  END IF;
END $$;
COMMIT;

SELECT 'entreprises' AS quoi, count(*) FROM public.tenants
UNION ALL SELECT 'comptes', count(*) FROM public.users
UNION ALL SELECT 'super-admins', count(*) FROM public.users WHERE role = 'SUPER_ADMIN'
UNION ALL SELECT 'ventes pilote', count(*) FROM kv_11b5zm.sales;
