-- f18_favorites.sql
-- FW-F18-A: fixtures + assertions for favorites constraints, idempotency and RLS.
-- Run on LOCAL PostgreSQL after 00_local_supabase_compat.sql and all migrations.
-- Never run on production. Every fixture row is rolled back.

\set ON_ERROR_STOP on

BEGIN;

INSERT INTO auth.users (id, email, raw_user_meta_data) VALUES
  ('f1800000-0000-4000-8000-0000000000aa', 'f18-user-a@example.invalid', '{"name":"F18 User A"}'::jsonb),
  ('f1800000-0000-4000-8000-0000000000bb', 'f18-user-b@example.invalid', '{"name":"F18 User B"}'::jsonb);

INSERT INTO public.recipes (id, name, slug, search_text, category, method) VALUES
  ('f1800000-0000-4000-8000-000000000101', 'F18 Recipe One', 'f18-test-recipe-one', 'f18 recipe one', 'F18 Test', 'Test'),
  ('f1800000-0000-4000-8000-000000000102', 'F18 Recipe Two', 'f18-test-recipe-two', 'f18 recipe two', 'F18 Test', 'Test');

DO $$
DECLARE
  v_user_a constant uuid := 'f1800000-0000-4000-8000-0000000000aa';
  v_user_b constant uuid := 'f1800000-0000-4000-8000-0000000000bb';
  v_recipe_1 constant uuid := 'f1800000-0000-4000-8000-000000000101';
  v_recipe_2 constant uuid := 'f1800000-0000-4000-8000-000000000102';
  v_missing_recipe constant uuid := 'f1800000-0000-4000-8000-000000000404';
  v_count integer;
  v_affected integer;
  v_denied boolean;
BEGIN
  ASSERT EXISTS (
    SELECT 1 FROM pg_constraint
    WHERE conrelid = 'public.favorites'::regclass AND contype = 'p'
  ), 'F18-DB1: favorites must have a primary key';

  ASSERT EXISTS (
    SELECT 1 FROM pg_indexes
    WHERE schemaname = 'public' AND tablename = 'favorites' AND indexname = 'idx_favorites_recipe'
  ), 'F18-DB1: missing idx_favorites_recipe';

  ASSERT (
    SELECT relrowsecurity FROM pg_class WHERE oid = 'public.favorites'::regclass
  ), 'F18-DB1: RLS must be enabled on favorites';

  -- User A creates the initial fixture favorite.
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);

  INSERT INTO public.favorites (user_id, recipe_id) VALUES (v_user_a, v_recipe_1);

  -- TC-F18-03: repeated desired=true is idempotent.
  INSERT INTO public.favorites (user_id, recipe_id)
  VALUES (v_user_a, v_recipe_1)
  ON CONFLICT (user_id, recipe_id) DO NOTHING;

  SELECT count(*) INTO v_count
  FROM public.favorites
  WHERE user_id = v_user_a AND recipe_id = v_recipe_1;
  ASSERT v_count = 1, 'TC-F18-03: duplicate add must keep exactly one row';

  INSERT INTO public.favorites (user_id, recipe_id) VALUES (v_user_a, v_recipe_2);

  SELECT count(*) INTO v_count
  FROM public.favorites f
  JOIN public.recipes r ON r.id = f.recipe_id
  WHERE f.user_id = v_user_a;
  ASSERT v_count = 2, 'TC-F18-01: User A must list both own favorites with recipes';

  -- TC-F18-06: User B cannot read/delete/insert as User A.
  PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);

  SELECT count(*) INTO v_count FROM public.favorites WHERE user_id = v_user_a;
  ASSERT v_count = 0, 'TC-F18-06: User B must not read User A favorites';

  DELETE FROM public.favorites WHERE user_id = v_user_a AND recipe_id = v_recipe_1;
  GET DIAGNOSTICS v_affected = ROW_COUNT;
  ASSERT v_affected = 0, 'TC-F18-06: User B must not delete User A favorite';

  v_denied := false;
  BEGIN
    INSERT INTO public.favorites (user_id, recipe_id) VALUES (v_user_a, v_recipe_2)
    ON CONFLICT (user_id, recipe_id) DO NOTHING;
  EXCEPTION WHEN insufficient_privilege THEN
    v_denied := true;
  END;
  ASSERT v_denied, 'TC-F18-06: RLS must reject User B writing as User A';

  -- User B can independently favorite the same recipe.
  INSERT INTO public.favorites (user_id, recipe_id) VALUES (v_user_b, v_recipe_1);
  SELECT count(*) INTO v_count FROM public.favorites WHERE user_id = v_user_b;
  ASSERT v_count = 1, 'F18-DB2: User B must see exactly one own favorite';

  SELECT count(*) INTO v_count FROM public.favorites;
  ASSERT v_count = 1, 'F18-B: an unfiltered list must still expose only own rows';

  DELETE FROM public.favorites WHERE user_id = v_user_b AND recipe_id = v_recipe_1;
  GET DIAGNOSTICS v_affected = ROW_COUNT;
  ASSERT v_affected = 1, 'F18-B: User B can remove their own favorite';

  DELETE FROM public.favorites WHERE user_id = v_user_b AND recipe_id = v_recipe_1;
  GET DIAGNOSTICS v_affected = ROW_COUNT;
  ASSERT v_affected = 0, 'F18-B: repeating a removal is a no-op';

  INSERT INTO public.favorites (user_id, recipe_id) VALUES (v_user_b, v_recipe_1);

  -- TC-F18-07: valid UUID but missing recipe is rejected by the FK.
  v_denied := false;
  BEGIN
    INSERT INTO public.favorites (user_id, recipe_id) VALUES (v_user_b, v_missing_recipe);
  EXCEPTION WHEN foreign_key_violation THEN
    v_denied := true;
  END;
  ASSERT v_denied, 'TC-F18-07: missing recipe must fail with foreign_key_violation';

  -- TC-F18-19: authenticated has no UPDATE grant/policy.
  v_denied := false;
  BEGIN
    UPDATE public.favorites SET created_at = now() WHERE user_id = v_user_b;
  EXCEPTION WHEN insufficient_privilege THEN
    v_denied := true;
  END;
  ASSERT v_denied, 'TC-F18-19: authenticated must not update favorites';

  -- Anonymous users cannot read favorites.
  PERFORM set_config('role', 'anon', true);
  v_denied := false;
  BEGIN
    PERFORM 1 FROM public.favorites LIMIT 1;
  EXCEPTION WHEN insufficient_privilege THEN
    v_denied := true;
  END;
  ASSERT v_denied, 'F18-DB3: anon must not read favorites';

  -- Recipe deletion cascades favorites for all users.
  PERFORM set_config('role', 'none', true);
  DELETE FROM public.recipes WHERE id = v_recipe_1;
  SELECT count(*) INTO v_count FROM public.favorites WHERE recipe_id = v_recipe_1;
  ASSERT v_count = 0, 'TC-F18-15: recipe deletion must cascade favorites';

  RAISE NOTICE 'FW-F18-A favorites: constraints, idempotency, FK, cascade and RLS assertions PASS';
END;
$$;

ROLLBACK;
