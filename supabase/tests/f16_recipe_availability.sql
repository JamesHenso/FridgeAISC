-- f16_recipe_availability.sql
-- FW-F16-A: kiểm chứng RPC public.get_recipe_availability (contract docs/contracts/F16_RECIPE_DETAIL.md §4-§5, §9.1 T1-T10).
-- Chạy trên PostgreSQL 17 LOCAL sau 00_local_supabase_compat.sql và các migrations.
-- KHÔNG chạy lên Supabase production. Toàn bộ dữ liệu test bị ROLLBACK ở cuối file.
\set ON_ERROR_STOP on
BEGIN;

\ir 00_local_supabase_compat.sql
\ir ../migrations/20261118000001_init_extensions_and_schemas.sql
\ir ../migrations/20261118000002_core_tables_and_constraints.sql
\ir ../migrations/20261118000003_rls_and_storage_policies.sql
\ir ../migrations/20261118000004_atomic_rpcs.sql
\ir ../migrations/20261119000005_recipe_search_name_and_method.sql
\ir ../migrations/20261129000001_repair_recipe_search_text.sql
\ir ../migrations/20261201000001_recipe_availability_rpc.sql

-- Fixture: user A (OWNER tủ T1, active = T1), user B (không tủ, không member T1).
INSERT INTO auth.users (id, email) VALUES
  ('f16a0000-0000-4000-8000-0000000000a1', 'f16a@example.com'),
  ('f16a0000-0000-4000-8000-0000000000b1', 'f16b@example.com'),
  ('f16a0000-0000-4000-8000-0000000000c1', 'f16c@example.com');

INSERT INTO public.fridges (id, owner_id, name)
VALUES ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-0000000000a1', 'T1');

INSERT INTO public.fridge_members (fridge_id, user_id, role, invited_by)
VALUES
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-0000000000a1', 'OWNER', 'f16a0000-0000-4000-8000-0000000000a1'),
  -- OWNER phụ để guard_last_owner cho phép A rời tủ ở T10.
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-0000000000c1', 'OWNER', 'f16a0000-0000-4000-8000-0000000000a1');

UPDATE public.user_settings
SET active_fridge_id = 'f16a0000-0000-4000-8000-0000000000f1'
WHERE user_id = 'f16a0000-0000-4000-8000-0000000000a1';

INSERT INTO public.ingredients (id, name, search_text, base_unit, category) VALUES
  ('f16a0000-0000-4000-8000-000000000011', 'Ing A', 'ing a', 'g', 'Test'),
  ('f16a0000-0000-4000-8000-000000000012', 'Ing B', 'ing b', 'pcs', 'Test'),
  ('f16a0000-0000-4000-8000-000000000013', 'Ing C', 'ing c', 'g', 'Test'),
  ('f16a0000-0000-4000-8000-000000000014', 'Ing D', 'ing d', 'g', 'Test'),
  ('f16a0000-0000-4000-8000-000000000015', 'Ing E', 'ing e', 'ml', 'Test'),
  ('f16a0000-0000-4000-8000-000000000016', 'Ing F', 'ing f', 'g', 'Test');

-- Công thức R1 servings = 2, 6 dòng theo §9.1.
INSERT INTO public.recipes (id, name, slug, category, method)
VALUES ('f16a0000-0000-4000-8000-0000000000d1', 'F16 Recipe', 'f16-recipe', 'Test', 'Luộc');

INSERT INTO public.recipe_details (recipe_id, servings, difficulty)
VALUES ('f16a0000-0000-4000-8000-0000000000d1', 2, 'Dễ');

INSERT INTO public.recipe_ingredients
  (id, recipe_id, ingredient_id, name, quantity_text, quantity_num, unit_text, qty_base, base_unit, conversion_status, is_estimate, sort_order)
