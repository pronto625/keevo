#!/usr/bin/env python3
"""
P09 — matrice de cloisonnement par rôle, rejouable contre le backend local (base keevo_e2e, entreprise kv_6s0qob).

Comptes de test (voir SPEC.md de l'epic P, « Verification standard » §3) — passés par l'environnement, jamais écrits ici :
  KEEVO_OWNER_PHONE (défaut +237690000001)   KEEVO_OWNER_OTP   (code de revue OTP du backend local)
  KEEVO_EMP_PHONE   (défaut +237690000050)   KEEVO_EMP_PASSWORD
Options : --manager  ajoute la phase « gérante » (Esther Manga, gérante d'Akwa ; mot de passe posé le temps du test puis
                     son empreinte et « changement demandé » restaurés en base par docker).
          --only <phase>  plain | rights | combined | owner | manager

Chaque ligne : RÉSULTAT  acteur  vérification  attendu → obtenu.  Code de sortie 1 si une ligne est KO.
Nettoyage : chaque rôle de test est retiré puis supprimé ; chaque dépense de test supprimée ; rien d'autre n'est écrit
(les écritures fournisseur d'un employé doivent être refusées ; si elles passaient, l'élément créé est supprimé en base).
"""
import json, os, subprocess, sys, time, urllib.error, urllib.request, uuid

BASE = os.environ.get("KEEVO_API", "http://localhost:4500/api/v1")
SCHEMA = "kv_6s0qob"
AKWA = "b8cea057-47b2-4fc0-845c-ba9c143c94d1"      # boutique de l'employée
OTHER = "1594ee8c-0959-435b-8fac-5bb2656c8e43"     # autre boutique
AWA_EMP = "854f9bdc-4e10-4762-a267-83b7f31de1cb"
AWA_USER = "ceb9423f-824c-456d-b8fd-bdf6a1060fa9"
ESTHER_EMP = "6f11fcea-1295-4e5d-ab55-d9ac792a2fd5"  # gérante (MANAGER) d'Akwa ; l'API V1 la montre « EMPLOYEE »
ESTHER_USER = "8968bd33-1412-4a54-a6b7-5ba30bc701d3"
ESTHER_PHONE = "+237690000707"
BRICE_EMP = "0ea506ef-899b-49c8-8710-d8ed59826f27"   # employé d'une autre boutique
TODAY = time.strftime("%Y-%m-%d")
MONTH0 = TODAY[:8] + "01"

results = []


def call(method, path, body=None, token=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method)
    if data is not None:
        req.add_header("Content-Type", "application/json")
    # Comme l'app : sans cet en-tête, le serveur traite l'appel comme venant de l'ancienne app (V1), qui ne
    # connaît ni gérant ni lecteur (session de la gérante refusée).
    req.add_header("X-App-Version", os.environ.get("KEEVO_APP_VERSION", "2.0.1"))
    if token:
        req.add_header("Authorization", "Bearer " + token)
    try:
        with urllib.request.urlopen(req) as r:
            raw = r.read().decode()
            return r.status, (json.loads(raw) if raw else None)
    except urllib.error.HTTPError as e:
        raw = e.read().decode()
        if e.code == 429:  # limite de 300 requêtes / minute du backend : on attend puis on rejoue
            time.sleep(int(((json.loads(raw).get("details") or {}).get("resetInSeconds") or 30)) + 1)
            return call(method, path, body, token)
        try:
            return e.code, json.loads(raw)
        except ValueError:
            return e.code, raw[:300]


def data(body):
    d = body.get("data", body) if isinstance(body, dict) else body
    if isinstance(d, dict):
        for key in ("content", "items", "data"):
            if isinstance(d.get(key), list):
                return d[key]
    return d


def login_owner():
    phone = os.environ.get("KEEVO_OWNER_PHONE", "+237690000001")
    code = os.environ["KEEVO_OWNER_OTP"]
    call("POST", "/auth/otp/request", {"identifier": phone, "channel": "SMS"})
    _, v = call("POST", "/auth/otp/verify", {"identifier": phone, "code": code})
    v = v.get("data") or v
    if "accessToken" in v:
        return v["accessToken"]
    ms = v.get("memberships") or v.get("tenants") or []
    tenant = [m for m in ms if m["tenantCode"].upper() == "KV-6S0QOB"][0]["tenantCode"]
    _, s = call("POST", "/auth/select-tenant", {"loginToken": v["loginToken"], "tenantCode": tenant})
    return (s.get("data") or s)["accessToken"]


