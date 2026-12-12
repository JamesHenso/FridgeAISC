-- Run with psql -X -v ON_ERROR_STOP=1 against a disposable, migrated local DB.
-- Fixture only. All data changes are rolled back. No credentials or invite output.
BEGIN;

INSERT INTO auth.users (id, email, raw_user_meta_data) VALUES
  ('f0900000-0000-4000-8000-000000000001', 'f09-a@example.invalid', '{"name":"F09 Owner A"}'),
  ('f0900000-0000-4000-8000-000000000002', 'f09-b@example.invalid', '{"name":"F09 Member B"}'),
  ('f0900000-0000-4000-8000-000000000003', 'f09-c@example.invalid', '{"name":"F09 Owner C"}'),
  ('f0900000-0000-4000-8000-000000000004', 'f09-d@example.invalid', '{"name":"F09 Outsider D"}');

DO $$
DECLARE
  a constant uuid := 'f0900000-0000-4000-8000-000000000001';
  b constant uuid := 'f0900000-0000-4000-8000-000000000002';
  c constant uuid := 'f0900000-0000-4000-8000-000000000003';
  d constant uuid := 'f0900000-0000-4000-8000-000000000004';
  fridge_a uuid;
  fridge_b uuid;
  food_b uuid;
  initial_code text;
  rotated_code text;
  expired_code text;
  missing_code constant text := '!!!!F09!';
  result jsonb;
