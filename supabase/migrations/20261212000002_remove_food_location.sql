-- 20261212000002_remove_food_location.sql
-- Gỡ bỏ hoàn toàn việc quản lý vị trí lưu trữ (location: FRIDGE / FREEZER / PANTRY)
-- khỏi bảng foods, scan_items và các RPC add_manual_food, confirm_scan, update_food_details.

-- 1. Xóa constraint và cột location trên public.foods và public.scan_items
ALTER TABLE public.foods DROP CONSTRAINT IF EXISTS chk_foods_location;
ALTER TABLE public.foods DROP COLUMN IF EXISTS location;

ALTER TABLE public.scan_items DROP CONSTRAINT IF EXISTS chk_scan_items_location;
ALTER TABLE public.scan_items DROP COLUMN IF EXISTS location;

-- 2. Cập nhật public.add_manual_food (bỏ v_location và cột location khi INSERT)
CREATE OR REPLACE FUNCTION public.add_manual_food(
  p_fridge_id uuid,
  p_payload jsonb,
  p_idempotency_key text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_key text := NULLIF(btrim(p_idempotency_key), '');
  v_req_hash text;
  v_cached jsonb;
  v_name text;
  v_raw_name text;
  v_ing_id uuid;
  v_ing_base_unit text;
  v_ing_cat text;
  v_fallback_cat text;
  v_qty_display numeric(14,4);
  v_unit_display text;
  v_qty_base numeric(14,4) := NULL;
  v_base_unit text := NULL;
  v_conv_status text := 'UNKNOWN';
  v_conv record;
  v_expiry_date date;
  v_expiry_source text;
  v_purchased_at timestamptz;
  v_unit_price_vnd bigint;
  v_price_vnd bigint;
  v_food_id uuid;
  v_event_id uuid;
  v_result jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.has_fridge_role(p_fridge_id, ARRAY['OWNER', 'EDITOR']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;
  IF v_key IS NULL THEN
    RAISE EXCEPTION 'IDEMPOTENCY_KEY_REQUIRED';
  END IF;

  v_req_hash := private.compute_request_hash('add_manual_food', p_payload);
  v_cached := private.check_idempotency(p_fridge_id, 'add_manual_food', v_key, v_req_hash);
  IF v_cached IS NOT NULL THEN
    RETURN v_cached;
  END IF;

  v_name := btrim(COALESCE(p_payload->>'name', ''));
  v_raw_name := NULLIF(btrim(p_payload->>'raw_name'), '');
  v_ing_id := NULLIF(p_payload->>'ingredient_id', '')::uuid;
  v_qty_display := (p_payload->>'qty_display')::numeric(14,4);
  v_unit_display := btrim(COALESCE(p_payload->>'unit_display', ''));
  v_expiry_date := NULLIF(p_payload->>'expiry_date', '')::date;
  v_expiry_source := COALESCE(
    NULLIF(btrim(p_payload->>'expiry_source'), ''),
    CASE WHEN v_expiry_date IS NULL THEN 'NONE' ELSE 'USER_INPUT' END
  );
  v_purchased_at := COALESCE(NULLIF(p_payload->>'purchased_at', '')::timestamptz, now());
  v_unit_price_vnd := NULLIF(p_payload->>'unit_price_vnd', '')::bigint;
  v_price_vnd := NULLIF(p_payload->>'price_vnd', '')::bigint;

  IF v_name = '' OR v_unit_display = '' OR v_qty_display IS NULL OR v_qty_display <= 0 THEN
    RAISE EXCEPTION 'INVALID_FOOD_PAYLOAD';
  END IF;

  IF v_ing_id IS NOT NULL THEN
    SELECT i.base_unit, i.category
    INTO v_ing_base_unit, v_ing_cat
    FROM public.ingredients i
    WHERE i.id = v_ing_id;

    IF NOT FOUND THEN
      RAISE EXCEPTION 'INGREDIENT_NOT_FOUND';
    END IF;

    -- Prefer ingredient-specific rule, fallback to global rule; respect case for 'M' vs 'm'
    SELECT uc.factor, uc.conversion_status, uc.to_base_unit
    INTO v_conv
    FROM public.unit_conversions uc
    WHERE (uc.ingredient_id = v_ing_id OR uc.ingredient_id IS NULL)
      AND uc.to_base_unit = v_ing_base_unit
      AND (
        btrim(uc.from_unit) = v_unit_display
        OR (
          v_unit_display NOT IN ('M', 'm')
          AND btrim(uc.from_unit) NOT IN ('M', 'm')
          AND lower(btrim(uc.from_unit)) = lower(v_unit_display)
        )
      )
    ORDER BY (uc.ingredient_id IS NOT NULL) DESC, (btrim(uc.from_unit) = v_unit_display) DESC
    LIMIT 1;

    IF FOUND THEN
      v_qty_base := ROUND(v_qty_display * v_conv.factor, 4);
      v_base_unit := v_conv.to_base_unit;
      v_conv_status := v_conv.conversion_status;
    END IF;
  END IF;

  v_fallback_cat := COALESCE(
    NULLIF(btrim(p_payload->>'fallback_category'), ''),
    v_ing_cat,
    'Khác'
  );

  INSERT INTO public.foods (
    fridge_id,
    ingredient_id,
    name,
    raw_name,
    fallback_category,
    initial_qty_display,
    qty_display,
    unit_display,
    initial_qty_base,
    qty_base,
    base_unit,
    conversion_status,
    expiry_date,
    expiry_source,
    purchased_at,
    unit_price_vnd,
    price_vnd,
    settled_value_vnd,
    source_type,
    status,
    created_by
  )
  VALUES (
    p_fridge_id,
    v_ing_id,
    v_name,
    v_raw_name,
    v_fallback_cat,
    v_qty_display,
    v_qty_display,
    v_unit_display,
    v_qty_base,
    v_qty_base,
    v_base_unit,
    v_conv_status,
    v_expiry_date,
    v_expiry_source,
    v_purchased_at,
    v_unit_price_vnd,
    v_price_vnd,
    0,
    'MANUAL',
    'ACTIVE',
    v_uid
  )
  RETURNING id INTO v_food_id;

  INSERT INTO public.stock_events (
    fridge_id,
    food_id,
    event_type,
    delta_qty_display,
    unit_display,
    delta_qty_base,
    base_unit,
    delta_value_vnd,
    actor_id,
    reason,
    idempotency_key
  )
  VALUES (
    p_fridge_id,
    v_food_id,
    'PURCHASE',
    v_qty_display,
    v_unit_display,
    v_qty_base,
    v_base_unit,
    v_price_vnd,
    v_uid,
    'manual_add',
    v_key
  )
  RETURNING id INTO v_event_id;

  v_result := jsonb_build_object(
    'food_id', v_food_id,
    'stock_event_id', v_event_id,
    'conversion_status', v_conv_status,
    'qty_base', v_qty_base,
    'base_unit', v_base_unit
  );

  PERFORM private.save_idempotency(p_fridge_id, 'add_manual_food', v_key, v_req_hash, v_result);
  RETURN v_result;
END;
$$;

REVOKE ALL ON FUNCTION public.add_manual_food(uuid, jsonb, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.add_manual_food(uuid, jsonb, text) TO authenticated;

-- 3. Cập nhật public.confirm_scan (bỏ cột location và v_item.location khi INSERT)
CREATE OR REPLACE FUNCTION public.confirm_scan(
  p_scan_id uuid,
  p_idempotency_key text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_key text := NULLIF(btrim(p_idempotency_key), '');
  v_scan public.scans%ROWTYPE;
  v_req_hash text;
  v_cached jsonb;
  v_pending_cnt integer;
  v_item record;
  v_food_id uuid;
  v_created_food_ids uuid[] := ARRAY[]::uuid[];
  v_source_type text;
  v_result jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF v_key IS NULL THEN
    RAISE EXCEPTION 'IDEMPOTENCY_KEY_REQUIRED';
  END IF;

  SELECT * INTO v_scan
  FROM public.scans s
  WHERE s.id = p_scan_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'SCAN_NOT_FOUND';
  END IF;

  IF NOT private.has_fridge_role(v_scan.fridge_id, ARRAY['OWNER', 'EDITOR']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;

  v_req_hash := private.compute_request_hash(
    'confirm_scan',
    jsonb_build_object('scan_id', p_scan_id)
  );
  v_cached := private.check_idempotency(v_scan.fridge_id, 'confirm_scan', v_key, v_req_hash);
  IF v_cached IS NOT NULL THEN
    RETURN v_cached;
  END IF;

  IF v_scan.status = 'CONFIRMED' THEN
    RAISE EXCEPTION 'SCAN_ALREADY_CONFIRMED';
  END IF;

  IF v_scan.status <> 'NEEDS_REVIEW' THEN
    RAISE EXCEPTION 'SCAN_INVALID_STATUS';
  END IF;

  SELECT COUNT(*) INTO v_pending_cnt
  FROM public.scan_items si
  WHERE si.scan_id = p_scan_id
    AND si.review_status = 'PENDING';

  IF v_pending_cnt > 0 THEN
    RAISE EXCEPTION 'SCAN_HAS_PENDING_ITEMS';
  END IF;

  v_source_type := CASE
    WHEN v_scan.source_type = 'RECEIPT' THEN 'RECEIPT_OCR'
    ELSE 'LABEL_OCR'
  END;

  FOR v_item IN
    SELECT si.*, COALESCE(i.category, 'Khác') AS resolved_category
    FROM public.scan_items si
    LEFT JOIN public.ingredients i ON i.id = si.ingredient_id
    WHERE si.scan_id = p_scan_id
      AND si.review_status = 'APPROVED'
    ORDER BY si.line_number ASC
  LOOP
    IF v_item.qty_display IS NULL OR v_item.qty_display <= 0 OR NULLIF(btrim(v_item.unit_display), '') IS NULL THEN
      RAISE EXCEPTION 'INVALID_SCAN_ITEM_QUANTITY';
    END IF;

    INSERT INTO public.foods (
      fridge_id,
      ingredient_id,
      source_scan_item_id,
      name,
      raw_name,
      fallback_category,
      initial_qty_display,
      qty_display,
      unit_display,
      initial_qty_base,
      qty_base,
      base_unit,
      conversion_status,
      expiry_date,
      expiry_source,
      purchased_at,
      unit_price_vnd,
      price_vnd,
      settled_value_vnd,
      source_type,
      status,
      created_by
    )
    VALUES (
      v_scan.fridge_id,
      v_item.ingredient_id,
      v_item.id,
      v_item.name,
      v_item.raw_name,
      v_item.resolved_category,
      v_item.qty_display,
      v_item.qty_display,
      btrim(v_item.unit_display),
      v_item.qty_base,
      v_item.qty_base,
      v_item.base_unit,
      v_item.conversion_status,
      v_item.expiry_date,
      v_item.expiry_source,
      COALESCE(v_item.purchased_at, v_scan.created_at),
      v_item.unit_price_vnd,
      v_item.price_vnd,
      0,
      v_source_type,
      'ACTIVE',
      v_uid
    )
    RETURNING id INTO v_food_id;

    v_created_food_ids := array_append(v_created_food_ids, v_food_id);

    INSERT INTO public.stock_events (
      fridge_id,
      food_id,
      event_type,
      delta_qty_display,
      unit_display,
      delta_qty_base,
      base_unit,
      delta_value_vnd,
      actor_id,
      scan_item_id,
      reason
    )
    VALUES (
      v_scan.fridge_id,
      v_food_id,
      'PURCHASE',
      v_item.qty_display,
      btrim(v_item.unit_display),
      v_item.qty_base,
      v_item.base_unit,
      v_item.price_vnd,
      v_uid,
      v_item.id,
      'ocr_confirm'
    );
  END LOOP;

  UPDATE public.scans
  SET status = 'CONFIRMED',
      confirmed_by = v_uid,
      confirmed_at = now(),
      confirm_idempotency_key = v_key
  WHERE id = p_scan_id;

  v_result := jsonb_build_object(
    'scan_id', p_scan_id,
    'status', 'CONFIRMED',
    'created_count', COALESCE(array_length(v_created_food_ids, 1), 0),
    'created_food_ids', to_jsonb(v_created_food_ids)
  );

  PERFORM private.save_idempotency(v_scan.fridge_id, 'confirm_scan', v_key, v_req_hash, v_result);
  RETURN v_result;
END;
$$;

REVOKE ALL ON FUNCTION public.confirm_scan(uuid, text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.confirm_scan(uuid, text) TO authenticated;

-- 4. Cập nhật public.update_food_details (xóa overload cũ có p_location và tạo bản mới không có p_location)
DROP FUNCTION IF EXISTS public.update_food_details(uuid, text, text, date, boolean, text, uuid, boolean, text, bigint);

CREATE OR REPLACE FUNCTION public.update_food_details(
  p_food_id uuid,
  p_name text DEFAULT NULL,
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

REVOKE ALL ON FUNCTION public.update_food_details(uuid, text, date, boolean, text, uuid, boolean, text, bigint)
  FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.update_food_details(uuid, text, date, boolean, text, uuid, boolean, text, bigint)
  TO authenticated;
