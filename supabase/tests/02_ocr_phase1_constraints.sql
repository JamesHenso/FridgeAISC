-- 02_ocr_phase1_constraints.sql
-- Verifies Phase 1 OCR migration (20261125000006_ocr_intake_phase1.sql) constraints,
-- quota index, and compatibility with public.confirm_scan on PostgreSQL 17 local.
-- Runs inside BEGIN ... ROLLBACK so zero test fixtures are persisted.

BEGIN;

DO $$
DECLARE
  v_user_id uuid := '02000000-0000-4000-8000-000000000001';
  v_fridge_id uuid;
  v_ing_id uuid := '02000000-0000-4000-8000-000000000011';
  v_scan_id uuid;
  v_scan_backfill_id uuid;
  v_scan_paths_id uuid;
  v_item_ok_id uuid;
  v_res jsonb;
  v_food_cnt integer;
  v_failed boolean;
  v_constraint text;
  v_backfilled_paths text[];
BEGIN
  -- 1. Verify idx_scans_fridge_quota exists on public.scans
  ASSERT EXISTS (
    SELECT 1
    FROM pg_indexes
    WHERE schemaname = 'public'
      AND tablename = 'scans'
      AND indexname = 'idx_scans_fridge_quota'
  ), 'Expected index idx_scans_fridge_quota on public.scans';

  -- Setup test user (trigger creates profile, user_settings, fridge, OWNER membership) and ingredient
  INSERT INTO auth.users (id, email, raw_user_meta_data)
  VALUES (
    v_user_id,
    'ocr-phase1-test@example.com',
    '{"name":"OCR Phase1 Tester","fridge_name":"Tủ OCR Phase 1"}'::jsonb
  );

  SELECT active_fridge_id INTO v_fridge_id
  FROM public.user_settings
  WHERE user_id = v_user_id;
  ASSERT v_fridge_id IS NOT NULL, 'Expected active_fridge_id created by auth trigger';

  INSERT INTO public.ingredients (id, name, search_text, base_unit, category)
  VALUES (v_ing_id, 'Thịt ba chỉ test OCR', 'thit ba chi test ocr', 'g', 'Thịt')
  ON CONFLICT (id) DO NOTHING;

  -- Switch session to authenticated user (matching RLS + RPC expectations)
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', v_user_id::text, true);

  -- 2. Verify bill_storage_paths accepts 1..4 elements and rejects 5 elements
  INSERT INTO public.scans (
    fridge_id, created_by, source_type, status, bill_storage_path, bill_storage_paths, purchased_at
  )
  VALUES (
    v_fridge_id,
    v_user_id,
    'RECEIPT',
    'UPLOADED',
    v_fridge_id::text || '/s1/page_01.jpg',
    ARRAY[v_fridge_id::text || '/s1/page_01.jpg'],
    '2026-11-25T10:00:00Z'::timestamptz
  )
  RETURNING id INTO v_scan_backfill_id;

  INSERT INTO public.scans (
    fridge_id, created_by, source_type, status, bill_storage_path, bill_storage_paths
  )
  VALUES (
    v_fridge_id,
    v_user_id,
    'RECEIPT',
    'UPLOADED',
    v_fridge_id::text || '/s4/page_01.jpg',
    ARRAY[
      v_fridge_id::text || '/s4/page_01.jpg',
      v_fridge_id::text || '/s4/page_02.jpg',
      v_fridge_id::text || '/s4/page_03.jpg',
      v_fridge_id::text || '/s4/page_04.jpg'
    ]
  )
  RETURNING id INTO v_scan_paths_id;

  SELECT bill_storage_paths INTO v_backfilled_paths
  FROM public.scans
  WHERE id = v_scan_paths_id;
  ASSERT cardinality(v_backfilled_paths) = 4, 'Expected 4 paths stored in bill_storage_paths';

  v_failed := false;
  v_constraint := NULL;
  BEGIN
    INSERT INTO public.scans (
      fridge_id, created_by, source_type, status, bill_storage_paths
    )
    VALUES (
      v_fridge_id,
      v_user_id,
      'RECEIPT',
      'UPLOADED',
      ARRAY[
        v_fridge_id::text || '/s5/page_01.jpg',
        v_fridge_id::text || '/s5/page_02.jpg',
        v_fridge_id::text || '/s5/page_03.jpg',
        v_fridge_id::text || '/s5/page_04.jpg',
        v_fridge_id::text || '/s5/page_05.jpg'
      ]
    );
  EXCEPTION WHEN check_violation THEN
    GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
    IF SQLSTATE = '23514' AND v_constraint = 'chk_scans_storage_paths_max' THEN
      v_failed := true;
    END IF;
  END;
  ASSERT v_failed, 'Expected chk_scans_storage_paths_max (23514) for 5 bill_storage_paths';

  -- Create a NEEDS_REVIEW scan for scan_items + confirm_scan verification
  INSERT INTO public.scans (
    fridge_id, created_by, source_type, status, bill_storage_path, bill_storage_paths, purchased_at
  )
  VALUES (
    v_fridge_id,
    v_user_id,
    'RECEIPT',
    'NEEDS_REVIEW',
    v_fridge_id::text || '/s-review/page_01.jpg',
    ARRAY[v_fridge_id::text || '/s-review/page_01.jpg'],
    '2026-11-25T10:30:00Z'::timestamptz
  )
  RETURNING id INTO v_scan_id;

  -- 3. Verify scan_items skip_reason & review_status constraints
  -- Accept APPROVED item with NULL skip_reason and all 8 valid audit_flags
  INSERT INTO public.scan_items (
    scan_id, line_number, ingredient_id, raw_name, name, qty_display, unit_display,
    qty_base, base_unit, conversion_status, price_vnd, source_type, match_status,
    review_status, skip_reason, audit_flags
  )
  VALUES (
    v_scan_id, 1, v_ing_id, 'THIT BA CHI', 'Thịt ba chỉ test OCR', 0.5, 'kg',
    500, 'g', 'EXACT', 85000, 'RECEIPT', 'AUTO_MATCHED',
    'APPROVED', NULL,
    ARRAY[
      'MATH_MISMATCH',
      'MISSING_QTY',
      'MISSING_UNIT',
      'DECIMAL_SHIFT_SUSPECT',
      'DECIMAL_SHIFT_CORRECTED',
      'OVERLAP_SUSPECT',
      'RECEIPT_TOTAL_MISMATCH',
      'UNMATCHED_INGREDIENT'
    ]::text[]
  )
  RETURNING id INTO v_item_ok_id;

  -- Accept SKIPPED item with skip_reason = 'NON_FOOD'
  INSERT INTO public.scan_items (
    scan_id, line_number, raw_name, name, qty_display, unit_display,
    price_vnd, source_type, match_status, review_status, skip_reason, audit_flags
  )
  VALUES (
    v_scan_id, 2, 'KHAN GIAY', 'Khăn giấy', 1, 'gói',
    12000, 'RECEIPT', 'UNMATCHED', 'SKIPPED', 'NON_FOOD', '{}'::text[]
  );

  -- Reject APPROVED item with skip_reason = 'NON_FOOD' (chk_scan_items_skip_reason_status)
  v_failed := false;
  v_constraint := NULL;
  BEGIN
    INSERT INTO public.scan_items (
      scan_id, line_number, raw_name, name, qty_display, unit_display,
      source_type, match_status, review_status, skip_reason
    )
    VALUES (
      v_scan_id, 3, 'KHAN GIAY', 'Khăn giấy', 1, 'gói',
      'RECEIPT', 'UNMATCHED', 'APPROVED', 'NON_FOOD'
    );
  EXCEPTION WHEN check_violation THEN
    GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
    IF SQLSTATE = '23514' AND v_constraint = 'chk_scan_items_skip_reason_status' THEN
      v_failed := true;
    END IF;
  END;
  ASSERT v_failed, 'Expected chk_scan_items_skip_reason_status (23514) for APPROVED with skip_reason';

  -- Reject invalid skip_reason (chk_scan_items_skip_reason)
  v_failed := false;
  v_constraint := NULL;
  BEGIN
    INSERT INTO public.scan_items (
      scan_id, line_number, raw_name, name, qty_display, unit_display,
      source_type, match_status, review_status, skip_reason
    )
    VALUES (
      v_scan_id, 4, 'OTHER', 'Other', 1, 'cái',
      'RECEIPT', 'UNMATCHED', 'SKIPPED', 'INVALID_REASON'
    );
  EXCEPTION WHEN check_violation THEN
    GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
    IF SQLSTATE = '23514' AND v_constraint = 'chk_scan_items_skip_reason' THEN
      v_failed := true;
    END IF;
  END;
  ASSERT v_failed, 'Expected chk_scan_items_skip_reason (23514) for invalid skip_reason';

  -- 4. Reject unknown flag in audit_flags (chk_scan_items_audit_flags)
  v_failed := false;
  v_constraint := NULL;
  BEGIN
    INSERT INTO public.scan_items (
      scan_id, line_number, raw_name, name, qty_display, unit_display,
      source_type, match_status, review_status, audit_flags
    )
    VALUES (
      v_scan_id, 5, 'UNKNOWN FLAG TEST', 'Unknown flag item', 1, 'kg',
      'RECEIPT', 'UNMATCHED', 'PENDING', ARRAY['UNKNOWN_FLAG']::text[]
    );
  EXCEPTION WHEN check_violation THEN
    GET STACKED DIAGNOSTICS v_constraint = CONSTRAINT_NAME;
    IF SQLSTATE = '23514' AND v_constraint = 'chk_scan_items_audit_flags' THEN
      v_failed := true;
    END IF;
  END;
  ASSERT v_failed, 'Expected chk_scan_items_audit_flags (23514) for unknown audit flag';

  -- 5. Verify confirm_scan creates exactly 1 row in public.foods for 1 APPROVED + 1 SKIPPED
  v_res := public.confirm_scan(v_scan_id, 'ocr-p1-constraint-test');
  ASSERT (v_res->>'created_count')::integer = 1 AND v_res->>'status' = 'CONFIRMED',
    format('Expected created_count=1 and status=CONFIRMED, got %s', v_res);

  SELECT COUNT(*) INTO v_food_cnt
  FROM public.foods
  WHERE fridge_id = v_fridge_id;
  ASSERT v_food_cnt = 1, format('Expected exactly 1 food row inserted, got %s', v_food_cnt);

  PERFORM set_config('role', 'none', true);
  RAISE NOTICE '[PASS] 02_ocr_phase1_constraints: all 5 constraint and confirm_scan checks passed';
END;
$$;

ROLLBACK;