VALUES
  ('f16a0000-0000-4000-8000-000000000021', 'f16a0000-0000-4000-8000-0000000000d1', 'f16a0000-0000-4000-8000-000000000011', 'Ing A', '150', 150, 'g', 150, 'g', 'EXACT', false, 1),
  ('f16a0000-0000-4000-8000-000000000022', 'f16a0000-0000-4000-8000-0000000000d1', 'f16a0000-0000-4000-8000-000000000012', 'Ing B', '2', 2, 'pcs', 2, 'pcs', 'EXACT', false, 2),
  ('f16a0000-0000-4000-8000-000000000023', 'f16a0000-0000-4000-8000-0000000000d1', 'f16a0000-0000-4000-8000-000000000013', 'Ing C', '1 bó', NULL, NULL, NULL, NULL, 'UNKNOWN', false, 3),
  ('f16a0000-0000-4000-8000-000000000024', 'f16a0000-0000-4000-8000-0000000000d1', 'f16a0000-0000-4000-8000-000000000014', 'Ing D', 'vừa đủ', NULL, NULL, NULL, NULL, 'UNKNOWN', true, 4),
  ('f16a0000-0000-4000-8000-000000000025', 'f16a0000-0000-4000-8000-0000000000d1', 'f16a0000-0000-4000-8000-000000000015', 'Ing E', '100', 100, 'ml', 100, 'ml', 'EXACT', false, 5),
  ('f16a0000-0000-4000-8000-000000000026', 'f16a0000-0000-4000-8000-0000000000d1', 'f16a0000-0000-4000-8000-000000000016', 'Ing F', '50', 50, 'g', 50, 'g', 'EXACT', false, 6);

-- Tồn T1: (a) 100g + 200g · (b) 1 pcs · (c) 1 lô UNKNOWN · (d) 1 lô · (e) 1 lô hết hạn hôm qua · (f) 1 lô CONSUMED.
INSERT INTO public.foods
  (fridge_id, ingredient_id, name, initial_qty_display, qty_display, unit_display, initial_qty_base, qty_base, base_unit, conversion_status, expiry_date, status)
VALUES
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000011', 'Ing A lot 1', 100, 100, 'g', 100, 100, 'g', 'EXACT', NULL, 'ACTIVE'),
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000011', 'Ing A lot 2', 200, 200, 'g', 200, 200, 'g', 'EXACT', NULL, 'ACTIVE'),
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000012', 'Ing B lot', 1, 1, 'pcs', 1, 1, 'pcs', 'EXACT', NULL, 'ACTIVE'),
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000013', 'Ing C lot', 1, 1, 'bó', NULL, NULL, NULL, 'UNKNOWN', NULL, 'ACTIVE'),
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000014', 'Ing D lot', 1, 1, 'gói', 1, 1, 'pcs', 'ESTIMATED', NULL, 'ACTIVE'),
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000015', 'Ing E lot', 100, 100, 'ml', 100, 100, 'ml', 'EXACT', CURRENT_DATE - 1, 'ACTIVE'),
  ('f16a0000-0000-4000-8000-0000000000f1', 'f16a0000-0000-4000-8000-000000000016', 'Ing F lot', 50, 0, 'g', 50, 0, 'g', 'EXACT', NULL, 'CONSUMED');

-- Công thức R2 servings NULL (T9): 1 dòng EXACT 100 g của ingredient A.
INSERT INTO public.recipes (id, name, slug, category, method)
VALUES ('f16a0000-0000-4000-8000-0000000000d2', 'F16 NoServ', 'f16-noserv', 'Test', 'Luộc');

INSERT INTO public.recipe_details (recipe_id, servings, difficulty)
VALUES ('f16a0000-0000-4000-8000-0000000000d2', NULL, 'Dễ');

INSERT INTO public.recipe_ingredients
  (id, recipe_id, ingredient_id, name, quantity_text, quantity_num, unit_text, qty_base, base_unit, conversion_status, is_estimate, sort_order)
VALUES
  ('f16a0000-0000-4000-8000-000000000031', 'f16a0000-0000-4000-8000-0000000000d2', 'f16a0000-0000-4000-8000-000000000011', 'Ing A', '100', 100, 'g', 100, 'g', 'EXACT', false, 1);