def login_member(phone, password):
    st, v = call("POST", "/auth/login", {"phoneNumber": phone, "password": password})
    assert st == 200, (st, v)
    v = v.get("data") or v
    if "accessToken" in v:
        return v["accessToken"]
    tenant = (v.get("memberships") or [])[0]["tenantCode"]
    _, s = call("POST", "/auth/select-tenant", {"loginToken": v["loginToken"], "tenantCode": tenant})
    return (s.get("data") or s)["accessToken"]


def check(actor, label, ok, expected, got):
    results.append(ok)
    print(f"{'OK' if ok else 'KO':3} {actor:22} {label:58} attendu {expected} → {got}")


def expect_status(actor, label, st, allowed):
    check(actor, label, st in allowed, "/".join(map(str, allowed)), st)


def psql(sql):
    out = subprocess.run(["docker", "exec", "keevo_postgres", "psql", "-U", "keevo", "-d", "keevo_e2e", "-Atc", sql],
                         capture_output=True, text=True, check=True)
    return out.stdout.strip()


def token_subject(token):
    import base64
    part = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(part + "=" * (-len(part) % 4))).get("sub", "x")


def sync_push(token, op_type, payload):
    op = {"operationId": str(uuid.uuid4()), "operationType": op_type, "payload": payload,
          "clientTimestamp": time.strftime("%Y-%m-%dT%H:%M:%SZ", time.gmtime())}
    # Un appareil par compte : un identifiant déjà lié à un autre compte est refusé (DEVICE_ID_MISMATCH).
    device = f"p09-matrix-{token_subject(token)[:8]}-{op_type.lower()}"
    st, b = call("POST", "/sync/push", {"deviceId": device, "operations": [op]}, token)
    res = (data(b) or {}) if st == 200 else {}
    rows = res.get("results") if isinstance(res, dict) else None
    row = (rows or [{}])[0]
    return st, row.get("status"), row.get("reason") or row.get("rejectionReason") or row.get("message")


# ─── Sondes communes ────────────────────────────────────────────────────────────────────────────────────────────────

