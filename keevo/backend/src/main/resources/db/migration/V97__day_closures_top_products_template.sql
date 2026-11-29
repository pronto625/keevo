-- P07 (C-10) — mirror of the tenant column day_closures.top_products (module pos V8) on the public template table,
-- for boot validation only (ddl-auto: validate checks the JPA mapping against public; db/modules/README.md).
ALTER TABLE public.day_closures ADD COLUMN IF NOT EXISTS top_products TEXT;
