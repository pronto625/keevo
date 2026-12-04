#!/usr/bin/env bash
# Synchro V1 → refonte en AJOUT SEUL, toutes les 5 min (minuteur systemd keevo2-sync.timer).
# Copie déployée sur oracle dans ~/keevo-v2/scripts/ (source : ops/keevo-v2/ du dépôt).
#
#   1. pg_dump de la prod V1 (keevo_postgres, lecture seule) → base tampon keevo_v1_stage (dans keevo2_postgres),
#      réduite au pilote kv_11b5zm et au super-admin +237690399011 (scope-pilote.sql) ;
#   2. photographie des lignes et colonnes venues de la V1 (sync-snapshot-v1.sql) ;
#   3. mise au schéma de la refonte de la base tampon par l'API elle-même, dans un conteneur jetable sans aucun envoi
#      ni tâche planifiée, jamais exposé (keevo2_stage_migrator) ;
#   4. schéma complet de chaque entreprise apparue en V1, copié dans la refonte ;
#   5. fusion (sync-merge.sql) : ajoute ce qui manque, met à jour ce que la V1 a changé et que la refonte n'a pas
#      touché, ne supprime jamais rien.
# La V1 n'est jamais modifiée. Arrêt : touch ~/keevo-v2/logs/SYNC_ARRETEE (ou systemctl stop keevo2-sync.timer).
# Essai sur une autre base cible : TARGET_DB=keevo_essai scripts/sync-incremental.sh
set -euo pipefail
cd "$(dirname "$0")/.."
mkdir -p logs
LOG=logs/sync-incr.log
# Fin prévue : la V1 est décommissionnée le week-end du 05-06/12/2026 ; plus aucune synchro à partir du lundi
# 07/12/2026 00 h, heure du Cameroun (SYNC_FIN pour une autre date). Le minuteur se désactive alors seul.
SYNC_FIN=${SYNC_FIN:-2026-12-07T00:00:00+01:00}
if [ "$(date +%s)" -ge "$(date -d "$SYNC_FIN" +%s)" ]; then
  echo "$(date -Is) fin de la période de synchro ($SYNC_FIN) — minuteur désactivé" >> "$LOG"
  sudo -n systemctl disable --now keevo2-sync.timer >/dev/null 2>&1 || true
  exit 0
fi
[ -e logs/SYNC_ARRETEE ] && { echo "$(date -Is) synchro arrêtée (logs/SYNC_ARRETEE)" >> "$LOG"; exit 0; }
exec 9>logs/.sync.lock
flock -n 9 || { echo "$(date -Is) synchro précédente encore en cours — passage sauté" >> "$LOG"; exit 0; }
# journal borné (~5 Mo)
[ -f "$LOG" ] && [ "$(stat -c %s "$LOG")" -gt 5000000 ] && tail -c 2000000 "$LOG" > "$LOG.tmp" && mv "$LOG.tmp" "$LOG"
if [ -t 1 ]; then exec > >(tee -a "$LOG") 2>&1; else exec >> "$LOG" 2>&1; fi

TARGET_DB=${TARGET_DB:-keevo}
STAGE=keevo_v1_stage
MIGRATOR=keevo2_stage_migrator
SRC_DB=$(grep -E '^POSTGRES_DB=' ../keevo/.env | tail -1 | cut -d= -f2-)
SRC_USER=$(grep -E '^POSTGRES_USER=' ../keevo/.env | tail -1 | cut -d= -f2-)
IMAGE=$(docker inspect -f '{{.Config.Image}}' keevo2_backend)
PSQL=(docker exec -i keevo2_postgres psql -U keevo -v ON_ERROR_STOP=1 -q)
start=$(date +%s)
cleanup() { docker rm -f "$MIGRATOR" >/dev/null 2>&1 || true; }
trap cleanup EXIT
echo "=== $(date -Is) synchro V1 → refonte ($TARGET_DB, ajout seul)"

# 1. base tampon = instantané de la V1
"${PSQL[@]}" -d postgres -c "DROP DATABASE IF EXISTS ${STAGE} WITH (FORCE)" -c "CREATE DATABASE ${STAGE} OWNER keevo"
docker exec keevo_postgres pg_dump -U "${SRC_USER}" -d "${SRC_DB}" -Fc --no-owner --no-privileges \
  | docker exec -i keevo2_postgres pg_restore -U keevo -d ${STAGE} --no-owner --no-privileges --exit-on-error

