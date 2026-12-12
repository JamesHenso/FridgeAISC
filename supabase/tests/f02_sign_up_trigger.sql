-- f02_sign_up_trigger.sql
-- FW-F02-A (SCRUM-11): kiểm chứng trigger private.handle_new_user() cho luồng đăng ký.
-- Chạy trên PostgreSQL 17 LOCAL sau 00_local_supabase_compat.sql và 4 migrations.
-- KHÔNG chạy lên Supabase production. Toàn bộ dữ liệu test bị ROLLBACK ở cuối file.

BEGIN;

DO $$
DECLARE
  v_db1 uuid := 'f0200000-0000-4000-8000-000000000001';
  v_db2 uuid := 'f0200000-0000-4000-8000-000000000002';
  v_db3 uuid := 'f0200000-0000-4000-8000-000000000003';
  v_db4 uuid := 'f0200000-0000-4000-8000-000000000004';
  v_db5 uuid := 'f0200000-0000-4000-8000-000000000005';
  v_fridge_id uuid;
  v_count integer;
  v_text text;
BEGIN
  INSERT INTO auth.users (id, email, raw_user_meta_data) VALUES
    (v_db1, 'f02-db1@example.com', '{"name":"Nguyễn Hoàng Nam","fridge_name":"Tủ nhà Nam"}'::jsonb),
    (v_db2, 'f02-db2@example.com', '{"name":"Trần Thị Hoa","fridge_name":"   "}'::jsonb),
    (v_db3, 'f02-db3@example.com', jsonb_build_object('name', 'Lê Văn Dài', 'fridge_name', repeat('a', 120))),
    (v_db4, 'f02-db4@example.com', '{"fridge_name":"Tủ không tên chủ"}'::jsonb),
    (v_db5, 'f02-db5@example.com', '{"full_name":"Tên Google","name":"Tên form","fridge_name":"Tủ 5"}'::jsonb);

  -- DB1: happy path -> profile, settings, 1 fridge OWNER, active_fridge_id
  SELECT name INTO v_text FROM public.profiles WHERE id = v_db1;
  ASSERT v_text = 'Nguyễn Hoàng Nam', 'DB1: profiles.name phải lấy từ metadata name';

  SELECT count(*) INTO v_count FROM public.user_settings WHERE user_id = v_db1;
  ASSERT v_count = 1, 'DB1: phải có đúng 1 user_settings';

  SELECT fm.fridge_id INTO v_fridge_id
  FROM public.fridge_members fm
  WHERE fm.user_id = v_db1 AND fm.role = 'OWNER';
  ASSERT v_fridge_id IS NOT NULL, 'DB1: phải có membership OWNER';

  SELECT count(*) INTO v_count FROM public.fridge_members WHERE user_id = v_db1;
  ASSERT v_count = 1, 'DB1: chỉ được tạo đúng 1 tủ';

  SELECT name INTO v_text FROM public.fridges WHERE id = v_fridge_id AND owner_id = v_db1;
  ASSERT v_text = 'Tủ nhà Nam', 'DB1: fridges.name/owner_id không đúng';

  ASSERT (SELECT active_fridge_id FROM public.user_settings WHERE user_id = v_db1) = v_fridge_id,
    'DB1: active_fridge_id phải trỏ tới tủ vừa tạo';

  -- DB2: fridge_name chỉ có khoảng trắng -> không tạo tủ
  SELECT count(*) INTO v_count FROM public.profiles WHERE id = v_db2;
  ASSERT v_count = 1, 'DB2: vẫn phải tạo profile';

  SELECT count(*) INTO v_count FROM public.fridge_members WHERE user_id = v_db2;
  ASSERT v_count = 0, 'DB2: không được tạo tủ khi fridge_name rỗng';

  ASSERT (SELECT active_fridge_id FROM public.user_settings WHERE user_id = v_db2) IS NULL,
    'DB2: active_fridge_id phải NULL';

  -- DB3: fridge_name 120 ký tự -> cắt còn 100
  SELECT f.name INTO v_text
  FROM public.fridges f
  JOIN public.fridge_members fm ON fm.fridge_id = f.id
  WHERE fm.user_id = v_db3;
  ASSERT char_length(v_text) = 100, 'DB3: tên tủ phải bị cắt còn 100 ký tự';

  -- DB4: không có name/full_name -> profiles.name = ''
  SELECT name INTO v_text FROM public.profiles WHERE id = v_db4;
  ASSERT v_text = '', 'DB4: profiles.name phải là chuỗi rỗng';

  -- DB5: full_name được ưu tiên hơn name
  SELECT name INTO v_text FROM public.profiles WHERE id = v_db5;
  ASSERT v_text = 'Tên Google', 'DB5: phải ưu tiên metadata full_name';

  RAISE NOTICE 'F02 sign-up trigger: DB1-DB5 PASS';
END;
$$;

ROLLBACK;