DO $$
DECLARE
  v_a uuid := 'f16a0000-0000-4000-8000-0000000000a1';
  v_b uuid := 'f16a0000-0000-4000-8000-0000000000b1';
  v_t1 uuid := 'f16a0000-0000-4000-8000-0000000000f1';
  v_r1 uuid := 'f16a0000-0000-4000-8000-0000000000d1';
  v_r2 uuid := 'f16a0000-0000-4000-8000-0000000000d2';
  v_ri_a uuid := 'f16a0000-0000-4000-8000-000000000021';
  v_ri_b uuid := 'f16a0000-0000-4000-8000-000000000022';
  v_ri_c uuid := 'f16a0000-0000-4000-8000-000000000023';
  v_ri_d uuid := 'f16a0000-0000-4000-8000-000000000024';
  v_ri_e uuid := 'f16a0000-0000-4000-8000-000000000025';
  v_ri_f uuid := 'f16a0000-0000-4000-8000-000000000026';
  v_ri_r2 uuid := 'f16a0000-0000-4000-8000-000000000031';
  v_res jsonb;
  v_item jsonb;
  v_err text;
BEGIN
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', v_a::text, true);

  -- T1: A, servings NULL
  v_res := public.get_recipe_availability(v_r1);
  ASSERT v_res->>'fridge_status' = 'OK', 'T1: fridge_status phải là OK';
  ASSERT (v_res->>'fridge_id')::uuid = v_t1, 'T1: fridge_id phải là T1';
  ASSERT (v_res->>'base_servings')::int = 2, 'T1: base_servings phải là 2';
  ASSERT (v_res->>'servings')::int = 2, 'T1: servings phải là 2';
  ASSERT (v_res->>'servings_scalable')::boolean, 'T1: servings_scalable phải là true';
  ASSERT jsonb_array_length(v_res->'items') = 6, 'T1: phải có đủ 6 dòng nguyên liệu';
  ASSERT (v_res->'summary'->>'total')::int = 6, 'T1: summary.total phải là 6';
  ASSERT (v_res->'summary'->>'available')::int = 2, 'T1: summary.available phải là 2';
  ASSERT (v_res->'summary'->>'possibly_available')::int = 1, 'T1: summary.possibly_available phải là 1';
  ASSERT (v_res->'summary'->>'insufficient')::int = 1, 'T1: summary.insufficient phải là 1';
  ASSERT (v_res->'summary'->>'missing')::int = 2, 'T1: summary.missing phải là 2';

  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_a;
  ASSERT v_item->>'availability' = 'AVAILABLE', 'T1a: 300g >= 150g phải AVAILABLE';
  ASSERT (v_item->>'required_qty_base')::numeric = 150, 'T1a: required phải là 150';
  ASSERT (v_item->>'available_qty_base')::numeric = 300, 'T1a: available phải là 300';
  ASSERT (v_item->>'missing_qty_base')::numeric = 0, 'T1a: missing phải là 0';

  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_b;
  ASSERT v_item->>'availability' = 'INSUFFICIENT', 'T1b: 1/2 pcs phải INSUFFICIENT';
  ASSERT (v_item->>'available_qty_base')::numeric = 1, 'T1b: available phải là 1';
  ASSERT (v_item->>'missing_qty_base')::numeric = 1, 'T1b: missing phải là 1';

  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_c;
  ASSERT v_item->>'availability' = 'POSSIBLY_AVAILABLE', 'T1c: dòng UNKNOWN có lô phải POSSIBLY_AVAILABLE';
  ASSERT v_item->'required_qty_base' = 'null'::jsonb, 'T1c: required phải NULL';
  ASSERT v_item->'available_qty_base' = 'null'::jsonb, 'T1c: available phải NULL';
  ASSERT v_item->'missing_qty_base' = 'null'::jsonb, 'T1c: missing phải NULL';

  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_d;
  ASSERT v_item->>'availability' = 'AVAILABLE', 'T1d: is_estimate có lô phải AVAILABLE';

  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_e;
  ASSERT v_item->>'availability' = 'MISSING', 'T1e: lô hết hạn không tính → MISSING';
  ASSERT (v_item->>'expired_in_fridge')::boolean, 'T1e: expired_in_fridge phải true';
  ASSERT (v_item->>'available_qty_base')::numeric = 0, 'T1e: available phải là 0';
  ASSERT (v_item->>'missing_qty_base')::numeric = 100, 'T1e: missing phải là 100';

  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_f;
  ASSERT v_item->>'availability' = 'MISSING', 'T1f: lô CONSUMED không tính → MISSING';
  ASSERT NOT (v_item->>'expired_in_fridge')::boolean, 'T1f: expired_in_fridge phải false';

  RAISE NOTICE 'T1 PASS';

  -- T2: A, servings 4 (factor 2)
  v_res := public.get_recipe_availability(v_r1, 4);
  ASSERT (v_res->>'servings')::int = 4, 'T2: servings phải là 4';
  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_a;
  ASSERT v_item->>'availability' = 'AVAILABLE', 'T2a: 300g >= 300g phải AVAILABLE';
  ASSERT (v_item->>'required_qty_base')::numeric = 300, 'T2a: required phải là 300';
  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_b;
  ASSERT v_item->>'availability' = 'INSUFFICIENT', 'T2b: 1/4 pcs phải INSUFFICIENT';
  ASSERT (v_item->>'missing_qty_base')::numeric = 3, 'T2b: missing phải là 3';
  RAISE NOTICE 'T2 PASS';

  -- T3: A, servings 6 (factor 3)
  v_res := public.get_recipe_availability(v_r1, 6);
  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_a;
  ASSERT v_item->>'availability' = 'INSUFFICIENT', 'T3a: 300/450 phải INSUFFICIENT';
  ASSERT (v_item->>'required_qty_base')::numeric = 450, 'T3a: required phải là 450';
  ASSERT (v_item->>'missing_qty_base')::numeric = 150, 'T3a: missing phải là 150';
  RAISE NOTICE 'T3 PASS';

  -- T9: công thức servings NULL, A truyền p_servings = 4 bị bỏ qua
  v_res := public.get_recipe_availability(v_r2, 4);
  ASSERT NOT (v_res->>'servings_scalable')::boolean, 'T9: servings_scalable phải false';
  ASSERT v_res->'servings' = 'null'::jsonb, 'T9: servings phải NULL';
  ASSERT v_res->'base_servings' = 'null'::jsonb, 'T9: base_servings phải NULL';
  SELECT item INTO v_item FROM jsonb_array_elements(v_res->'items') item
  WHERE (item->>'recipe_ingredient_id')::uuid = v_ri_r2;
  ASSERT (v_item->>'required_qty_base')::numeric = 100, 'T9: lượng theo gốc 100, không scale';
  ASSERT v_item->>'availability' = 'AVAILABLE', 'T9: 300g >= 100g phải AVAILABLE';
  RAISE NOTICE 'T9 PASS';

  -- T6: recipe id ngẫu nhiên
  v_err := NULL;
  BEGIN
    PERFORM public.get_recipe_availability('f16a0000-0000-4000-8000-000000009999');
  EXCEPTION WHEN OTHERS THEN
    v_err := SQLERRM;
  END;
  ASSERT v_err = 'RECIPE_NOT_FOUND', 'T6: phải RAISE RECIPE_NOT_FOUND, nhận ' || COALESCE(v_err, '<none>');
  RAISE NOTICE 'T6 PASS';

  -- T7: servings 0 và 51
  v_err := NULL;
  BEGIN
    PERFORM public.get_recipe_availability(v_r1, 0);
  EXCEPTION WHEN OTHERS THEN
    v_err := SQLERRM;
  END;
  ASSERT v_err = 'INVALID_SERVINGS', 'T7: servings=0 phải INVALID_SERVINGS, nhận ' || COALESCE(v_err, '<none>');

  v_err := NULL;
  BEGIN
    PERFORM public.get_recipe_availability(v_r1, 51);
  EXCEPTION WHEN OTHERS THEN
    v_err := SQLERRM;
  END;
  ASSERT v_err = 'INVALID_SERVINGS', 'T7: servings=51 phải INVALID_SERVINGS, nhận ' || COALESCE(v_err, '<none>');
  RAISE NOTICE 'T7 PASS';

  -- T4: B không có active fridge
  PERFORM set_config('request.jwt.claim.sub', v_b::text, true);
  v_res := public.get_recipe_availability(v_r1);
  ASSERT v_res->>'fridge_status' = 'NO_ACTIVE_FRIDGE', 'T4: B phải NO_ACTIVE_FRIDGE';
  ASSERT v_res->'fridge_id' = 'null'::jsonb, 'T4: fridge_id phải NULL';
  ASSERT jsonb_array_length(v_res->'items') = 0, 'T4: items phải rỗng';
  ASSERT (v_res->'summary'->>'total')::int = 0, 'T4: summary.total phải 0';
  RAISE NOTICE 'T4 PASS';

  -- T5: B truyền tường minh p_fridge_id = T1
  v_err := NULL;
  BEGIN
    PERFORM public.get_recipe_availability(v_r1, NULL, v_t1);
  EXCEPTION WHEN OTHERS THEN
    v_err := SQLERRM;
  END;
  ASSERT v_err = 'FORBIDDEN', 'T5: B không phải member T1 phải FORBIDDEN, nhận ' || COALESCE(v_err, '<none>');
  RAISE NOTICE 'T5 PASS';

  -- T8: anon không có EXECUTE
  PERFORM set_config('role', 'anon', true);
  PERFORM set_config('request.jwt.claim.sub', '', true);
  v_err := NULL;
  BEGIN
    PERFORM public.get_recipe_availability(v_r1);
  EXCEPTION WHEN OTHERS THEN
    v_err := SQLERRM;
  END;
  ASSERT v_err LIKE 'permission denied%', 'T8: anon phải bị permission denied, nhận ' || COALESCE(v_err, '<none>');
  PERFORM set_config('role', 'none', true);
  RAISE NOTICE 'T8 PASS';