# 1b. périmètre : le pilote et le super-admin retenu seulement (scope-pilote.sql)
"${PSQL[@]}" -d ${STAGE} -At < scripts/scope-pilote.sql | sed 's/^/copie V1 filtrée : /'

# 2. ce qui vient de la V1
"${PSQL[@]}" -d ${STAGE} -At < scripts/sync-snapshot-v1.sql | sed 's/^/lignes V1 : /'

# 3. mise au schéma de la refonte (même image que l'API en ligne), sans envoi ni tâche planifiée
cleanup
docker run -d --name "$MIGRATOR" --network keevo2_keevo2_net --memory 1g \
  --env-file .env \
  -e POSTGRES_HOST=postgres -e POSTGRES_PORT=5432 -e POSTGRES_DB=${STAGE} -e SPRING_PROFILES_ACTIVE=prod \
  -e KEEVO_SCHEDULING_ENABLED=false \
  -e KEEVO_WHATSAPP_PROVIDER=noop -e KEEVO_SMS_PROVIDERS= -e KEEVO_EMAIL_PROVIDERS= \
  -e KEEVO_FCM_ENABLED=false -e KEEVO_EXPO_PUSH_ENABLED=false \
  -e GOOGLE_APPLICATION_CREDENTIALS=/run/secrets/firebase \
  -e KEEVO_JWT_PRIVATE_KEY_PATH=file:/run/secrets/jwt/private_key.pem \
  -e KEEVO_JWT_PUBLIC_KEY_PATH=file:/run/secrets/jwt/public_key.pem \
  -v "$HOME/keevo/firebase-credentials.json:/run/secrets/firebase:ro" \
  -v "$HOME/keevo/keys:/run/secrets/jwt:ro" \
  "$IMAGE" >/dev/null
up=0
for i in $(seq 1 120); do
  st=$(docker inspect -f '{{.State.Status}}' "$MIGRATOR" 2>/dev/null || echo absent)
  if docker exec "$MIGRATOR" wget -qO- http://localhost:4500/actuator/health 2>/dev/null | grep -q '"UP"'; then up=1; break; fi
  [ "$st" = "running" ] || break
  sleep 5
done
if [ $up -ne 1 ]; then
  echo "ÉCHEC : la mise à niveau de la copie V1 n'a pas abouti — rien n'est écrit dans la refonte"
  docker logs --tail 60 "$MIGRATOR" 2>&1 || true
  exit 1
fi
docker stop -t 20 "$MIGRATOR" >/dev/null
echo "copie V1 mise au schéma de la refonte en $(( $(date +%s) - start )) s"

# 4. entreprises apparues en V1 : schéma copié tel quel (la fusion ajoute ensuite leurs lignes globales)
new_schemas=$("${PSQL[@]}" -d ${STAGE} -At -c "SELECT schema_name FROM public.tenants WHERE schema_name <> 'public'" \
  | while read -r s; do
      [ -n "$s" ] || continue
      exists=$("${PSQL[@]}" -d ${TARGET_DB} -At -c "SELECT 1 FROM pg_namespace WHERE nspname = '$s'" < /dev/null)
      if [ -z "$exists" ]; then echo "$s"; fi
    done)
for s in $new_schemas; do
  [[ $s =~ ^[a-z0-9_]+$ ]] || { echo "schéma au nom inattendu ignoré : $s"; continue; }
  echo "nouvelle entreprise : copie du schéma $s"
  docker exec keevo2_postgres pg_dump -U keevo -d ${STAGE} -Fc --no-owner --no-privileges -n "$s" \
    | docker exec -i keevo2_postgres pg_restore -U keevo -d ${TARGET_DB} --no-owner --no-privileges --exit-on-error --single-transaction
done

# 5. fusion (une transaction : en cas d'erreur, rien n'est écrit)
out=$(mktemp)
rc=0; "${PSQL[@]}" -d ${TARGET_DB} -v stage=${STAGE} < scripts/sync-merge.sql > "$out" 2>&1 || rc=$?
grep -vE '^(NOTICE:  (drop cascades|schema .* does not exist|extension .* already exists|relation .* already exists)|DETAIL:|.*does not exist, skipping|and [0-9]+ other objects|[a-z_]+ (to|on) )' "$out" || true
rm -f "$out"
[ $rc -eq 0 ] || { echo "ÉCHEC de la fusion (code $rc) — transaction annulée, rien n'est écrit"; exit $rc; }
echo "=== $(date -Is) synchro terminée en $(( $(date +%s) - start )) s"