def probe_member(actor, tok, owner_tok, perms, self_user=AWA_USER, manager=False, colleague=ESTHER_EMP):
    """Vérifie chaque ressource selon les droits `perms` (ensemble de codes) d'un membre d'Akwa."""
    has = perms.__contains__
    # Dépenses
    st, b = call("GET", f"/expenses?from={MONTH0}&to={TODAY}", token=tok)
    expect_status(actor, "GET /expenses", st, [200] if has("EXPENSE_VIEW") else [403])
    if st == 200:
        stores = {e.get("storeId") for e in data(b) or []}
        check(actor, "  dépenses lues = Akwa seulement", stores <= {AKWA}, "{Akwa}", stores or "∅")
    st, b = call("GET", f"/expenses?storeId={OTHER}", token=tok)
    if st == 200:
        stores = {e.get("storeId") for e in data(b) or []}
        check(actor, "  ?storeId=autre boutique ignoré (Akwa seulement)", stores <= {AKWA}, "{Akwa}", stores or "∅")
    else:
        expect_status(actor, "GET /expenses?storeId=autre", st, [403])
    body = {"storeId": AKWA, "amount": 1, "category": "other", "label": "P09 matrice", "expenseDate": TODAY,
            "paymentMethod": "cash"}
    st, b = call("POST", "/expenses", body, tok)
    expect_status(actor, "POST /expenses (Akwa)", st, [200, 201] if has("EXPENSE_CREATE") else [403])
    if st in (200, 201):
        call("DELETE", f"/expenses/{data(b)['id']}", token=owner_tok)
    st, b = call("POST", "/expenses", dict(body, storeId=OTHER), tok)
    expect_status(actor, "POST /expenses (autre boutique)", st, [403])
    if st in (200, 201):
        call("DELETE", f"/expenses/{data(b)['id']}", token=owner_tok)
    st0, own = call("POST", "/expenses", body, owner_tok)
    if st0 in (200, 201):
        eid = data(own)["id"]
        st, _ = call("DELETE", f"/expenses/{eid}", token=tok)
        expect_status(actor, "DELETE /expenses/{id} (Akwa)", st, [200, 204] if has("EXPENSE_DELETE") else [403])
        call("DELETE", f"/expenses/{eid}", token=owner_tok)
    # Finance
    st, b = call("GET", f"/finance/summary?startDate={MONTH0}&endDate={TODAY}&storeId={OTHER}", token=tok)
    expect_status(actor, "GET /finance/summary", st, [200] if has("FINANCE_VIEW") else [403])
    if st == 200:
        by_store = (data(b) or {}).get("byStore")
        check(actor, "  finance sans détail par boutique", not by_store, "pas de byStore", by_store and len(by_store))
    # Ventes
    st, b = call("GET", f"/sales/history?storeId={AKWA}&from={MONTH0}&to={TODAY}&size=200", token=tok)
    expect_status(actor, "GET /sales/history (Akwa)", st, [200])
    if st == 200:
        sellers = {s.get("employeeId") for s in data(b) or []}
        if has("STORE_SALES_VIEW"):
            check(actor, "  ventes de toute la boutique", len(sellers) >= 1, "≥1 vendeur", len(sellers))
        else:
            check(actor, "  ses ventes seulement", sellers <= {self_user}, "les siennes", len(sellers))
    st, _ = call("GET", f"/sales/history?storeId={OTHER}&from={MONTH0}&to={TODAY}", token=tok)
    expect_status(actor, "GET /sales/history (autre boutique)", st, [403])
    # Annulation (synchro) : vente inexistante → refus de droit avant la recherche, sinon « introuvable »
    st, status, reason = sync_push(tok, "CANCEL_SALE", {"saleId": str(uuid.uuid4())})
    if has("SALE_CANCEL"):
        check(actor, "CANCEL_SALE (synchro)", reason != "FORBIDDEN", "pas FORBIDDEN", f"{status} {reason}")
    else:
        check(actor, "CANCEL_SALE (synchro)", reason == "FORBIDDEN", "REJECTED FORBIDDEN", f"{status} {reason}")
    # Équipe
    st, b = call("GET", "/employees?size=100", token=tok)
    expect_status(actor, "GET /employees", st, [200] if has("TEAM_MANAGE") else [403])
    if st == 200:
        stores = {e.get("storeId") for e in data(b) or []}
        check(actor, "  équipe = Akwa seulement", stores <= {AKWA}, "{Akwa}", stores)
    # Collègue d'Akwa : pour Awa c'est la gérante Esther (hors de l'équipe d'un délégué → 403 même avec TEAM_MANAGE) ;
    # pour la gérante c'est Awa, employée de sa boutique (200 avec TEAM_MANAGE).
    st, _ = call("GET", f"/employees/{colleague}/sessions", token=tok)
    expect_status(actor, "GET /employees/{collègue Akwa}/sessions", st,
                  [200] if has("TEAM_MANAGE") and colleague == AWA_EMP else [403])
    st, _ = call("GET", f"/employees/{BRICE_EMP}/sessions", token=tok)
    expect_status(actor, "GET /employees/{autre boutique}/sessions", st, [403, 404])
    st, _ = call("PATCH", f"/employees/{colleague}/role", {"role": "VIEWER" if colleague == AWA_EMP else "MANAGER"}, tok)
    expect_status(actor, "PATCH /employees/{id}/role (propriétaire seul)", st, [403])
    # Prix d'achat
    st, b = call("GET", f"/products?storeId={AKWA}&size=20", token=tok)
    rows = data(b) or []
    shown = any(p.get("buyPrice") not in (None, 0) for p in rows)
    check(actor, "prix d'achat dans /products", shown == has("PURCHASE_PRICE_VIEW"),
          "visible" if has("PURCHASE_PRICE_VIEW") else "masqué", "visible" if shown else "masqué")
    probe_common_denials(actor, tok, suppliers_writable=manager, self_user=self_user)


