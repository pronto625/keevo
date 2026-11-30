-- P10 — the company logo printed as a pale watermark behind the A4 documents (invoices, quotes, credit notes).
-- Additive only: one boolean on the tenant's document defaults (table created by V15), false by default = PDFs
-- unchanged. Idempotent (module script, README rules).
SET LOCAL lock_timeout = '10s';

ALTER TABLE invoicing_document_preferences ADD COLUMN IF NOT EXISTS logo_watermark BOOLEAN NOT NULL DEFAULT false;
