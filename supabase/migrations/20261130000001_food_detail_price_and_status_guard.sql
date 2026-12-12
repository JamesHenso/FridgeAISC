-- 20261130000001_food_detail_price_and_status_guard.sql
-- FW-F23-B: chốt §9 Q1 + Q2 của docs/contracts/F23_FOOD_DETAIL_EDIT.md.
--   Q1: cho sửa giá lô (p_price_vnd) khi lô chưa bị dùng/bỏ phần nào (settled_value_vnd = 0),
--       ngược lại báo PRICE_LOCKED để giữ SUM(CONSUME + DISCARD) = price_vnd cho báo cáo.
--   Q2: chặn sửa metadata lô không còn ACTIVE (FOOD_NOT_ACTIVE), khớp mutate_food_stock.
-- Đổi chữ ký hàm nên phải DROP bản cũ trước, tránh 2 overload làm PostgREST không chọn được hàm.

DROP FUNCTION IF EXISTS public.update_food_details(uuid, text, text, date, boolean, text, uuid, boolean, text);

CREATE FUNCTION public.update_food_details(
  p_food_id uuid,
  p_name text DEFAULT NULL,
  p_location text DEFAULT NULL,
  p_expiry_date date DEFAULT NULL,
  p_clear_expiry boolean DEFAULT false,
  p_expiry_source text DEFAULT NULL,
  p_ingredient_id uuid DEFAULT NULL,
  p_clear_ingredient boolean DEFAULT false,
  p_fallback_category text DEFAULT NULL,
  p_price_vnd bigint DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_food public.foods%ROWTYPE;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  SELECT * INTO v_food
  FROM public.foods f
  WHERE f.id = p_food_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'FOOD_NOT_FOUND';
  END IF;

  IF NOT private.has_fridge_role(v_food.fridge_id, ARRAY['OWNER', 'EDITOR']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;

  IF v_food.status <> 'ACTIVE' THEN
    RAISE EXCEPTION 'FOOD_NOT_ACTIVE';
  END IF;

  IF p_price_vnd IS NOT NULL THEN
    IF p_price_vnd < 0 THEN
      RAISE EXCEPTION 'INVALID_PRICE';
    END IF;
    IF v_food.settled_value_vnd <> 0 THEN
      RAISE EXCEPTION 'PRICE_LOCKED';
    END IF;
  END IF;

  UPDATE public.foods f
  SET
    name = COALESCE(NULLIF(btrim(p_name), ''), f.name),
    location = COALESCE(NULLIF(btrim(p_location), ''), f.location),
    expiry_date = CASE WHEN p_clear_expiry THEN NULL ELSE COALESCE(p_expiry_date, f.expiry_date) END,
    expiry_source = CASE
      WHEN p_clear_expiry THEN 'NONE'
      ELSE COALESCE(NULLIF(btrim(p_expiry_source), ''), f.expiry_source)
    END,
    ingredient_id = CASE WHEN p_clear_ingredient THEN NULL ELSE COALESCE(p_ingredient_id, f.ingredient_id) END,
    fallback_category = COALESCE(NULLIF(btrim(p_fallback_category), ''), f.fallback_category),
    price_vnd = COALESCE(p_price_vnd, f.price_vnd)
  WHERE f.id = p_food_id
  RETURNING * INTO v_food;

  RETURN jsonb_build_object(
    'food_id', v_food.id,
    'name', v_food.name,
    'location', v_food.location,
    'expiry_date', v_food.expiry_date,
    'expiry_source', v_food.expiry_source,
    'ingredient_id', v_food.ingredient_id,
    'fallback_category', v_food.fallback_category,
    'price_vnd', v_food.price_vnd,
    'status', v_food.status,
    'qty_display', v_food.qty_display
  );
END;
$$;

REVOKE ALL ON FUNCTION public.update_food_details(uuid, text, text, date, boolean, text, uuid, boolean, text, bigint)
  FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.update_food_details(uuid, text, text, date, boolean, text, uuid, boolean, text, bigint)
  TO authenticated;
