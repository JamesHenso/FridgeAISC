-- f23_food_detail_checks.sql — FW-F23-B (contract §7.6 / §7.7)
-- Chạy trên Supabase SQL Editor SAU KHI đã áp dụng migration 20261130000001.
-- Phần 1 chỉ đọc. Phần 2 tạo dữ liệu thật cho tài khoản test qua RPC add_manual_food
-- (đóng vai người dùng bằng request.jwt.claims nên vẫn đi qua kiểm quyền, idempotency, ledger).

-- ===== Phần 1. Kiểm tra chữ ký RPC (chỉ đọc) =====
-- Mong đợi: update_food_details có p_price_vnd bigint ở cuối; chỉ có 1 overload.
SELECT p.proname, pg_get_function_identity_arguments(p.oid) AS args
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'public'
  AND p.proname IN ('update_food_details', 'mutate_food_stock')
ORDER BY p.proname;

-- ===== Phần 2. Tạo 4 lô test cho một tài khoản (ghi dữ liệu) =====
-- Đổi email bên dưới thành email tài khoản test (EDITOR/OWNER của tủ đang dùng), rồi chạy cả khối.
-- Khối chạy trong 1 transaction; lỗi ở bước nào thì không có gì được ghi.
BEGIN;
DO $$
DECLARE
  v_email text := 'doi-email-tai-khoan-test@example.com';
  v_uid uuid;
  v_fridge uuid;
  v_res jsonb;
  v_rice uuid;
BEGIN
  SELECT id INTO v_uid FROM auth.users WHERE lower(email) = lower(v_email);
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Không thấy tài khoản %', v_email;
  END IF;

  SELECT COALESCE(
    (SELECT s.active_fridge_id FROM public.user_settings s WHERE s.user_id = v_uid),
    (SELECT fm.fridge_id FROM public.fridge_members fm WHERE fm.user_id = v_uid AND fm.role IN ('OWNER', 'EDITOR') LIMIT 1)
  ) INTO v_fridge;
  IF v_fridge IS NULL THEN
    RAISE EXCEPTION 'Tài khoản chưa có tủ';
  END IF;

  -- Đóng vai người dùng để auth.uid() = v_uid trong các RPC.
  PERFORM set_config('request.jwt.claims', json_build_object('sub', v_uid, 'role', 'authenticated')::text, true);

  PERFORM public.add_manual_food(v_fridge, jsonb_build_object(
    'name', 'Sữa chua', 'qty_display', 4, 'unit_display', 'hộp',
    'expiry_date', (current_date + 2)::text, 'expiry_source', 'USER_INPUT', 'price_vnd', 45000
  ), 'f23-seed-yogurt-' || v_uid);

  PERFORM public.add_manual_food(v_fridge, jsonb_build_object(
    'name', 'Rau chân vịt', 'qty_display', 1, 'unit_display', 'bó',
    'expiry_date', (current_date - 1)::text, 'expiry_source', 'USER_INPUT'
  ), 'f23-seed-spinach-' || v_uid);

  v_res := public.add_manual_food(v_fridge, jsonb_build_object(
    'name', 'Gạo', 'qty_display', 5, 'unit_display', 'kg'
  ), 'f23-seed-rice-' || v_uid);
  v_rice := (v_res->>'food_id')::uuid;

  PERFORM public.add_manual_food(v_fridge, jsonb_build_object(
    'name', 'Thịt bò', 'qty_display', 0.5, 'unit_display', 'kg',
    'expiry_date', (current_date + 20)::text, 'expiry_source', 'LABEL', 'price_vnd', 120000
  ), 'f23-seed-beef-' || v_uid);

  -- Lịch sử mẫu cho lô Gạo: đã dùng 2.5 kg.
  IF v_rice IS NOT NULL THEN
    PERFORM public.mutate_food_stock(v_rice, 'CONSUME', 2.5, NULL, 'f23-seed-rice-consume-' || v_uid);
  END IF;

  RAISE NOTICE 'Đã tạo lô test trong tủ %', v_fridge;
END;
$$;
COMMIT;

-- ===== Phần 3. Xem lại lô vừa tạo (chỉ đọc) =====
SELECT f.name, f.qty_display, f.unit_display, f.expiry_date, f.price_vnd, f.settled_value_vnd, f.status
FROM public.foods f
WHERE f.name IN ('Sữa chua', 'Rau chân vịt', 'Gạo', 'Thịt bò')
ORDER BY f.created_at DESC
LIMIT 20;
