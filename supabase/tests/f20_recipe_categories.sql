-- f20_recipe_categories.sql
-- FW-F20-A (SCRUM-13): kiểm chứng RLS/index cho màn Danh mục món ăn.
-- Chạy trên PostgreSQL 17 LOCAL sau 00_local_supabase_compat.sql và các migrations.
-- KHÔNG chạy lên Supabase production. Toàn bộ dữ liệu test bị ROLLBACK ở cuối file.

BEGIN;

INSERT INTO public.recipes (name, slug, category, method) VALUES
  ('F20 Gà chiên', 'f20-test-ga-chien', 'Thịt gà', 'Chiên'),
  ('F20 Gà nướng', 'f20-test-ga-nuong', 'Thịt gà', 'Nướng'),
  ('F20 Gà xào', 'f20-test-ga-xao', 'Thịt gà', 'Món xào'),
  ('F20 Mực hấp', 'f20-test-muc-hap', 'Mực/Bạch tuộc', 'Hấp/Tiềm'),
  ('F20 Bạch tuộc nướng', 'f20-test-bach-tuoc-nuong', 'Mực/Bạch tuộc', 'Nướng');

DO $$
DECLARE
  v_count integer;
  v_denied boolean := false;
BEGIN
  -- DB4: index phục vụ filter category + method
  ASSERT EXISTS (
    SELECT 1 FROM pg_indexes
    WHERE schemaname = 'public' AND tablename = 'recipes' AND indexname = 'idx_recipes_category_method'
  ), 'DB4: thiếu index idx_recipes_category_method';

  -- DB1: authenticated đọc được và gom nhóm đúng
  PERFORM set_config('role', 'authenticated', true);
  PERFORM set_config('request.jwt.claim.sub', 'f2000000-0000-4000-8000-0000000000aa', true);

  SELECT count(*) INTO v_count
  FROM public.recipes
  WHERE slug LIKE 'f20-test-%' AND category = 'Thịt gà';
  ASSERT v_count = 3, 'DB1: authenticated phải thấy 3 món Thịt gà của fixture';

  SELECT count(DISTINCT category) INTO v_count
  FROM public.recipes
  WHERE slug LIKE 'f20-test-%';
  ASSERT v_count = 2, 'DB1: fixture phải gom thành 2 danh mục';

  -- DB2: giá trị có dấu "/" lọc chính xác
  SELECT count(*) INTO v_count
  FROM public.recipes
  WHERE slug LIKE 'f20-test-%' AND category = 'Mực/Bạch tuộc' AND method = 'Nướng';
  ASSERT v_count = 1, 'DB2: lọc category + method có dấu / phải trả 1 dòng';

  -- DB3: anon không có quyền đọc catalog
  PERFORM set_config('role', 'anon', true);
  BEGIN
    PERFORM 1 FROM public.recipes LIMIT 1;
  EXCEPTION WHEN insufficient_privilege THEN
    v_denied := true;
  END;
  ASSERT v_denied, 'DB3: anon không được đọc public.recipes';

  PERFORM set_config('role', 'none', true); -- RESET ROLE
  RAISE NOTICE 'F20 recipe categories: DB1-DB4 PASS';
END;
$$;

ROLLBACK;
