-- verify_schema_and_rpcs.sql
-- Comprehensive verification assertions on PostgreSQL 17 local temporary database.
-- Exercises catalog integrity, triggers, RLS, column-level security, rate limiting,
-- idempotency, FEFO cooking deduction, partial VND accounting, analytics, and storage policies.

\set ON_ERROR_STOP on

-- ============================================================================
-- 1. Catalog Seed Counts, FK Integrity, Case-Sensitive Units & Search Text
-- ============================================================================
DO $$
DECLARE
  v_cnt integer;
  v_m_big numeric;
  v_m_small numeric;
BEGIN
  SELECT COUNT(*) INTO v_cnt FROM public.ingredients;
  ASSERT v_cnt = 1385, format('Expected 1385 ingredients, got %s', v_cnt);

  SELECT COUNT(*) INTO v_cnt FROM public.ingredient_aliases;
  ASSERT v_cnt = 397, format('Expected 397 ingredient_aliases, got %s', v_cnt);

  SELECT COUNT(*) INTO v_cnt FROM public.unit_conversions;
  ASSERT v_cnt = 16, format('Expected 16 unit_conversions, got %s', v_cnt);

  SELECT COUNT(*) INTO v_cnt FROM public.recipes;
  ASSERT v_cnt = 218, format('Expected 218 recipes, got %s', v_cnt);

  SELECT COUNT(*) INTO v_cnt FROM public.recipe_details;
  ASSERT v_cnt = 218, format('Expected 218 recipe_details, got %s', v_cnt);

  SELECT COUNT(*) INTO v_cnt FROM public.recipe_ingredients;
  ASSERT v_cnt = 3059, format('Expected 3059 recipe_ingredients, got %s', v_cnt);

  -- Verify M (15 ml) and m (5 ml) coexist cleanly
  SELECT factor INTO v_m_big FROM public.unit_conversions WHERE from_unit = 'M' AND to_base_unit = 'ml';
  SELECT factor INTO v_m_small FROM public.unit_conversions WHERE from_unit = 'm' AND to_base_unit = 'ml';
  ASSERT v_m_big = 15, format('Expected M=15, got %s', v_m_big);
  ASSERT v_m_small = 5, format('Expected m=5, got %s', v_m_small);

  -- Verify trigram unaccent search works (e.g., "dau xanh" finds "Đậu xanh")
  SELECT COUNT(*) INTO v_cnt FROM public.ingredients WHERE search_text LIKE '%dau xanh%';
  ASSERT v_cnt >= 1, 'Vietnamese unaccent search_text check failed for Đậu xanh';

  SELECT COUNT(*) INTO v_cnt FROM public.recipes
  WHERE method = 'Nướng' AND search_text LIKE '%nuong%';
  ASSERT v_cnt >= 1, 'Recipe search_text must include normalized cooking method';

  -- The recipe name does not contain the method, so a name-only backfill cannot pass this check.
  SELECT COUNT(*) INTO v_cnt FROM public.recipes
  WHERE name = 'Bánh ít trần' AND method = 'Hấp/Tiềm'
    AND search_text LIKE '%hap/tiem%';
  ASSERT v_cnt >= 1, 'Recipe search_text must match a method absent from the recipe name';

  -- Verify 0 orphan FK rows
  SELECT COUNT(*) INTO v_cnt
  FROM public.recipe_ingredients ri
  LEFT JOIN public.recipes r ON r.id = ri.recipe_id
  LEFT JOIN public.ingredients i ON i.id = ri.ingredient_id
  WHERE r.id IS NULL OR i.id IS NULL;
  ASSERT v_cnt = 0, format('Orphan rows in recipe_ingredients: %s', v_cnt);

  RAISE NOTICE '[PASS] Test 1: Catalog counts, M/m coexistence, search_text, and 0 orphan FKs';
END;
$$;