BEGIN
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', a::text, true);
  result := public.create_fridge('F09 Fridge A', 'f09-fixture-create-a');
  fridge_a := (result->>'fridge_id')::uuid;
  IF (result->>'role') IS DISTINCT FROM 'OWNER'
     OR NOT EXISTS (SELECT 1 FROM public.fridge_members WHERE fridge_id = fridge_a AND user_id = a AND role = 'OWNER')
     OR (SELECT active_fridge_id FROM public.user_settings WHERE user_id = a) IS DISTINCT FROM fridge_a THEN
    RAISE EXCEPTION 'F09: create must attach owner and active fridge';
  END IF;
  IF public.create_fridge('F09 Fridge A', 'f09-fixture-create-a') IS DISTINCT FROM result THEN
    RAISE EXCEPTION 'F09: RPC create replay must return same result';
  END IF;
  initial_code := public.rotate_fridge_invite_code(fridge_a, 7)->>'invite_code';
  IF initial_code IS NULL OR initial_code !~ '^[A-HJ-NP-Z2-9]{8}$' THEN
    RAISE EXCEPTION 'F09: invite format';
  END IF;
  IF (public.get_fridge_invite_code(fridge_a)->>'invite_code') IS DISTINCT FROM initial_code THEN
    RAISE EXCEPTION 'F09: owner must read invite';
  END IF;

  PERFORM set_config('request.jwt.claim.sub', c::text, true);
  fridge_b := (public.create_fridge('F09 Fridge B', 'f09-fixture-create-c')->>'fridge_id')::uuid;
  expired_code := public.rotate_fridge_invite_code(fridge_b, 7)->>'invite_code';

  -- Privileged fixture setup only. Authorization assertions below run as authenticated.
  PERFORM set_config('role', 'none', true);
  IF EXISTS (SELECT 1 FROM public.fridges WHERE upper(btrim(invite_code)) = missing_code) THEN
    RAISE EXCEPTION 'F09: missing-code fixture collision';
  END IF;
  UPDATE public.fridges SET invite_code_expires_at = now() - interval '1 minute' WHERE id = fridge_b;
  INSERT INTO public.foods (fridge_id, name, initial_qty_display, qty_display, unit_display) VALUES
    (fridge_a, 'F09 Food Apple', 2, 2, 'pcs'),
    (fridge_b, 'F09 Food Broccoli', 3, 3, 'pcs');
  SELECT id INTO STRICT food_b FROM public.foods WHERE fridge_id = fridge_b;

  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', b::text, true);
  result := public.join_fridge_by_invite_code(' ' || lower(initial_code) || ' ');
  IF (result->>'status') IS DISTINCT FROM 'JOINED' OR (result->>'role') IS DISTINCT FROM 'EDITOR'
     OR (result->>'fridge_id')::uuid IS DISTINCT FROM fridge_a THEN
    RAISE EXCEPTION 'F09: valid invite must join as editor';
  END IF;
  IF (public.join_fridge_by_invite_code(initial_code)->>'status') IS DISTINCT FROM 'ALREADY_MEMBER'
     OR (SELECT count(*) FROM public.fridge_members WHERE fridge_id = fridge_a AND user_id = b) <> 1 THEN
    RAISE EXCEPTION 'F09: duplicate join must preserve one membership';
  END IF;
  IF (SELECT count(*) FROM public.get_fridge_members(fridge_a)) <> 2
     OR EXISTS (SELECT 1 FROM public.profiles WHERE id = a) THEN
    RAISE EXCEPTION 'F09: roster and profile scopes';
  END IF;
  IF EXISTS (SELECT 1 FROM public.fridges WHERE id = fridge_b)
     OR EXISTS (SELECT 1 FROM public.foods WHERE fridge_id = fridge_b)
     OR NOT EXISTS (SELECT 1 FROM public.foods WHERE fridge_id = fridge_a AND name = 'F09 Food Apple') THEN
    RAISE EXCEPTION 'F09: cross-fridge reads must be isolated';
  END IF;
  UPDATE public.fridge_members SET role = 'OWNER' WHERE fridge_id = fridge_a AND user_id = b;
  IF FOUND THEN RAISE EXCEPTION 'F09: editor elevated own role'; END IF;
  BEGIN
    PERFORM public.rotate_fridge_invite_code(fridge_a, 7);
    RAISE EXCEPTION 'F09: editor rotated invite';
  EXCEPTION WHEN raise_exception THEN
    IF SQLERRM <> 'FORBIDDEN' THEN RAISE; END IF;
  END;
  BEGIN
    PERFORM invite_code FROM public.fridges WHERE id = fridge_a;
    RAISE EXCEPTION 'F09: invite exposed through base table';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    UPDATE public.user_settings SET active_fridge_id = fridge_b WHERE user_id = b;
    RAISE EXCEPTION 'F09: editor set foreign active fridge';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    UPDATE public.foods SET fridge_id = fridge_b WHERE fridge_id = fridge_a;
    RAISE EXCEPTION 'F09: editor moved food outside fridge';
  EXCEPTION WHEN insufficient_privilege THEN NULL;
  END;
  BEGIN
    PERFORM public.update_food_details(food_b, p_name => 'Denied');
    RAISE EXCEPTION 'F09: editor updated foreign food';
  EXCEPTION WHEN raise_exception THEN
    IF SQLERRM <> 'FORBIDDEN' THEN RAISE; END IF;
  END;

  PERFORM set_config('request.jwt.claim.sub', a::text, true);
  rotated_code := public.rotate_fridge_invite_code(fridge_a, 7)->>'invite_code';
  IF rotated_code IS NULL THEN RAISE EXCEPTION 'F09: no replacement invite'; END IF;
  -- The existing unique index compares against other fridge rows, not the row's old code.
  -- Avoid turning a rare same-code rotation into a flaky test of the denial path.
  WHILE rotated_code = initial_code LOOP
    rotated_code := public.rotate_fridge_invite_code(fridge_a, 7)->>'invite_code';
  END LOOP;

  PERFORM set_config('request.jwt.claim.sub', d::text, true);
  IF (public.join_fridge_by_invite_code(missing_code)->>'status') IS DISTINCT FROM 'INVALID_OR_EXPIRED'
     OR (public.join_fridge_by_invite_code(expired_code)->>'status') IS DISTINCT FROM 'INVALID_OR_EXPIRED'
     OR (public.join_fridge_by_invite_code(initial_code)->>'status') IS DISTINCT FROM 'INVALID_OR_EXPIRED'
     OR EXISTS (SELECT 1 FROM public.fridges)
     OR EXISTS (SELECT 1 FROM public.fridge_members WHERE user_id = d) THEN
    RAISE EXCEPTION 'F09: invalid, expired or rotated invite must grant no access';
  END IF;
  PERFORM public.join_fridge_by_invite_code(missing_code);
  PERFORM public.join_fridge_by_invite_code(missing_code);
  IF (public.join_fridge_by_invite_code(rotated_code)->>'status') IS DISTINCT FROM 'RATE_LIMITED' THEN
    RAISE EXCEPTION 'F09: five failed attempts must trigger rate limit';
  END IF;
  PERFORM set_config('role', 'none', true);
  RAISE NOTICE 'F09 baseline fixture assertions passed';
END;
$$;

ROLLBACK;
