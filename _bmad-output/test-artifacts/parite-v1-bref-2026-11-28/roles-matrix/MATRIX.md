# P09 — Matrice de cloisonnement par rôle (API)

Rejouable contre le backend local (base `keevo_e2e`, entreprise `kv_6s0qob`, boutique Akwa) :

```bash
KEEVO_OWNER_OTP=<code de revue OTP> KEEVO_EMP_PASSWORD=<mot de passe d'Awa> \
  python3 _bmad-output/test-artifacts/parite-v1-bref-2026-11-28/roles-matrix/matrix.py --manager
```

Aucun secret dans le script : les identifiants viennent de l'environnement (voir `SPEC.md` de l'epic P, « Verification
standard » §3). Code de sortie 1 dès qu'une ligne est KO.

## Phases

| Phase | Acteur | Ce qui est vérifié |
|-------|--------|--------------------|
| `plain` | Awa, employée d'Akwa sans rôle personnalisé | dépenses, résultat, équipe, annulation 403 ; ses ventes seulement ; prix d'achat masqué ; fournisseurs en lecture seule (REST et synchro) ; `/sync/devices` = ses appareils ; pages du propriétaire 403 |
| `rights` | Awa + un rôle personnalisé d'Akwa par droit (`SALE_CREATE` + un code) | chaque droit ouvre exactement sa ressource, limitée à Akwa (une autre boutique reste 403) ; le reste inchangé |
| `combined` | Awa + le rôle du scénario Redmi b (7 droits) | tout à la fois, Akwa seulement |
| `owner` | le propriétaire | non-régression : tout est ouvert, fournisseurs modifiables (REST et synchro), `/sync/devices` = toute l'entreprise |
| `manager` (`--manager`) | Esther, gérante d'Akwa (mot de passe posé le temps du test puis empreinte restaurée en base) | droits par défaut du gérant ; fournisseurs modifiables (REST et synchro) ; équipe d'Akwa ; `/sync/devices` = ses appareils |

Nettoyage : chaque rôle de test est retiré d'Awa puis supprimé ; chaque dépense de test supprimée ; l'empreinte du mot
de passe et l'indicateur « changement demandé » de la gérante restaurés ; un fournisseur créé par erreur (refus
manquant) est supprimé en base.

## Résultats

| Passage | Fichier | Résultat |
|---------|---------|----------|
| Avant P09 (backend `e529c261`) | `avant.txt` | 65 lignes KO : écritures fournisseur d'un employé acceptées (REST `POST/PATCH/DELETE`, synchro `CREATE/UPDATE/ARCHIVE_SUPPLIER`), `/sync/devices` listant les appareils de toute l'entreprise |
| Après P09 et revue (backend `59734afc`) | `apres.txt` | 358/358 OK |

Corrections côté serveur (P09) :
- `SupplierController` : `POST`, `PATCH`, `DELETE /suppliers` réservés à `OWNER` et `MANAGER` (403 `FORBIDDEN`) ; lectures inchangées.
- `CREATE/UPDATE/ARCHIVE/UNARCHIVE_SUPPLIER` (synchro) : `REJECTED FORBIDDEN` « Seuls le propriétaire et le gérant gèrent les fournisseurs » pour un employé ou un lecteur, avant toute lecture.
- `GET /sync/devices` : un non-propriétaire ne reçoit que ses appareils (filtre SQL `tenant_id` + `user_id`).

Corrections du script (2026-11-30) : en-tête `X-App-Version` (sans lui le serveur traite l'appel comme l'ancienne app,
qui ne connaît pas la gérante), un identifiant d'appareil par compte pour la synchro (sinon `DEVICE_ID_MISMATCH`),
comparaison de `/sync/devices` avec l'utilisateur sondé, restauration de l'indicateur de la gérante (valeur citée),
précondition « Awa sans rôle personnalisé » lue dans la liste de l'équipe (`GET /employees/{id}` répond 405).
