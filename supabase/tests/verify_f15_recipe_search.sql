-- Run with psql on an empty, disposable PostgreSQL database.
\set ON_ERROR_STOP on
BEGIN;

\ir 00_local_supabase_compat.sql
\ir ../migrations/20261118000001_init_extensions_and_schemas.sql
\ir ../migrations/20261118000002_core_tables_and_constraints.sql
\ir ../migrations/20261118000003_rls_and_storage_policies.sql
\ir ../migrations/20261118000004_atomic_rpcs.sql
\ir ../migrations/20261119000005_recipe_search_name_and_method.sql

INSERT INTO public.recipes (name, slug, category, method, updated_at)
VALUES ('Bánh ít trần', 'f15-stale', 'Bánh', 'Hấp/Tiềm', '2000-01-01T00:00:00Z'),
       ('Đậu đỏ', 'f15-valid', 'Đậu', 'Kho', '2000-01-01T00:00:00Z');
UPDATE public.recipes SET search_text = 'banh it tran' WHERE slug = 'f15-stale';

\ir ../migrations/20261129000001_repair_recipe_search_text.sql

DO $$
BEGIN
  ASSERT (SELECT search_text = 'banh it tran hap/tiem'
          FROM public.recipes WHERE slug = 'f15-stale'), 'Stale row was not repaired';
  ASSERT (SELECT search_text = 'dau do kho' AND updated_at = '2000-01-01T00:00:00Z'
          FROM public.recipes WHERE slug = 'f15-valid'), 'Valid row was rewritten';
END;
$$;

SET LOCAL ROLE service_role;
UPDATE public.recipes SET search_text = 'banh it tran' WHERE slug = 'f15-stale';
DO $$
BEGIN
  ASSERT (SELECT search_text = 'banh it tran hap/tiem'
          FROM public.recipes WHERE slug = 'f15-stale'), 'Direct import overwrote derived search text';
END;
$$;
UPDATE public.recipes SET method = 'Nướng' WHERE slug = 'f15-stale';
UPDATE public.recipes SET name = 'Bánh đậu' WHERE slug = 'f15-stale';
INSERT INTO public.recipes (name, slug, category, method, search_text)
VALUES ('Bánh mới', 'f15-new', 'Bánh', 'Hấp/Tiềm', 'banh moi');
RESET ROLE;

SET LOCAL ROLE authenticated;
DO $$
BEGIN
  ASSERT (SELECT search_text = 'banh dau nuong'
          FROM public.recipes WHERE slug = 'f15-stale'), 'Name or method changes were not reflected';
  ASSERT (SELECT count(*) = 1 FROM public.recipes WHERE search_text ILIKE '%hap/tiem%'),
    'Authenticated method search did not find the imported row';
  ASSERT (SELECT search_text = 'banh moi hap/tiem'
          FROM public.recipes WHERE slug = 'f15-new'), 'Import overwrote derived search text';
END;
$$;
RESET ROLE;

\echo [PASS] F15 backfill, unchanged rows, trigger updates, import, and authenticated method search
ROLLBACK;