-- ============================================================================
-- 2. Auth User Triggers, Default Fridge, Invite Security, Rate Limit & Roles
-- ============================================================================
DO $$
DECLARE
  v_user_a uuid := '11111111-1111-4111-8111-111111111111';
  v_user_b uuid := '22222222-2222-4222-8222-222222222222';
  v_user_c uuid := '33333333-3333-4333-8333-333333333333';
  v_fridge_a uuid;
  v_fridge_b uuid;
  v_fridge_extra uuid;
  v_res jsonb;
  v_res2 jsonb;
  v_code text;
  v_cnt integer;
  v_failed boolean;
  v_ing_beef uuid;
  v_ing_sauce uuid;
  v_lot1 uuid;
  v_lot2 uuid;
  v_lot_unknown uuid;
  v_lot_expired uuid;
  v_scan_id uuid;
  v_item_pending uuid;
  v_item_skipped uuid;
  v_analytics jsonb;
  v_food_row record;
  v_today date := (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date;
BEGIN
  -- Insert 3 auth users (A has fridge_name in signup metadata; B & C are OAuth-style without fridge_name)
  INSERT INTO auth.users (id, email, raw_user_meta_data) VALUES
    (v_user_a, 'usera@example.com', '{"name":"Nguyễn Văn A","fridge_name":"Tủ nhà A"}'::jsonb),
    (v_user_b, 'userb@example.com', '{"full_name":"Trần Thị B"}'::jsonb),
    (v_user_c, 'userc@example.com', '{"name":"Lê Văn C"}'::jsonb);

  -- Verify trigger populated profiles, user_settings, and User A's signup fridge
  SELECT COUNT(*) INTO v_cnt FROM public.profiles WHERE id IN (v_user_a, v_user_b, v_user_c);
  ASSERT v_cnt = 3, 'Expected 3 profiles created by trigger';

  SELECT active_fridge_id INTO v_fridge_a FROM public.user_settings WHERE user_id = v_user_a;
  ASSERT v_fridge_a IS NOT NULL, 'Expected User A active_fridge_id from signup metadata';

  -- Switch to authenticated role as User B (OAuth first boot -> ensure_default_fridge)
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);

  v_res := public.ensure_default_fridge();
  ASSERT (v_res->>'created')::boolean = true, 'Expected ensure_default_fridge to create fridge for User B';
  v_fridge_b := (v_res->>'fridge_id')::uuid;
  v_res2 := public.ensure_default_fridge();
  ASSERT (v_res2->>'created')::boolean = false AND (v_res2->>'fridge_id')::uuid = v_fridge_b,
    'Second ensure_default_fridge call must be idempotent';

  -- Test create_fridge idempotency & conflict detection
  v_res := public.create_fridge('Tủ phụ B', 'create-fridge-b-1');
  v_fridge_extra := (v_res->>'fridge_id')::uuid;
  v_res2 := public.create_fridge('Tủ phụ B', 'create-fridge-b-1');
  ASSERT (v_res2->>'fridge_id')::uuid = v_fridge_extra, 'create_fridge retry must return same fridge_id';

  v_failed := false;
  BEGIN
    PERFORM public.create_fridge('Tủ tên khác', 'create-fridge-b-1');
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%IDEMPOTENCY_KEY_CONFLICT%' THEN
      v_failed := true;
    END IF;
  END;
  ASSERT v_failed, 'create_fridge must raise IDEMPOTENCY_KEY_CONFLICT on mismatched payload';

  -- Test cascade deletion on extra fridge works even with guard_last_owner trigger
  DELETE FROM public.fridges WHERE id = v_fridge_extra;

  -- Test column-level protection on public.fridges (SELECT * and invite_code must be denied)
  PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);
  v_failed := false;
  BEGIN
    EXECUTE 'SELECT invite_code FROM public.fridges LIMIT 1';
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Direct SELECT invite_code on public.fridges must be denied';

  -- Regular non-sensitive columns work for member
  SELECT COUNT(*) INTO v_cnt FROM (
    SELECT id, owner_id, name, created_at, updated_at FROM public.fridges WHERE id = v_fridge_a
  ) q;
  ASSERT v_cnt = 1, 'Member must be able to read safe columns of own fridge';

  -- Non-member (User B) cannot read User A's fridge or call get_fridge_invite_code
  PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
  SELECT COUNT(*) INTO v_cnt FROM (SELECT id FROM public.fridges WHERE id = v_fridge_a) q;
  ASSERT v_cnt = 0, 'Non-member must not see User A fridge';

  v_failed := false;
  BEGIN
    PERFORM public.get_fridge_invite_code(v_fridge_a);
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%FORBIDDEN%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'Non-member must get FORBIDDEN on get_fridge_invite_code';

  -- User A rotates & reads invite code
  PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);
  v_res := public.rotate_fridge_invite_code(v_fridge_a, 7);
  v_code := v_res->>'invite_code';
  ASSERT length(v_code) = 8, 'Generated invite_code should be 8 chars';
  v_res2 := public.get_fridge_invite_code(v_fridge_a);
  ASSERT v_res2->>'invite_code' = v_code AND (v_res2->>'is_expired')::boolean = false,
    'get_fridge_invite_code must return current active code for OWNER';

  -- Test User C brute-force rate limit: 5 wrong attempts persisted, 6th blocked even with real code
  PERFORM set_config('request.jwt.claim.sub', v_user_c::text, true);
  FOR i IN 1..5 LOOP
    v_res := public.join_fridge_by_invite_code('BADCODE' || i::text);
    ASSERT v_res->>'status' = 'INVALID_OR_EXPIRED', 'Expected INVALID_OR_EXPIRED for wrong code';
  END LOOP;
  v_res := public.join_fridge_by_invite_code(v_code);
  ASSERT v_res->>'status' = 'RATE_LIMITED', format('Expected RATE_LIMITED on 6th attempt, got %s', v_res);

  -- Verify User C's 5 failed attempts were NOT rolled back (check under reset role briefly)
  PERFORM set_config('role', 'none', true);
  SELECT COUNT(*) INTO v_cnt FROM private.invite_join_attempts WHERE user_id = v_user_c AND success = false;
  ASSERT v_cnt = 5, format('Expected 5 persisted failed attempts, got %s', v_cnt);

  -- User B joins User A's fridge cleanly, second join is idempotent ALREADY_MEMBER
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
  v_res := public.join_fridge_by_invite_code(lower(v_code));
  ASSERT v_res->>'status' = 'JOINED' AND v_res->>'role' = 'EDITOR', 'User B should join as EDITOR';
  v_res2 := public.join_fridge_by_invite_code(v_code);
  ASSERT v_res2->>'status' = 'ALREADY_MEMBER', 'Repeat join must return ALREADY_MEMBER';

  -- EDITOR (User B) cannot read invite_code
  v_failed := false;
  BEGIN
    PERFORM public.get_fridge_invite_code(v_fridge_a);
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%FORBIDDEN%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'EDITOR must get FORBIDDEN on get_fridge_invite_code';

  -- Verify profiles email isolation & get_fridge_members returns co-members without email
  SELECT COUNT(*) INTO v_cnt FROM public.profiles WHERE id = v_user_a;
  ASSERT v_cnt = 0, 'User B must not be able to SELECT User A profile directly';
  SELECT COUNT(*) INTO v_cnt FROM public.get_fridge_members(v_fridge_a);
  ASSERT v_cnt = 2, 'get_fridge_members must return 2 members';

  -- Verify guard_last_owner blocks removing/demoting User A (OWNER)
  PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);
  v_failed := false;
  BEGIN
    PERFORM public.update_fridge_member_role(v_fridge_a, v_user_a, 'EDITOR');
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%CANNOT_REMOVE_LAST_OWNER%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'Last OWNER cannot be demoted';

  -- User A demotes User B to VIEWER and verifies VIEWER cannot add_manual_food
  PERFORM public.update_fridge_member_role(v_fridge_a, v_user_b, 'VIEWER');
  PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
  v_failed := false;
  BEGIN
    PERFORM public.add_manual_food(
      v_fridge_a,
      '{"name":"Thịt test","qty_display":100,"unit_display":"g"}'::jsonb,
      'viewer-blocked-1'
    );
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%FORBIDDEN%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'VIEWER must be blocked from add_manual_food';

  -- Promote User B back to EDITOR
  PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);
  PERFORM public.update_fridge_member_role(v_fridge_a, v_user_b, 'EDITOR');

  -- Test fridges.owner_id sync when owner is demoted or leaves via remove_or_leave_fridge
  DECLARE
    v_user_d uuid := '44444444-4444-4444-8444-444444444444';
    v_fridge_d uuid;
    v_code_d text;
    v_owner_id uuid;
  BEGIN
    PERFORM set_config('role', 'none', true);
    INSERT INTO auth.users (id, email, raw_user_meta_data)
    VALUES (v_user_d, 'userd@example.com', '{"name":"Phạm Văn D","fridge_name":"Tủ nhà D"}'::jsonb);

    SELECT active_fridge_id INTO v_fridge_d FROM public.user_settings WHERE user_id = v_user_d;
    ASSERT v_fridge_d IS NOT NULL, 'Expected User D fridge from signup metadata';

    PERFORM set_config('role', 'authenticated', true);
    PERFORM set_config('request.jwt.claim.sub', v_user_d::text, true);
    v_res := public.rotate_fridge_invite_code(v_fridge_d, 7);
    v_code_d := v_res->>'invite_code';

    -- User B joins Fridge D, gets promoted to OWNER, then demotes User D -> owner_id must sync to B
    PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
    PERFORM public.join_fridge_by_invite_code(v_code_d);

    PERFORM set_config('request.jwt.claim.sub', v_user_d::text, true);
    PERFORM public.update_fridge_member_role(v_fridge_d, v_user_b, 'OWNER');

    PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
    PERFORM public.update_fridge_member_role(v_fridge_d, v_user_d, 'EDITOR');

    SELECT owner_id INTO v_owner_id FROM public.fridges WHERE id = v_fridge_d;
    ASSERT v_owner_id = v_user_b,
      format('Expected fridges.owner_id to sync to User B after demoting User D, got %s', v_owner_id);

    -- Re-promote User D to OWNER and transfer owner_id back via B leaving
    PERFORM public.update_fridge_member_role(v_fridge_d, v_user_d, 'OWNER');
    PERFORM public.remove_or_leave_fridge(v_fridge_d, v_user_b);
    PERFORM set_config('request.jwt.claim.sub', v_user_d::text, true);
    SELECT owner_id INTO v_owner_id FROM public.fridges WHERE id = v_fridge_d;
    ASSERT v_owner_id = v_user_d,
      format('Expected fridges.owner_id to sync to User D after User B left, got %s', v_owner_id);

    -- Re-join User B, promote to OWNER, verify multi-row guard & secondary owner leaving
    PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
    v_res := public.join_fridge_by_invite_code(v_code_d);
    ASSERT v_res->>'status' = 'JOINED', 'Expected User B to rejoin Fridge D';

    PERFORM set_config('request.jwt.claim.sub', v_user_d::text, true);
    PERFORM public.update_fridge_member_role(v_fridge_d, v_user_b, 'OWNER');

    -- Multi-row DELETE/UPDATE attempting to wipe all OWNERs must raise CANNOT_REMOVE_LAST_OWNER
    v_failed := false;
    BEGIN
      DELETE FROM public.fridge_members WHERE fridge_id = v_fridge_d;
    EXCEPTION WHEN OTHERS THEN
      IF SQLERRM LIKE '%CANNOT_REMOVE_LAST_OWNER%' THEN v_failed := true; END IF;
    END;
    ASSERT v_failed, 'Multi-row DELETE removing all OWNERs must raise CANNOT_REMOVE_LAST_OWNER';

    v_failed := false;
    BEGIN
      UPDATE public.fridge_members SET role = 'EDITOR' WHERE fridge_id = v_fridge_d;
    EXCEPTION WHEN OTHERS THEN
      IF SQLERRM LIKE '%CANNOT_REMOVE_LAST_OWNER%' THEN v_failed := true; END IF;
    END;
    ASSERT v_failed, 'Multi-row UPDATE demoting all OWNERs must raise CANNOT_REMOVE_LAST_OWNER';

    -- Removing non-owner_id OWNER (User B) leaves fridges.owner_id unchanged (User D)
    PERFORM public.remove_or_leave_fridge(v_fridge_d, v_user_b);
    SELECT owner_id INTO v_owner_id FROM public.fridges WHERE id = v_fridge_d;
    ASSERT v_owner_id = v_user_d,
      format('Expected fridges.owner_id to stay User D when secondary OWNER leaves, got %s', v_owner_id);

    -- Sole remaining OWNER (User D) cannot leave via remove_or_leave_fridge
    v_failed := false;
    BEGIN
      PERFORM public.remove_or_leave_fridge(v_fridge_d, v_user_d);
    EXCEPTION WHEN OTHERS THEN
      IF SQLERRM LIKE '%CANNOT_REMOVE_LAST_OWNER%' THEN v_failed := true; END IF;
    END;
    ASSERT v_failed, 'remove_or_leave_fridge must block removing the sole remaining OWNER';

    -- Re-join User B, promote to OWNER, then User D leaves via remove_or_leave_fridge -> owner_id syncs to B
    PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
    v_res := public.join_fridge_by_invite_code(v_code_d);
    ASSERT v_res->>'status' = 'JOINED', 'Expected User B to rejoin Fridge D (2nd time)';

    PERFORM set_config('request.jwt.claim.sub', v_user_d::text, true);
    PERFORM public.update_fridge_member_role(v_fridge_d, v_user_b, 'OWNER');
    PERFORM public.remove_or_leave_fridge(v_fridge_d, v_user_d);

    PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
    SELECT owner_id INTO v_owner_id FROM public.fridges WHERE id = v_fridge_d;
    ASSERT v_owner_id = v_user_b,
      format('Expected fridges.owner_id to sync to User B after User D left, got %s', v_owner_id);

    -- Former owner User D can now delete account cleanly without ON DELETE RESTRICT error on fridges.owner_id
    PERFORM set_config('role', 'none', true);
    DELETE FROM auth.users WHERE id = v_user_d;

    -- Clean up temporary Fridge D as User B
    PERFORM set_config('role', 'authenticated', true);
    PERFORM set_config('request.jwt.claim.sub', v_user_b::text, true);
    DELETE FROM public.fridges WHERE id = v_fridge_d;

    -- Restore session back to User A for remaining tests
    PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);
  END;

  RAISE NOTICE '[PASS] Test 2: Auth trigger, invite security, rate-limit persistence, profile isolation, and roles';

  -- ============================================================================
  -- 3. RLS & Private Schema Write/Read Blocks
  -- ============================================================================
  v_failed := false;
  BEGIN
    EXECUTE 'SELECT count(*) FROM private.idempotency_records';
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'authenticated must not read private.idempotency_records';

  v_failed := false;
  BEGIN
    EXECUTE 'SELECT count(*) FROM private.invite_join_attempts';
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'authenticated must not read private.invite_join_attempts';

  v_failed := false;
  BEGIN
    PERFORM private.save_idempotency(v_fridge_a, 'hack', 'k1', 'h1', '{}'::jsonb);
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'authenticated must not execute private.save_idempotency';

  v_failed := false;
  BEGIN
    INSERT INTO public.foods (fridge_id, name, initial_qty_display, qty_display, unit_display)
    VALUES (v_fridge_a, 'Bypass', 1, 1, 'g');
  EXCEPTION WHEN insufficient_privilege OR check_violation THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Direct INSERT into foods must be blocked for authenticated';

  v_failed := false;
  BEGIN
    DELETE FROM public.stock_events WHERE fridge_id = v_fridge_a;
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Direct DELETE on stock_events must be blocked for authenticated';

  v_failed := false;
  BEGIN
    INSERT INTO public.scans (fridge_id, created_by, source_type, status, confirmed_at)
    VALUES (v_fridge_a, v_user_a, 'RECEIPT', 'CONFIRMED', now());
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Direct INSERT into scans with status=CONFIRMED must be blocked by RLS WITH CHECK';

  -- ============================================================================
  -- 4. add_manual_food, update_food_details, confirm_scan (OCR + Idempotency)
  -- ============================================================================
  SELECT id INTO v_ing_beef FROM public.ingredients WHERE search_text = 'thit bo' LIMIT 1;
  SELECT id INTO v_ing_sauce FROM public.ingredients WHERE search_text = 'nuoc mam' LIMIT 1;
  ASSERT v_ing_beef IS NOT NULL AND v_ing_sauce IS NOT NULL, 'Expected catalog ingredients Thịt bò & Nước mắm';

  -- Lot 1: 200g Thịt bò, expiry tomorrow, 60,000 VND
  v_res := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Thịt bò Úc',
      'ingredient_id', v_ing_beef,
      'qty_display', 200,
      'unit_display', 'g',
      'expiry_date', (v_today + 1)::text,
      'expiry_source', 'LABEL',
      'price_vnd', 60000
    ),
    'add-lot-1'
  );
  v_lot1 := (v_res->>'food_id')::uuid;
  ASSERT v_res->>'conversion_status' = 'EXACT' AND (v_res->>'qty_base')::numeric = 200,
    'Lot 1 conversion mismatch';

  -- Retry add_manual_food with same key + payload -> exact cached result
  v_res2 := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Thịt bò Úc',
      'ingredient_id', v_ing_beef,
      'qty_display', 200,
      'unit_display', 'g',
      'expiry_date', (v_today + 1)::text,
      'expiry_source', 'LABEL',
      'price_vnd', 60000
    ),
    'add-lot-1'
  );
  ASSERT (v_res2->>'food_id')::uuid = v_lot1, 'add_manual_food idempotent retry must return same food_id';

  -- Lot 2: 300g Thịt bò, expiry in 5 days, 90,000 VND
  v_res := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Thịt bò thăn',
      'ingredient_id', v_ing_beef,
      'qty_display', 300,
      'unit_display', 'g',
      'expiry_date', (v_today + 5)::text,
      'expiry_source', 'USER_INPUT',
      'price_vnd', 90000
    ),
    'add-lot-2'
  );
  v_lot2 := (v_res->>'food_id')::uuid;

  -- Verify M (15 ml) vs m (5 ml) case-sensitive unit conversion in add_manual_food
  v_res := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Nước mắm thìa canh',
      'ingredient_id', v_ing_sauce,
      'qty_display', 2,
      'unit_display', 'M'
    ),
    'add-sauce-big-M'
  );
  ASSERT v_res->>'conversion_status' = 'ESTIMATED'
     AND (v_res->>'qty_base')::numeric = 30
     AND v_res->>'base_unit' = 'ml',
    format('Expected 2 M -> 30 ml ESTIMATED, got %s', v_res);

  v_res := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Nước mắm thìa nhỏ',
      'ingredient_id', v_ing_sauce,
      'qty_display', 2,
      'unit_display', 'm'
    ),
    'add-sauce-small-m'
  );
  ASSERT v_res->>'conversion_status' = 'ESTIMATED'
     AND (v_res->>'qty_base')::numeric = 10
     AND v_res->>'base_unit' = 'ml',
    format('Expected 2 m -> 10 ml ESTIMATED, got %s', v_res);

  -- UNKNOWN conversion lot: 2 bó Rau (UNKNOWN)
  v_res := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Rau muống',
      'qty_display', 2,
      'unit_display', 'bó',
      'price_vnd', 20000
    ),
    'add-lot-unknown'
  );
  v_lot_unknown := (v_res->>'food_id')::uuid;
  ASSERT v_res->>'conversion_status' = 'UNKNOWN' AND v_res->>'qty_base' IS NULL,
    'Unit bó without rule must remain UNKNOWN with NULL qty_base';

  -- update_food_details changes name without mutating qty/status
  v_res := public.update_food_details(v_lot_unknown, p_name => 'Rau muống hữu cơ');
  ASSERT v_res->>'name' = 'Rau muống hữu cơ' AND (v_res->>'qty_display')::numeric = 2
    AND NOT (v_res ? 'location'),
    'update_food_details must update name only without location';

  -- Test OCR Scan -> Pending check -> Approve/Skip -> confirm_scan idempotency
  INSERT INTO public.scans (fridge_id, created_by, source_type, status, bill_storage_path)
  VALUES (v_fridge_a, v_user_a, 'RECEIPT', 'NEEDS_REVIEW', v_fridge_a::text || '/scan1/bill.jpg')
  RETURNING id INTO v_scan_id;

  -- Verify client cannot self-set CONFIRMED on scan
  v_failed := false;
  BEGIN
    UPDATE public.scans SET status = 'CONFIRMED', confirmed_at = now() WHERE id = v_scan_id;
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Client UPDATE setting scans.status = CONFIRMED must be blocked by RLS';

  INSERT INTO public.scan_items (
    scan_id, line_number, ingredient_id, raw_name, name, qty_display, unit_display,
    qty_base, base_unit, conversion_status, price_vnd, source_type, match_status, review_status
  )
  VALUES (
    v_scan_id, 1, v_ing_sauce, 'NUOC MAM 500ML', 'Nước mắm', 500, 'ml',
    500, 'ml', 'EXACT', 50000, 'RECEIPT', 'AUTO_MATCHED', 'PENDING'
  )
  RETURNING id INTO v_item_pending;

  INSERT INTO public.scan_items (
    scan_id, line_number, raw_name, name, qty_display, unit_display,
    source_type, match_status, review_status
  )
  VALUES (
    v_scan_id, 2, 'TUI NILON', 'Túi nilon', 1, 'cái',
    'RECEIPT', 'UNMATCHED', 'SKIPPED'
  )
  RETURNING id INTO v_item_skipped;

  -- Should fail while line 1 is PENDING
  v_failed := false;
  BEGIN
    PERFORM public.confirm_scan(v_scan_id, 'confirm-scan-1');
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%SCAN_HAS_PENDING_ITEMS%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'confirm_scan must fail if any scan_item is PENDING';

  UPDATE public.scan_items SET review_status = 'APPROVED' WHERE id = v_item_pending;
  v_res := public.confirm_scan(v_scan_id, 'confirm-scan-1');
  ASSERT (v_res->>'created_count')::integer = 1 AND v_res->>'status' = 'CONFIRMED',
    'confirm_scan must create exactly 1 approved lot (skipping SKIPPED)';

  -- Retry confirm_scan with same key -> returns identical cached JSON
  v_res2 := public.confirm_scan(v_scan_id, 'confirm-scan-1');
  ASSERT v_res2 = v_res, 'confirm_scan idempotent retry must return exact cached result';

  -- Retry confirm_scan with DIFFERENT key -> SCAN_ALREADY_CONFIRMED
  v_failed := false;
  BEGIN
    PERFORM public.confirm_scan(v_scan_id, 'confirm-scan-diff-key');
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%SCAN_ALREADY_CONFIRMED%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'confirm_scan with new key on confirmed scan must fail';

  RAISE NOTICE '[PASS] Test 3 & 4: RLS blocks, manual food, update_food_details, and confirm_scan';

  -- ============================================================================
  -- 5. confirm_cooking (FEFO Order, Partial VND Rounding, Insufficient Rollback)
  -- ============================================================================
  -- Cook 350g beef -> consumes all 200g of Lot 1 (60,000 VND) then 150g of Lot 2 (45,000 VND)
  v_res := public.confirm_cooking(
    v_fridge_a,
    NULL,
    2,
    jsonb_build_array(
      jsonb_build_object('ingredient_id', v_ing_beef, 'qty_base', 350, 'base_unit', 'g'),
      jsonb_build_object('food_id', v_lot_unknown, 'qty_display', 1)
    ),
    'cook-1'
  );

  -- Retry confirm_cooking with same key & payload -> must NOT double-deduct
  v_res2 := public.confirm_cooking(
    v_fridge_a,
    NULL,
    2,
    jsonb_build_array(
      jsonb_build_object('ingredient_id', v_ing_beef, 'qty_base', 350, 'base_unit', 'g'),
      jsonb_build_object('food_id', v_lot_unknown, 'qty_display', 1)
    ),
    'cook-1'
  );
  ASSERT v_res2 = v_res, 'confirm_cooking idempotent retry must return exact cached result';

  -- Retry confirm_cooking with same key & DIFFERENT payload -> IDEMPOTENCY_KEY_CONFLICT
  v_failed := false;
  BEGIN
    PERFORM public.confirm_cooking(
      v_fridge_a, NULL, 4,
      jsonb_build_array(jsonb_build_object('food_id', v_lot_unknown, 'qty_display', 1)),
      'cook-1'
    );
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%IDEMPOTENCY_KEY_CONFLICT%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'confirm_cooking with same key and different payload must raise IDEMPOTENCY_KEY_CONFLICT';

  SELECT * INTO v_food_row FROM public.foods WHERE id = v_lot1;
  ASSERT v_food_row.status = 'CONSUMED' AND v_food_row.qty_display = 0 AND v_food_row.settled_value_vnd = 60000,
    format('Lot 1 FEFO mismatch: status=%s qty=%s settled=%s', v_food_row.status, v_food_row.qty_display, v_food_row.settled_value_vnd);

  SELECT * INTO v_food_row FROM public.foods WHERE id = v_lot2;
  ASSERT v_food_row.status = 'ACTIVE' AND v_food_row.qty_base = 150 AND v_food_row.settled_value_vnd = 45000,
    format('Lot 2 FEFO mismatch: status=%s qty=%s settled=%s', v_food_row.status, v_food_row.qty_base, v_food_row.settled_value_vnd);

  SELECT * INTO v_food_row FROM public.foods WHERE id = v_lot_unknown;
  ASSERT v_food_row.status = 'ACTIVE' AND v_food_row.qty_display = 1 AND v_food_row.settled_value_vnd = 10000,
    'Unknown unit lot Mode A deduction mismatch';

  -- Try cooking 500g beef when only 150g remains -> rollback cleanly
  v_failed := false;
  BEGIN
    PERFORM public.confirm_cooking(
      v_fridge_a, NULL, 2,
      jsonb_build_array(jsonb_build_object('ingredient_id', v_ing_beef, 'qty_base', 500, 'base_unit', 'g')),
      'cook-fail-1'
    );
  EXCEPTION WHEN OTHERS THEN
    IF SQLERRM LIKE '%INSUFFICIENT_STOCK%' THEN v_failed := true; END IF;
  END;
  ASSERT v_failed, 'confirm_cooking must raise INSUFFICIENT_STOCK and rollback';

  SELECT COUNT(*) INTO v_cnt FROM public.cooking_sessions WHERE fridge_id = v_fridge_a;
  ASSERT v_cnt = 1, 'Failed cooking_session must be rolled back';

  -- ============================================================================
  -- 6. mutate_food_stock (DISCARD != EXPIRED, ADJUSTMENT_IN) & get_fridge_analytics
  -- ============================================================================
  -- Add an expired ACTIVE lot (expiry = yesterday - 1, 30,000 VND)
  v_res := public.add_manual_food(
    v_fridge_a,
    jsonb_build_object(
      'name', 'Sữa tươi hết hạn',
      'qty_display', 1000,
      'unit_display', 'ml',
      'expiry_date', (v_today - 2)::text,
      'expiry_source', 'LABEL',
      'price_vnd', 30000
    ),
    'add-expired-lot'
  );
  v_lot_expired := (v_res->>'food_id')::uuid;

  -- Check analytics BEFORE discarding: expired_active_lots=1, active_expired_value_vnd=30000, total_discarded_vnd=0
  v_analytics := public.get_fridge_analytics(v_fridge_a);
  ASSERT (v_analytics->'lot_summary'->>'expired_active_lots')::integer = 1
     AND (v_analytics->>'active_expired_value_vnd')::bigint = 30000
     AND (v_analytics->>'total_discarded_vnd')::bigint = 0,
    format('Expired != Discarded invariant failed: %s', v_analytics);

  -- Test ADJUSTMENT_IN on Lot 2 (+50g -> 200g, initial_qty_display stays 300) then DISCARD entire 200g -> settled must equal 90,000 exactly!
  v_res := public.mutate_food_stock(v_lot2, 'ADJUSTMENT_IN', 50, 'Cân lại', 'adj-lot2-1');
  ASSERT (v_res->>'qty_display')::numeric = 200, 'ADJUSTMENT_IN failed';

  v_res := public.mutate_food_stock(v_lot2, 'DISCARD', 200, 'Hỏng', 'discard-lot2-1');
  SELECT * INTO v_food_row FROM public.foods WHERE id = v_lot2;
  ASSERT v_food_row.status = 'DISCARDED' AND v_food_row.qty_display = 0 AND v_food_row.settled_value_vnd = 90000,
    format('Full discard settled_value_vnd must match price_vnd 90000, got %s', v_food_row.settled_value_vnd);

  -- Verify analytics after discard: consumed = 60000 + 45000 + 10000 = 115000, discarded = 45000, purchased = 60000+90000+20000+50000+30000 = 250000
  v_analytics := public.get_fridge_analytics(v_fridge_a);
  ASSERT (v_analytics->>'total_purchased_vnd')::bigint = 250000
     AND (v_analytics->>'total_consumed_vnd')::bigint = 115000
     AND (v_analytics->>'total_discarded_vnd')::bigint = 45000
     AND (v_analytics->>'active_expired_value_vnd')::bigint = 30000,
    format('Analytics totals mismatch: %s', v_analytics);

  -- ============================================================================
  -- 7. Storage Bucket 'receipts' RLS Verification
  -- ============================================================================
  -- User A (OWNER) & User B (EDITOR) can insert/select under v_fridge_a prefix
  INSERT INTO storage.objects (bucket_id, name, owner)
  VALUES ('receipts', v_fridge_a::text || '/scan1/receipt.webp', v_user_a);

  SELECT COUNT(*) INTO v_cnt FROM storage.objects WHERE bucket_id = 'receipts';
  ASSERT v_cnt = 1, 'Owner should see own fridge storage object';

  -- User C (non-member) sees 0 rows and cannot insert under v_fridge_a prefix
  PERFORM set_config('request.jwt.claim.sub', v_user_c::text, true);
  SELECT COUNT(*) INTO v_cnt FROM storage.objects WHERE bucket_id = 'receipts';
  ASSERT v_cnt = 0, 'Non-member must not see fridge receipts in storage';

  v_failed := false;
  BEGIN
    INSERT INTO storage.objects (bucket_id, name, owner)
    VALUES ('receipts', v_fridge_a::text || '/hack/bad.jpg', v_user_c);
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Non-member must be blocked from uploading to User A fridge storage prefix';

  -- Malformed non-UUID prefix must be rejected cleanly by RLS (no UUID cast exception)
  PERFORM set_config('request.jwt.claim.sub', v_user_a::text, true);
  v_failed := false;
  BEGIN
    INSERT INTO storage.objects (bucket_id, name, owner)
    VALUES ('receipts', 'not-a-uuid/bad.jpg', v_user_a);
  EXCEPTION WHEN insufficient_privilege THEN
    v_failed := true;
  END;
  ASSERT v_failed, 'Malformed storage path prefix must fail cleanly with RLS error';

  PERFORM set_config('role', 'none', true);
  RAISE NOTICE '[PASS] Test 5, 6 & 7: FEFO cooking, rollback, DISCARD!=EXPIRED, analytics VND, and storage RLS';
END;
$$;