def probe_common_denials(actor, tok, suppliers_writable=False, self_user=AWA_USER):
    """Ce qui reste interdit à tout membre, quel que soit son rôle personnalisé."""
    # Fournisseurs : lecture permise, écriture refusée (REST et synchro)
    st, b = call("GET", "/suppliers", token=tok)
    expect_status(actor, "GET /suppliers (lecture inchangée)", st, [200])
    sup = (data(b) or [{}])[0] if st == 200 else {}
    if suppliers_writable:
        if sup.get("id"):
            st, _ = call("PATCH", f"/suppliers/{sup['id']}", {"name": sup["name"]}, tok)
            expect_status(actor, "PATCH /suppliers/{id} (même nom, permis)", st, [200])
            st, status, reason = sync_push(tok, "UPDATE_SUPPLIER", {"supplierId": sup["id"], "name": sup["name"]})
            check(actor, "UPDATE_SUPPLIER (synchro, permis)", status == "APPLIED", "APPLIED", f"{status} {reason}")
        sup = {}
    if not suppliers_writable:
        st, b = call("POST", "/suppliers", {"name": "P09 pirate", "phone": "+237690009999"}, tok)
        expect_status(actor, "POST /suppliers", st, [403])
        if st in (200, 201):
            psql(f"delete from {SCHEMA}.suppliers where id='{data(b)['id']}'")
    if sup.get("id"):
        st, _ = call("PATCH", f"/suppliers/{sup['id']}", {"name": sup["name"]}, tok)
        expect_status(actor, "PATCH /suppliers/{id}", st, [403])
        st, _ = call("DELETE", f"/suppliers/{sup['id']}", token=tok)
        expect_status(actor, "DELETE /suppliers/{id}", st, [403])
        if st in (200, 204):
            psql(f"update {SCHEMA}.suppliers set archived=false where id='{sup['id']}'")
        st, status, reason = sync_push(tok, "UPDATE_SUPPLIER", {"supplierId": sup["id"], "name": sup["name"]})
        check(actor, "UPDATE_SUPPLIER (synchro)", reason == "FORBIDDEN", "REJECTED FORBIDDEN", f"{status} {reason}")
        st, status, reason = sync_push(tok, "ARCHIVE_SUPPLIER", {"supplierId": sup["id"]})
        check(actor, "ARCHIVE_SUPPLIER (synchro)", reason == "FORBIDDEN", "REJECTED FORBIDDEN", f"{status} {reason}")
        if status == "APPLIED":
            psql(f"update {SCHEMA}.suppliers set archived=false where id='{sup['id']}'")
    if not suppliers_writable:
        sid = str(uuid.uuid4())
        st, status, reason = sync_push(tok, "CREATE_SUPPLIER", {"id": sid, "name": "P09 pirate", "phone": "+237690009998"})
        check(actor, "CREATE_SUPPLIER (synchro)", reason == "FORBIDDEN", "REJECTED FORBIDDEN", f"{status} {reason}")
        if status == "APPLIED":
            psql(f"delete from {SCHEMA}.suppliers where id='{sid}'")
    # Appareils
    st, b = call("GET", "/sync/devices", token=tok)
    users = {d.get("userId") for d in data(b) or []} if st == 200 else set()
    check(actor, "GET /sync/devices = ses appareils", st == 200 and users <= {self_user}, "les siens",
          "les siens" if users <= {self_user} else users)
    # Pages réservées au propriétaire
    for path in ("/roles", "/roles/permissions", "/audit?size=1", "/exports", "/stores",
                 f"/profitability/products?from={MONTH0}&to={TODAY}", "/mcp/tokens", "/sync/conflicts"):
        st, _ = call("GET", path, token=tok)
        expect_status(actor, f"GET {path.split('?')[0]}", st, [403, 404])


def probe_owner(tok):
    actor = "propriétaire"
    for path in (f"/expenses?from={MONTH0}&to={TODAY}", f"/finance/summary?startDate={MONTH0}&endDate={TODAY}",
                 "/employees?size=5", f"/sales/history?storeId={OTHER}&from={MONTH0}&to={TODAY}", "/suppliers",
                 "/roles", "/audit?size=1", "/exports", "/stores"):
        st, _ = call("GET", path, token=tok)
        expect_status(actor, f"GET {path.split('?')[0]}", st, [200])
    st, b = call("GET", "/suppliers", token=tok)
    sup = (data(b) or [{}])[0]
    if sup.get("id"):
        st, _ = call("PATCH", f"/suppliers/{sup['id']}", {"name": sup["name"]}, tok)
        expect_status(actor, "PATCH /suppliers/{id} (même nom)", st, [200])
        st, status, reason = sync_push(tok, "UPDATE_SUPPLIER", {"supplierId": sup["id"], "name": sup["name"]})
        check(actor, "UPDATE_SUPPLIER (synchro)", status == "APPLIED", "APPLIED", f"{status} {reason}")
    st, b = call("GET", "/sync/devices", token=tok)
    users = {d.get("userId") for d in data(b) or []}
    check(actor, "GET /sync/devices = toute l'entreprise", st == 200 and len(users) >= 1, "tous", len(users))


# ─── Rôles de test ──────────────────────────────────────────────────────────────────────────────────────────────────

def with_custom_role(owner_tok, name, perms, fn):
    st, b = call("POST", "/roles", {"name": name, "baseRole": "EMPLOYEE", "permissions": sorted(perms),
                                     "storeIds": [AKWA]}, owner_tok)
    assert st in (200, 201), (st, b)
    role_id = data(b)["id"]
    try:
        st, b = call("PUT", f"/employees/{AWA_EMP}/custom-role", {"roleId": role_id}, owner_tok)
        assert st in (200, 204), (st, b)
        fn()
    finally:
        call("PUT", f"/employees/{AWA_EMP}/custom-role", {"roleId": None}, owner_tok)
        call("DELETE", f"/roles/{role_id}", token=owner_tok)


