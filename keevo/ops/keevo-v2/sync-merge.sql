-- Synchro V1 → refonte, étape 3 : fusion de la base tampon (V1 mise au schéma de la refonte) dans la base de la
-- refonte. Exécuté sur la base de la refonte (variable psql :stage = nom de la base tampon).
--
-- Règles (rien n'est jamais supprimé dans la refonte) :
--   * une ligne venue de la V1 et absente de la refonte est AJOUTÉE ;
--   * une ligne que la refonte a supprimée après l'avoir reçue n'est pas recréée ;
--   * une ligne présente des deux côtés n'est MISE À JOUR que si la V1 l'a changée depuis la synchro précédente
--     ET que la refonte ne l'a pas touchée (empreinte inchangée). Si les deux l'ont changée, la refonte garde sa
--     version (conflit compté et journalisé). C'est ce qui garde juste le stock d'une entreprise qui n'a pas
--     encore basculé ;
--   * seules les colonnes qui existaient en V1 sont comparées et mises à jour ;
--   * une entreprise apparue en V1 arrive entière : son schéma est copié avant (script), ses lignes globales ici.
-- Tout se fait dans une seule transaction : en cas d'erreur, rien n'est écrit.
\set ON_ERROR_STOP on
SET TimeZone = 'UTC';
SET client_min_messages = warning;

CREATE EXTENSION IF NOT EXISTS postgres_fdw;
CREATE SCHEMA IF NOT EXISTS keevo_sync;
CREATE TABLE IF NOT EXISTS keevo_sync.row_state (
  sch text NOT NULL, tbl text NOT NULL, k text NOT NULL, h text NOT NULL,
  PRIMARY KEY (sch, tbl, k));
CREATE TABLE IF NOT EXISTS keevo_sync.runs (
  id bigserial PRIMARY KEY, started_at timestamptz NOT NULL DEFAULT now(), finished_at timestamptz,
  inserted int, updated int, conflicts int, refused int, deleted_kept int, orphans int, details jsonb);
COMMENT ON SCHEMA keevo_sync IS 'Synchro V1 → refonte (ops/keevo-v2/sync-incremental.sh) : empreintes et journal, hors application';

-- Lien vers la base tampon (socket local du conteneur, super-utilisateur : pas de mot de passe à stocker)
DROP SERVER IF EXISTS v1stage CASCADE;
SELECT format('CREATE SERVER v1stage FOREIGN DATA WRAPPER postgres_fdw OPTIONS (host %L, dbname %L, fetch_size %L)',
              '/var/run/postgresql', :'stage', '10000') \gexec
CREATE USER MAPPING FOR CURRENT_USER SERVER v1stage OPTIONS (user 'keevo');

DO $$
DECLARE s text;
BEGIN
  FOR s IN SELECT nspname FROM pg_namespace WHERE nspname LIKE 'keevo_sync_f\_%' LOOP
    EXECUTE format('DROP SCHEMA %I CASCADE', s);
  END LOOP;
END $$;
CREATE SCHEMA keevo_sync_f_v1;
IMPORT FOREIGN SCHEMA keevo_sync_v1 FROM SERVER v1stage INTO keevo_sync_f_v1;
CREATE SCHEMA keevo_sync_f_public;
IMPORT FOREIGN SCHEMA public FROM SERVER v1stage INTO keevo_sync_f_public;
-- Schémas des entreprises de la V1 présents dans la refonte (ceux des nouvelles viennent d'être copiés)
SELECT format('CREATE SCHEMA %I; IMPORT FOREIGN SCHEMA %I FROM SERVER v1stage INTO %I',
              'keevo_sync_f_' || t.schema_name, t.schema_name, 'keevo_sync_f_' || t.schema_name)
FROM keevo_sync_f_public.tenants t
WHERE t.schema_name <> 'public' AND EXISTS (SELECT 1 FROM pg_namespace n WHERE n.nspname = t.schema_name) \gexec

SET client_min_messages = notice;
BEGIN;
-- Pas de déclencheurs pendant la fusion (clés étrangères comprises : l'ordre des tables est alors libre) ; les
-- notifications d'état d'accès sont renvoyées à la main à la fin, les lignes orphelines comptées.
SET LOCAL session_replication_role = replica;

DO $merge$
DECLARE
  skip_tbls text[] := ARRAY['flyway_schema_history', 'shedlock', 'data_migrations', 'platform_health_samples',
                            'event_listener_receipt', 'event_publication', 'event_publication_archive',
                            'expo_push_tickets'];
  new_vals text[];
  new_schemas text[];
  t record;
  pk text[]; cols text[]; cmp text[]; v1c text[];
  is_v1 boolean; whole boolean;
  conds text[]; filt text; join_c text; hs text; ht text; ks text; kx text; ident_clause text;
  n_cand int; n_ins int; n_upd int; n_conf int; n_del int; n_new int; n_ref int;
  tot_ins int := 0; tot_upd int := 0; tot_conf int := 0; tot_ref int := 0; tot_del int := 0; tot_orph int := 0;
  v_details jsonb := '[]'::jsonb;
  touched text[] := '{}';
  run_id bigint;
  fk record; n_orph int;
BEGIN
  INSERT INTO keevo_sync.runs DEFAULT VALUES RETURNING id INTO run_id;

  -- Entreprises de la V1 absentes de la refonte (identifiant, nom de schéma et code : certaines colonnes
  -- tenant_id en texte portent le schéma)
  SELECT array_agg(DISTINCT s.schema_name::text) FILTER (WHERE s.schema_name <> 'public'),
         array_agg(DISTINCT v)
    INTO new_schemas, new_vals
  FROM keevo_sync_f_public.tenants s
  CROSS JOIN LATERAL unnest(ARRAY[s.id::text, s.schema_name::text, s.code::text]) v
  WHERE NOT EXISTS (SELECT 1 FROM public.tenants l WHERE l.id = s.id);
  new_vals := coalesce(new_vals, '{}'); new_schemas := coalesce(new_schemas, '{}');
  IF EXISTS (SELECT 1 FROM unnest(new_schemas) x WHERE NOT EXISTS (SELECT 1 FROM pg_namespace n WHERE n.nspname = x)) THEN
    RAISE EXCEPTION 'nouvelle(s) entreprise(s) sans schéma copié : %',
      (SELECT string_agg(x, ', ') FROM unnest(new_schemas) x WHERE NOT EXISTS (SELECT 1 FROM pg_namespace n WHERE n.nspname = x));
  END IF;
  IF cardinality(new_vals) > 0 THEN
    RAISE NOTICE 'nouvelles entreprises V1 : %', array_to_string(new_schemas, ', ');
  END IF;

  CREATE TEMP TABLE _v1cols ON COMMIT DROP AS SELECT * FROM keevo_sync_f_v1.cols;
  CREATE TEMP TABLE _v1keys ON COMMIT DROP AS SELECT * FROM keevo_sync_f_v1.keys;
  CREATE INDEX ON _v1keys (sch, tbl, k);
  ANALYZE _v1keys;

  FOR t IN
    SELECT n.nspname::text AS sch, c.relname::text AS tbl, c.oid
    FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
    WHERE c.relkind = 'r' AND NOT c.relispartition
      AND (n.nspname = 'public' OR n.nspname IN (SELECT schema_name FROM keevo_sync_f_public.tenants))
      AND c.relname <> ALL (skip_tbls) AND c.relname NOT LIKE 'flyway\_history\_%'
      AND EXISTS (SELECT 1 FROM pg_class fc JOIN pg_namespace fn ON fn.oid = fc.relnamespace
                  WHERE fc.relkind = 'f' AND fn.nspname = 'keevo_sync_f_' || n.nspname AND fc.relname = c.relname)
    ORDER BY 1, 2
  LOOP
    DROP TABLE IF EXISTS _c, _l, _u, _chg;

    SELECT array_agg(a.attname::text ORDER BY array_position(i.indkey::int2[], a.attnum)) INTO pk
    FROM pg_index i JOIN pg_attribute a ON a.attrelid = i.indrelid AND a.attnum = ANY (i.indkey)
    WHERE i.indrelid = t.oid AND i.indisprimary;
    CONTINUE WHEN pk IS NULL;

    -- colonnes communes (refonte ∩ tampon), sans colonne générée
    SELECT array_agg(a.attname::text ORDER BY a.attnum) INTO cols
    FROM pg_attribute a
    WHERE a.attrelid = t.oid AND a.attnum > 0 AND NOT a.attisdropped AND a.attgenerated = ''
      AND EXISTS (SELECT 1 FROM pg_attribute fa JOIN pg_class fc ON fc.oid = fa.attrelid
                  JOIN pg_namespace fn ON fn.oid = fc.relnamespace
                  WHERE fn.nspname = 'keevo_sync_f_' || t.sch AND fc.relname = t.tbl
                    AND fa.attname = a.attname AND NOT fa.attisdropped);
    CONTINUE WHEN cols IS NULL OR NOT (pk <@ cols);

    SELECT array_agg(col) INTO v1c FROM _v1cols WHERE sch = t.sch AND tbl = t.tbl;
    is_v1 := v1c IS NOT NULL;
    whole := t.sch = ANY (new_schemas);   -- schéma tout juste copié : tout vient de la V1 mise à niveau
    cmp := ARRAY(SELECT x FROM unnest(cols) x
                 WHERE x <> ALL (pk) AND (NOT is_v1 OR x = ANY (v1c)));

    -- clé texte et empreinte, côté tampon (alias s) et côté refonte (alias t)
    IF cardinality(pk) = 1 THEN
      ks := format('s.%I::text', pk[1]); kx := format('x.%I::text', pk[1]);
    ELSE
      ks := 'row(' || (SELECT string_agg(format('s.%I', x), ', ') FROM unnest(pk) x) || ')::text';
      kx := 'row(' || (SELECT string_agg(format('x.%I', x), ', ') FROM unnest(pk) x) || ')::text';
    END IF;
    IF cardinality(cmp) = 0 THEN
      hs := '''-'''; ht := '''-''';
    ELSE
      hs := 'md5(row(' || (SELECT string_agg(format('s.%I', x), ', ') FROM unnest(cmp) x) || ')::text)';
      ht := 'md5(row(' || (SELECT string_agg(format('t.%I', x), ', ') FROM unnest(cmp) x) || ')::text)';
    END IF;
    join_c := (SELECT string_agg(format('t.%I = c.%I', x, x), ' AND ') FROM unnest(pk) x);

    -- lignes candidates : venues de la V1, ou d'une entreprise nouvelle
    conds := '{}';
    IF whole THEN
      conds := conds || 'true'::text;
    ELSE
      IF is_v1 THEN
        conds := conds || format('%s IN (SELECT k FROM _v1keys WHERE sch = %L AND tbl = %L)', ks, t.sch, t.tbl);
      END IF;
      IF t.sch = 'public' AND cardinality(new_vals) > 0 THEN
        IF 'tenant_id' = ANY (cols) THEN conds := conds || 's.tenant_id::text = ANY ($1)'::text; END IF;
        IF 'target_tenant_id' = ANY (cols) THEN conds := conds || 's.target_tenant_id::text = ANY ($1)'::text; END IF;
      END IF;
    END IF;
    CONTINUE WHEN cardinality(conds) = 0;
    filt := array_to_string(conds, ' OR ');

    EXECUTE format('CREATE TEMP TABLE _c ON COMMIT DROP AS SELECT %s AS _k, %s AS _h, %s FROM %I.%I s WHERE %s',
                   ks, hs, (SELECT string_agg(format('s.%I', x), ', ') FROM unnest(cols) x),
                   'keevo_sync_f_' || t.sch, t.tbl, filt) USING new_vals;
    GET DIAGNOSTICS n_cand = ROW_COUNT;
    CONTINUE WHEN n_cand = 0;
    CREATE INDEX ON _c (_k);

    -- Clôture de journée : la refonte clôt seule le soir une boutique d'une entreprise qui n'a pas encore basculé,
    -- parfois sur des ventes incomplètes (0 vente). La clôture de la V1 du même jour la remplace si elle est
    -- manuelle ou si elle compte au moins autant de ventes. Une clôture manuelle de la refonte n'est jamais
    -- touchée ; une entreprise basculée garde ses clôtures (la V1 n'y voit plus de ventes).
    IF t.tbl = 'day_closures' AND t.sch <> 'public'
       AND ARRAY['id', 'store_id', 'closure_date', 'is_automatic', 'total_sales'] <@ cols THEN
      EXECUTE format('DELETE FROM %I.day_closures d USING _c c WHERE d.store_id = c.store_id '
                     || 'AND d.closure_date = c.closure_date AND d.id <> c.id AND d.is_automatic '
                     || 'AND (NOT c.is_automatic OR c.total_sales >= d.total_sales)', t.sch);
      GET DIAGNOSTICS n_orph = ROW_COUNT;
      IF n_orph > 0 THEN
        RAISE NOTICE '%.day_closures : % clôture(s) automatique(s) de la refonte remplacée(s) par celle de la V1', t.sch, n_orph;
        v_details := v_details || jsonb_build_object('table', t.sch || '.day_closures', 'auto_remplacees', n_orph);
      END IF;
    END IF;

    EXECUTE format('CREATE TEMP TABLE _l ON COMMIT DROP AS SELECT c._k, %s AS _h FROM %I.%I t JOIN _c c ON %s',
                   ht, t.sch, t.tbl, join_c);
    CREATE INDEX ON _l (_k);

    -- première rencontre d'une ligne présente des deux côtés : l'état connu est celui de la refonte
    INSERT INTO keevo_sync.row_state (sch, tbl, k, h)
    SELECT t.sch, t.tbl, l._k, l._h FROM _l l ON CONFLICT DO NOTHING;

    -- absentes de la refonte
    SELECT count(*) FILTER (WHERE st.k IS NOT NULL), count(*) FILTER (WHERE st.k IS NULL) INTO n_del, n_new
    FROM _c c LEFT JOIN keevo_sync.row_state st ON st.sch = t.sch AND st.tbl = t.tbl AND st.k = c._k
    WHERE NOT EXISTS (SELECT 1 FROM _l l WHERE l._k = c._k);

    n_ins := 0;
    IF n_new > 0 THEN
      ident_clause := CASE WHEN EXISTS (SELECT 1 FROM pg_attribute a WHERE a.attrelid = t.oid AND a.attidentity = 'a'
                                         AND a.attname = ANY (cols))
                           THEN 'OVERRIDING SYSTEM VALUE' ELSE '' END;
      CREATE TEMP TABLE _chg (_k text) ON COMMIT DROP;
      EXECUTE format(
        'WITH ins AS (INSERT INTO %I.%I AS x (%s) %s SELECT %s FROM _c c '
        || 'WHERE NOT EXISTS (SELECT 1 FROM _l l WHERE l._k = c._k) '
        || 'AND NOT EXISTS (SELECT 1 FROM keevo_sync.row_state st WHERE st.sch = %L AND st.tbl = %L AND st.k = c._k) '
        || 'ON CONFLICT DO NOTHING RETURNING %s AS _k), '
        || 'st AS (INSERT INTO keevo_sync.row_state (sch, tbl, k, h) SELECT %L, %L, ins._k, c._h FROM ins JOIN _c c ON c._k = ins._k RETURNING k) '
        || 'INSERT INTO _chg SELECT k FROM st',
        t.sch, t.tbl, (SELECT string_agg(format('%I', x), ', ') FROM unnest(cols) x), ident_clause,
        (SELECT string_agg(format('c.%I', x), ', ') FROM unnest(cols) x),
        t.sch, t.tbl, kx, t.sch, t.tbl);
      GET DIAGNOSTICS n_ins = ROW_COUNT;
      IF n_ins > 0 THEN touched := touched || (t.sch || '.' || t.tbl); END IF;
    ELSE
      CREATE TEMP TABLE _chg (_k text) ON COMMIT DROP;
    END IF;
    n_ref := n_new - n_ins;

    -- changées en V1 depuis la synchro précédente
    CREATE TEMP TABLE _u ON COMMIT DROP AS
      SELECT c._k, c._h AS new_h, st.h AS old_h, l._h AS live_h
      FROM _c c JOIN _l l ON l._k = c._k
      JOIN keevo_sync.row_state st ON st.sch = t.sch AND st.tbl = t.tbl AND st.k = c._k
      WHERE c._h <> st.h;
    n_upd := 0;
    SELECT count(*) INTO n_conf FROM _u WHERE live_h <> old_h;
    IF cardinality(cmp) > 0 AND EXISTS (SELECT 1 FROM _u WHERE live_h = old_h) THEN
      EXECUTE format('UPDATE %I.%I t SET (%s) = ROW(%s) FROM _c c JOIN _u u ON u._k = c._k '
                     || 'WHERE %s AND u.live_h = u.old_h',
                     t.sch, t.tbl,
                     (SELECT string_agg(format('%I', x), ', ') FROM unnest(cmp) x),
                     (SELECT string_agg(format('c.%I', x), ', ') FROM unnest(cmp) x), join_c);
      GET DIAGNOSTICS n_upd = ROW_COUNT;
      INSERT INTO _chg SELECT _k FROM _u WHERE live_h = old_h;
    END IF;
    UPDATE keevo_sync.row_state st SET h = u.new_h FROM _u u
    WHERE st.sch = t.sch AND st.tbl = t.tbl AND st.k = u._k;

    -- état d'accès (cache de l'API) : mêmes notifications que les déclencheurs neutralisés
    IF t.sch = 'public' AND t.tbl = 'tenants' THEN
      PERFORM pg_notify('keevo_access_state', 't:' || x.schema_name) FROM public.tenants x WHERE x.id::text IN (SELECT _k FROM _chg);
    ELSIF t.sch = 'public' AND t.tbl = 'tenant_roles' THEN
      PERFORM pg_notify('keevo_access_state', 't:' || y.schema_name)
      FROM public.tenant_roles x JOIN public.tenants y ON y.id = x.tenant_id WHERE x.id::text IN (SELECT _k FROM _chg);
    ELSIF t.sch = 'public' AND t.tbl IN ('user_tenant_memberships', 'refresh_tokens') THEN
      EXECUTE format('SELECT pg_notify(''keevo_access_state'', ''u:'' || x.user_id::text) FROM public.%I x '
                     || 'WHERE x.id::text IN (SELECT _k FROM _chg)', t.tbl);
    END IF;

    IF n_ins + n_upd + n_conf + n_ref + n_del > 0 THEN
      v_details := v_details || jsonb_build_object('table', t.sch || '.' || t.tbl, 'ajoutees', n_ins, 'maj', n_upd,
        'conflits', n_conf, 'refusees', n_ref, 'supprimees_refonte', n_del);
      RAISE NOTICE '%.% : % ajoutée(s), % mise(s) à jour, % conflit(s) (refonte gardée), % refusée(s), % supprimée(s) côté refonte (non recréées)',
        t.sch, t.tbl, n_ins, n_upd, n_conf, n_ref, n_del;
      IF n_ref > 0 THEN
        RAISE WARNING '%.% : % ligne(s) V1 refusée(s) (doublon sur une autre clé unique), ex. %', t.sch, t.tbl, n_ref,
          (SELECT string_agg(c._k, ', ') FROM (SELECT c._k FROM _c c
             WHERE NOT EXISTS (SELECT 1 FROM _l l WHERE l._k = c._k)
               AND NOT EXISTS (SELECT 1 FROM _chg g WHERE g._k = c._k)
               AND NOT EXISTS (SELECT 1 FROM keevo_sync.row_state st WHERE st.sch = t.sch AND st.tbl = t.tbl AND st.k = c._k)
             LIMIT 3) c);
      END IF;
    END IF;
    tot_ins := tot_ins + n_ins; tot_upd := tot_upd + n_upd; tot_conf := tot_conf + n_conf;
    tot_ref := tot_ref + n_ref; tot_del := tot_del + n_del;
  END LOOP;

  -- lignes ajoutées qui pointent vers une ligne absente (clé étrangère d'une colonne)
  FOR fk IN
    SELECT cn.nspname AS csch, cc.relname AS ctbl, ca.attname AS ccol, pn.nspname AS psch, pc.relname AS ptbl, pa.attname AS pcol
    FROM pg_constraint k
    JOIN pg_class cc ON cc.oid = k.conrelid JOIN pg_namespace cn ON cn.oid = cc.relnamespace
    JOIN pg_class pc ON pc.oid = k.confrelid JOIN pg_namespace pn ON pn.oid = pc.relnamespace
    JOIN pg_attribute ca ON ca.attrelid = k.conrelid AND ca.attnum = k.conkey[1]
    JOIN pg_attribute pa ON pa.attrelid = k.confrelid AND pa.attnum = k.confkey[1]
    WHERE k.contype = 'f' AND cardinality(k.conkey) = 1 AND (cn.nspname || '.' || cc.relname) = ANY (touched)
  LOOP
    EXECUTE format('SELECT count(*) FROM %I.%I c WHERE c.%I IS NOT NULL AND NOT EXISTS (SELECT 1 FROM %I.%I p WHERE p.%I = c.%I)',
                   fk.csch, fk.ctbl, fk.ccol, fk.psch, fk.ptbl, fk.pcol, fk.ccol) INTO n_orph;
    IF n_orph > 0 THEN
      RAISE WARNING 'orphelines : %.%.% → %.% : %', fk.csch, fk.ctbl, fk.ccol, fk.psch, fk.ptbl, n_orph;
      v_details := v_details || jsonb_build_object('orphelines', fk.csch || '.' || fk.ctbl || '.' || fk.ccol, 'n', n_orph);
      tot_orph := tot_orph + n_orph;
    END IF;
  END LOOP;

  UPDATE keevo_sync.runs SET finished_at = clock_timestamp(), inserted = tot_ins, updated = tot_upd,
    conflicts = tot_conf, refused = tot_ref, deleted_kept = tot_del, orphans = tot_orph, details = v_details
  WHERE id = run_id;
  RAISE NOTICE 'BILAN : % ajoutée(s), % mise(s) à jour, % conflit(s), % refusée(s), % supprimée(s) côté refonte, % orpheline(s)',
    tot_ins, tot_upd, tot_conf, tot_ref, tot_del, tot_orph;
END $merge$;

COMMIT;

DELETE FROM keevo_sync.runs WHERE started_at < now() - interval '30 days';
