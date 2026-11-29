-- P07 — two additive, nullable columns (no data touched):
--
--   * public.stock_movements.counterpart_store_id — mirror of the tenant column added by the inventory module V5 (other
--     store of a transfer), on the public template table for boot validation only (ddl-auto: validate checks the JPA
--     mapping against public; db/modules/README.md). Tenant schemas get it from the module script only.
--
--   * public.feedback.screenshot / screenshot_media_type — the optional screenshot of a feedback (V1 sent
--     screenshotBase64, ≤ 500 KB, ignored by the V1 server): the decoded image (≤ 700 KB, checked by the API) and its
--     media type (image/jpeg, image/png or image/webp). Read by the admin only.
ALTER TABLE public.stock_movements ADD COLUMN IF NOT EXISTS counterpart_store_id UUID;

ALTER TABLE public.feedback ADD COLUMN IF NOT EXISTS screenshot BYTEA;
ALTER TABLE public.feedback ADD COLUMN IF NOT EXISTS screenshot_media_type VARCHAR(30);