EMPLOYEE_DEFAULTS = {"SALE_CREATE", "INVOICE_VIEW", "INVOICE_CREATE", "INVOICE_SEND"}
RIGHTS = ["EXPENSE_VIEW", "EXPENSE_CREATE", "EXPENSE_DELETE", "FINANCE_VIEW", "SALE_CANCEL", "STORE_SALES_VIEW",
          "TEAM_MANAGE", "PURCHASE_PRICE_VIEW"]


def main():
    only = sys.argv[sys.argv.index("--only") + 1] if "--only" in sys.argv else None
    owner = login_owner()
    emp = login_member(os.environ.get("KEEVO_EMP_PHONE", "+237690000050"), os.environ["KEEVO_EMP_PASSWORD"])
    team = data(call("GET", "/employees?size=200", token=owner)[1]) or []
    awa = next((e for e in team if e.get("id") == AWA_EMP), None)
    assert awa is not None, "Awa introuvable dans l'équipe"
    assert not awa.get("customRoleId"), "Awa porte déjà un rôle personnalisé"

    if only in (None, "plain"):
        print("\n== Employée simple (Awa, Akwa) ==")
        probe_member("employée", emp, owner, {"SALE_CREATE"})
    if only in (None, "rights"):
        for code in RIGHTS:
            print(f"\n== Rôle personnalisé Akwa : SALE_CREATE + {code} ==")
            perms = {"SALE_CREATE", code} | ({"EXPENSE_VIEW"} if code.startswith("EXPENSE_") else set())
            with_custom_role(owner, f"P09 test {code}", perms,
                             lambda p=perms: probe_member(f"rôle {'+'.join(sorted(p - {'SALE_CREATE'}))}"[:22],
                                                          emp, owner, p))
    if only in (None, "combined"):
        perms = {"SALE_CREATE", "EXPENSE_VIEW", "EXPENSE_CREATE", "FINANCE_VIEW", "SALE_CANCEL", "STORE_SALES_VIEW",
                 "TEAM_MANAGE", "PURCHASE_PRICE_VIEW"}
        print("\n== Rôle personnalisé Akwa combiné (scénario Redmi b) ==")
        with_custom_role(owner, "P09 test combiné", perms, lambda: probe_member("rôle combiné", emp, owner, perms))
    if only in (None, "owner"):
        print("\n== Propriétaire (non-régression) ==")
        probe_owner(owner)
    if "--manager" in sys.argv or only == "manager":
        print("\n== Gérante (Esther, Akwa) ==")
        role = psql("select m.role from public.user_tenant_memberships m join public.tenants t on t.id=m.tenant_id "
                    f"where t.schema_name='{SCHEMA}' and m.user_id='{ESTHER_USER}'")
        assert role == "MANAGER", f"Esther n'est pas gérante ({role})"
        saved_hash = psql(f"select password_hash from public.users where id='{ESTHER_USER}'")
        saved_flag = psql(f"select password_change_required from {SCHEMA}.employees where id='{ESTHER_EMP}'")
        try:
            pw = "P09-" + uuid.uuid4().hex[:10]
            st, b = call("POST", f"/employees/{ESTHER_EMP}/password", {"newPassword": pw}, owner)
            assert st in (200, 204), (st, b)
            psql(f"update {SCHEMA}.employees set password_change_required=false where id='{ESTHER_EMP}'")
            mgr = login_member(ESTHER_PHONE, pw)
            manager_defaults = {"SALE_CREATE", "SALE_CANCEL", "STORE_SALES_VIEW", "PURCHASE_PRICE_VIEW", "TEAM_MANAGE"}
            probe_member("gérante", mgr, owner, manager_defaults, self_user=ESTHER_USER, manager=True,
                         colleague=AWA_EMP)
        finally:
            psql(f"update public.users set password_hash='{saved_hash}' where id='{ESTHER_USER}'")
            psql(f"update {SCHEMA}.employees set password_change_required='{saved_flag}' where id='{ESTHER_EMP}'")

    # Dépenses de test : supprimées par l'API (archivées), puis effacées pour ne rien laisser.
    psql(f"delete from {SCHEMA}.expenses where label = 'P09 matrice'")
    ko = results.count(False)
    print(f"\n{len(results) - ko}/{len(results)} OK")
    sys.exit(1 if ko else 0)


if __name__ == "__main__":
    main()
