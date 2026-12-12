-- FW-Q2-03 — Kiểm tra chất lượng dataset công thức (CHỈ ĐỌC).
--
-- An toàn để chạy trên Supabase production: chỉ có SELECT, không ghi/sửa/xóa gì.
-- Cách chạy: Supabase Dashboard → SQL Editor → dán từng truy vấn (1 và 2) → Run.
--   - Truy vấn 1 trả 1 bảng (section, metric, value): toàn bộ số liệu cho evidence.
--   - Truy vấn 2 trả danh sách id + image_url để kiểm tra link ảnh (Download CSV).
-- Tài liệu: docs/RECIPE_DATASET.md

-- =====================================================================
-- Truy vấn 1: số liệu tổng hợp
-- =====================================================================
WITH
r AS (SELECT * FROM public.recipes),
d AS (SELECT * FROM public.recipe_details),
ri AS (SELECT * FROM public.recipe_ingredients),
i AS (SELECT * FROM public.ingredients),
ri_per_recipe AS (
  SELECT r.id, count(ri.id) AS n
  FROM r LEFT JOIN ri ON ri.recipe_id = r.id
  GROUP BY r.id
),
img_host AS (
  SELECT substring(image_url FROM '^https?://([^/]+)') AS host, count(*) AS n
  FROM r
  WHERE image_url IS NOT NULL
  GROUP BY 1
)
SELECT section, metric, value FROM (
  VALUES
    -- 1. Công thức
    (1, '1 recipes', 'Tổng số món', (SELECT count(*) FROM r)::text),
    (2, '1 recipes', 'Số category khác nhau', (SELECT count(DISTINCT btrim(category)) FROM r)::text),
    (3, '1 recipes', 'Số method khác nhau', (SELECT count(DISTINCT btrim(method)) FROM r)::text),
    (4, '1 recipes', 'Số cặp (category, method)', (SELECT count(DISTINCT (btrim(category), btrim(method))) FROM r)::text),
    (5, '1 recipes', 'Món thiếu image_url', (SELECT count(*) FROM r WHERE image_url IS NULL OR btrim(image_url) = '')::text),
    (6, '1 recipes', 'Món thiếu mô tả', (SELECT count(*) FROM r WHERE description IS NULL OR btrim(description) = '')::text),
    (7, '1 recipes', 'Món có video', (SELECT count(*) FROM r WHERE video_id IS NOT NULL)::text),
    (8, '1 recipes', 'category/method có khoảng trắng thừa',
      (SELECT count(*) FROM r WHERE category <> btrim(category) OR method <> btrim(method))::text),
    (9, '1 recipes', 'Tên món trùng (không phân biệt hoa thường)',
      (SELECT count(*) FROM (
         SELECT lower(btrim(name)) FROM r GROUP BY 1 HAVING count(*) > 1) x)::text),

    -- 2. Chi tiết công thức (1:1)
    (10, '2 recipe_details', 'Tổng số dòng', (SELECT count(*) FROM d)::text),
    (11, '2 recipe_details', 'Món thiếu recipe_details',
      (SELECT count(*) FROM r WHERE NOT EXISTS (SELECT 1 FROM d WHERE d.recipe_id = r.id))::text),
    (12, '2 recipe_details', 'instructions rỗng', (SELECT count(*) FROM d WHERE jsonb_array_length(instructions) = 0)::text),
    (13, '2 recipe_details', 'Số bước trung bình',
      (SELECT round(avg(jsonb_array_length(instructions)), 1) FROM d)::text),
    (14, '2 recipe_details', 'preparation rỗng', (SELECT count(*) FROM d WHERE btrim(preparation) = '')::text),
    (15, '2 recipe_details', 'Thiếu servings', (SELECT count(*) FROM d WHERE servings IS NULL)::text),
    (16, '2 recipe_details', 'Thiếu time_minutes', (SELECT count(*) FROM d WHERE time_minutes IS NULL)::text),
    (17, '2 recipe_details', 'Độ khó (Dễ / Trung bình / Khó)',
      (SELECT count(*) FILTER (WHERE difficulty = 'Dễ') || ' / '
           || count(*) FILTER (WHERE difficulty = 'Trung bình') || ' / '
           || count(*) FILTER (WHERE difficulty = 'Khó') FROM d)),

    -- 3. Nguyên liệu của công thức
    (18, '3 recipe_ingredients', 'Tổng số dòng', (SELECT count(*) FROM ri)::text),
    (19, '3 recipe_ingredients', 'Món không có nguyên liệu', (SELECT count(*) FROM ri_per_recipe WHERE n = 0)::text),
    (20, '3 recipe_ingredients', 'Nguyên liệu / món (min / trung bình / max)',
      (SELECT min(n) || ' / ' || round(avg(n), 1) || ' / ' || max(n) FROM ri_per_recipe)),
    (21, '3 recipe_ingredients', 'conversion_status (EXACT / ESTIMATED / UNKNOWN)',
      (SELECT count(*) FILTER (WHERE conversion_status = 'EXACT') || ' / '
           || count(*) FILTER (WHERE conversion_status = 'ESTIMATED') || ' / '
           || count(*) FILTER (WHERE conversion_status = 'UNKNOWN') FROM ri)),
    (22, '3 recipe_ingredients', 'Định lượng "tùy ý" (is_estimate)', (SELECT count(*) FROM ri WHERE is_estimate)::text),
    (23, '3 recipe_ingredients', 'Không có định lượng nào (quantity_text & quantity_num NULL)',
      (SELECT count(*) FROM ri WHERE quantity_text IS NULL AND quantity_num IS NULL)::text),
    (24, '3 recipe_ingredients', 'Trỏ tới ingredient đã tắt (is_active = false)',
      (SELECT count(*) FROM ri JOIN i ON i.id = ri.ingredient_id WHERE NOT i.is_active)::text),

    -- 4. Catalog nguyên liệu
    (25, '4 ingredients', 'Tổng số nguyên liệu', (SELECT count(*) FROM i)::text),
    (26, '4 ingredients', 'Đang active', (SELECT count(*) FROM i WHERE is_active)::text),
    (27, '4 ingredients', 'Số category nguyên liệu', (SELECT count(DISTINCT category) FROM i)::text),
    (28, '4 ingredients', 'Không món nào dùng',
      (SELECT count(*) FROM i WHERE NOT EXISTS (SELECT 1 FROM ri WHERE ri.ingredient_id = i.id))::text),
    (29, '4 ingredients', 'Thiếu image_url', (SELECT count(*) FROM i WHERE image_url IS NULL OR btrim(image_url) = '')::text),
    (30, '4 ingredients', 'base_unit (g / ml / pcs)',
      (SELECT count(*) FILTER (WHERE base_unit = 'g') || ' / '
           || count(*) FILTER (WHERE base_unit = 'ml') || ' / '
           || count(*) FILTER (WHERE base_unit = 'pcs') FROM i)),
    (31, '4 ingredients', 'Alias (ingredient_aliases)', (SELECT count(*) FROM public.ingredient_aliases)::text),
    (32, '4 ingredients', 'Quy đổi đơn vị (unit_conversions)', (SELECT count(*) FROM public.unit_conversions)::text),

    -- 5. Ảnh & tái sử dụng
    (33, '5 media', 'Số host ảnh công thức khác nhau', (SELECT count(*) FROM img_host)::text),
    (34, '5 media', 'Host ảnh nhiều nhất',
      (SELECT host || ' (' || n || ' món)' FROM img_host ORDER BY n DESC LIMIT 1)),
    (35, '5 media', 'Ảnh không phải https',
      (SELECT count(*) FROM r WHERE image_url IS NOT NULL AND image_url NOT LIKE 'https://%')::text),
    (36, '5 reuse', 'Lượt yêu thích (favorites)', (SELECT count(*) FROM public.favorites)::text),
    (37, '5 reuse', 'Món được ít nhất 1 người yêu thích', (SELECT count(DISTINCT recipe_id) FROM public.favorites)::text)
) AS t(ord, section, metric, value)
ORDER BY ord;

-- =====================================================================
-- Truy vấn 2: danh sách ảnh để kiểm tra link (Download CSV)
-- =====================================================================
SELECT id, name, image_url
FROM public.recipes
ORDER BY name;
