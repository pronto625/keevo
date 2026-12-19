-- ─────────────────────────────────────────────────────────────────────────────
-- Module whatsapp-cloud — V99 : lien entre une entreprise Keevo et Bref Inbox.
--
-- Bref Inbox devient le moteur WhatsApp de Bref Point (plan PLAN-integration-bref-inbox-dans-bref-point.md). Une
-- entreprise Keevo (tenant) = une « entreprise connectée » d'Inbox. Cette table garde les identifiants d'Inbox (UUID),
-- distincts de ceux de Meta que garde whatsapp_accounts. Elle ne modifie pas whatsapp_accounts : tant qu'une entreprise
-- n'a pas de ligne ici, elle reste sur Meta en direct.
--
-- whatsapp_inbox_links   une ligne par entreprise (tenant_id) ; status PENDING (session d'inscription créée),
--                        CONNECTED (numéro connecté), DISCONNECTED.
-- whatsapp_inbox_events  identifiants des événements d'Inbox déjà traités (livraison « au moins une fois »).
--
-- Données de plateforme, schéma public. Idempotent.
-- ─────────────────────────────────────────────────────────────────────────────
SET LOCAL lock_timeout = '10s';

CREATE TABLE IF NOT EXISTS public.whatsapp_inbox_links (
    tenant_id            UUID         PRIMARY KEY REFERENCES public.tenants (id) ON DELETE CASCADE,
    business_id          VARCHAR(64)  NOT NULL,
    session_id           VARCHAR(64),
    waba_connection_id   VARCHAR(64),
    inbox_phone_id       VARCHAR(64),
    meta_phone_number_id VARCHAR(64),
    display_phone_number VARCHAR(32),
    status               VARCHAR(16)  NOT NULL CONSTRAINT whatsapp_inbox_links_status_check
                                          CHECK (status IN ('PENDING', 'CONNECTED', 'DISCONNECTED')),
    connected_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- routage des webhooks d'Inbox : par numéro (UUID d'Inbox) ou par connexion
CREATE UNIQUE INDEX IF NOT EXISTS uq_whatsapp_inbox_links_business ON public.whatsapp_inbox_links (business_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_whatsapp_inbox_links_phone ON public.whatsapp_inbox_links (inbox_phone_id)
    WHERE inbox_phone_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_whatsapp_inbox_links_waba ON public.whatsapp_inbox_links (waba_connection_id)
    WHERE waba_connection_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS public.whatsapp_inbox_events (
    event_id    VARCHAR(64)  PRIMARY KEY,
    type        VARCHAR(64)  NOT NULL,
    received_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
-- purge des plus anciens
CREATE INDEX IF NOT EXISTS idx_whatsapp_inbox_events_received ON public.whatsapp_inbox_events (received_at);