END;
$$;

-- T11: timezone không hợp lệ → fallback Asia/Ho_Chi_Minh, không lỗi
UPDATE public.user_settings
SET timezone = 'Mars/Olympus'
WHERE user_id = 'f16a0000-0000-4000-8000-0000000000a1';

DO $$
DECLARE
  v_res jsonb;
BEGIN
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', 'f16a0000-0000-4000-8000-0000000000a1', true);

  v_res := public.get_recipe_availability('f16a0000-0000-4000-8000-0000000000d1');
  ASSERT v_res->>'fridge_status' = 'OK', 'T11: RPC phải thành công với timezone không hợp lệ';
  ASSERT (v_res->>'evaluated_on')::date = (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date,
    'T11: evaluated_on phải theo Asia/Ho_Chi_Minh';
  PERFORM set_config('role', 'none', true);
  RAISE NOTICE 'T11 PASS';
END;
$$;

UPDATE public.user_settings
SET timezone = 'Asia/Ho_Chi_Minh'
WHERE user_id = 'f16a0000-0000-4000-8000-0000000000a1';

-- T10: A rời T1 nhưng active_fridge_id vẫn trỏ T1
DELETE FROM public.fridge_members
WHERE fridge_id = 'f16a0000-0000-4000-8000-0000000000f1'
  AND user_id = 'f16a0000-0000-4000-8000-0000000000a1';

DO $$
DECLARE
  v_res jsonb;
BEGIN
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', 'f16a0000-0000-4000-8000-0000000000a1', true);

  v_res := public.get_recipe_availability('f16a0000-0000-4000-8000-0000000000d1');
  ASSERT v_res->>'fridge_status' = 'NO_ACTIVE_FRIDGE', 'T10: A rời tủ phải NO_ACTIVE_FRIDGE';
  ASSERT v_res->'fridge_id' = 'null'::jsonb, 'T10: fridge_id phải NULL';
  ASSERT jsonb_array_length(v_res->'items') = 0, 'T10: items phải rỗng';
  PERFORM set_config('role', 'none', true);
  RAISE NOTICE 'T10 PASS';
END;
$$;

\echo [PASS] F16 get_recipe_availability T1-T11
ROLLBACK;
