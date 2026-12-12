-- 20261118000004_atomic_rpcs.sql
-- Phase 3: 14 atomic & idempotent RPCs + internal idempotency helpers.

-- ============================================================================
-- 1. Private Idempotency Helpers
-- ============================================================================

CREATE OR REPLACE FUNCTION private.compute_request_hash(p_op text, p_payload jsonb)
RETURNS text
LANGUAGE sql
IMMUTABLE
SET search_path = ''
AS $$
  SELECT encode(
    extensions.digest(
      convert_to(COALESCE(p_op, '') || ':' || COALESCE(p_payload::text, 'null'), 'UTF8'),
      'sha256'
    ),
    'hex'
  );
$$;

CREATE OR REPLACE FUNCTION private.check_idempotency(
  p_scope_id uuid,
  p_operation text,
  p_idempotency_key text,
  p_request_hash text
)
RETURNS jsonb
LANGUAGE plpgsql
SET search_path = ''
AS $$
DECLARE
  v_existing private.idempotency_records%ROWTYPE;
BEGIN
  -- Serialize concurrent retries holding the same scope + operation + key
  PERFORM pg_advisory_xact_lock(
    hashtext(p_scope_id::text || ':' || p_operation || ':' || p_idempotency_key)
  );

  SELECT *
  INTO v_existing
  FROM private.idempotency_records ir
  WHERE ir.scope_id = p_scope_id
    AND ir.operation = p_operation
    AND ir.idempotency_key = p_idempotency_key;

  IF FOUND THEN
    IF v_existing.request_hash <> p_request_hash THEN
      RAISE EXCEPTION 'IDEMPOTENCY_KEY_CONFLICT';
    END IF;
    RETURN v_existing.response_payload;
  END IF;

  RETURN NULL;
END;
$$;

CREATE OR REPLACE FUNCTION private.save_idempotency(
  p_scope_id uuid,
  p_operation text,
  p_idempotency_key text,
  p_request_hash text,
  p_response_payload jsonb
)
RETURNS void
LANGUAGE sql
SET search_path = ''
AS $$
  INSERT INTO private.idempotency_records (
    scope_id,
    operation,
    idempotency_key,
    request_hash,
    response_payload
  )
  VALUES (
    p_scope_id,
    p_operation,
    p_idempotency_key,
    p_request_hash,
    p_response_payload
  )
  ON CONFLICT (scope_id, operation, idempotency_key) DO NOTHING;
$$;

REVOKE ALL ON FUNCTION private.compute_request_hash(text, jsonb) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION private.check_idempotency(uuid, text, text, text) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION private.save_idempotency(uuid, text, text, text, jsonb) FROM PUBLIC, anon, authenticated;

-- ============================================================================
-- 2. Fridge & Family Management RPCs
-- ============================================================================

CREATE OR REPLACE FUNCTION public.create_fridge(
  p_name text,
  p_idempotency_key text DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_clean_name text;
  v_key text := NULLIF(btrim(p_idempotency_key), '');
  v_req_hash text;
  v_cached jsonb;
  v_fridge_id uuid;
  v_result jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  v_clean_name := btrim(COALESCE(p_name, ''));
  IF char_length(v_clean_name) < 1 OR char_length(v_clean_name) > 100 THEN
    RAISE EXCEPTION 'INVALID_FRIDGE_NAME';
  END IF;

  IF v_key IS NOT NULL THEN
    v_req_hash := private.compute_request_hash(
      'create_fridge',
      jsonb_build_object('name', v_clean_name)
    );
    v_cached := private.check_idempotency(v_uid, 'create_fridge', v_key, v_req_hash);
    IF v_cached IS NOT NULL THEN
      RETURN v_cached;
    END IF;
  END IF;

  INSERT INTO public.fridges (owner_id, name)
  VALUES (v_uid, v_clean_name)
  RETURNING id INTO v_fridge_id;

  INSERT INTO public.fridge_members (fridge_id, user_id, role, invited_by)
  VALUES (v_fridge_id, v_uid, 'OWNER', v_uid);

  UPDATE public.user_settings
  SET active_fridge_id = v_fridge_id
  WHERE user_id = v_uid
    AND active_fridge_id IS NULL;

  v_result := jsonb_build_object(
    'fridge_id', v_fridge_id,
    'name', v_clean_name,
    'role', 'OWNER'
  );

  IF v_key IS NOT NULL THEN
    PERFORM private.save_idempotency(v_uid, 'create_fridge', v_key, v_req_hash, v_result);
  END IF;

  RETURN v_result;
END;
$$;

CREATE OR REPLACE FUNCTION public.ensure_default_fridge()
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_existing_fridge_id uuid;
  v_profile_name text;
  v_default_name text;
  v_fridge_id uuid;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  PERFORM pg_advisory_xact_lock(hashtext('ensure_default_fridge:' || v_uid::text));

  SELECT fm.fridge_id
  INTO v_existing_fridge_id
  FROM public.fridge_members fm
  WHERE fm.user_id = v_uid
  ORDER BY fm.joined_at ASC
  LIMIT 1;

  IF v_existing_fridge_id IS NOT NULL THEN
    UPDATE public.user_settings
    SET active_fridge_id = v_existing_fridge_id
    WHERE user_id = v_uid
      AND active_fridge_id IS NULL;

    RETURN jsonb_build_object(
      'created', false,
      'fridge_id', v_existing_fridge_id
    );
  END IF;

  SELECT p.name INTO v_profile_name FROM public.profiles p WHERE p.id = v_uid;
  v_default_name := left(
    'Tủ lạnh của ' || COALESCE(NULLIF(btrim(v_profile_name), ''), 'bạn'),
    100
  );

  INSERT INTO public.fridges (owner_id, name)
  VALUES (v_uid, v_default_name)
  RETURNING id INTO v_fridge_id;

  INSERT INTO public.fridge_members (fridge_id, user_id, role, invited_by)
  VALUES (v_fridge_id, v_uid, 'OWNER', v_uid);

  UPDATE public.user_settings
  SET active_fridge_id = v_fridge_id
  WHERE user_id = v_uid;

  RETURN jsonb_build_object(
    'created', true,
    'fridge_id', v_fridge_id,
    'name', v_default_name
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.rotate_fridge_invite_code(
  p_fridge_id uuid,
  p_ttl_days integer DEFAULT 7
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_alphabet constant text := 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
  v_bytes bytea;
  v_code text;
  v_expires_at timestamptz;
  v_rotated_at timestamptz := now();
  i integer;
  attempt integer;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.has_fridge_role(p_fridge_id, ARRAY['OWNER']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;
  IF p_ttl_days IS NULL OR p_ttl_days < 1 OR p_ttl_days > 30 THEN
    RAISE EXCEPTION 'INVALID_TTL_DAYS';
  END IF;

  v_expires_at := v_rotated_at + make_interval(days => p_ttl_days);

  FOR attempt IN 1..5 LOOP
    v_bytes := extensions.gen_random_bytes(8);
    v_code := '';
    FOR i IN 0..7 LOOP
      v_code := v_code || substr(v_alphabet, (get_byte(v_bytes, i) % length(v_alphabet)) + 1, 1);
    END LOOP;

    BEGIN
      UPDATE public.fridges
      SET invite_code = v_code,
          invite_code_expires_at = v_expires_at,
          invite_code_rotated_at = v_rotated_at
      WHERE id = p_fridge_id;

      IF NOT FOUND THEN
        RAISE EXCEPTION 'FRIDGE_NOT_FOUND';
      END IF;

      RETURN jsonb_build_object(
        'fridge_id', p_fridge_id,
        'invite_code', v_code,
        'expires_at', v_expires_at,
        'rotated_at', v_rotated_at
      );
    EXCEPTION
      WHEN unique_violation THEN
        NULL;
    END;
  END LOOP;

  RAISE EXCEPTION 'INVITE_CODE_GENERATION_FAILED';
END;
$$;

CREATE OR REPLACE FUNCTION public.get_fridge_invite_code(p_fridge_id uuid)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
STABLE
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_row record;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.has_fridge_role(p_fridge_id, ARRAY['OWNER']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;

  SELECT f.id, f.invite_code, f.invite_code_expires_at, f.invite_code_rotated_at
  INTO v_row
  FROM public.fridges f
  WHERE f.id = p_fridge_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'FRIDGE_NOT_FOUND';
  END IF;

  IF v_row.invite_code IS NULL OR v_row.invite_code_expires_at <= now() THEN
    RETURN jsonb_build_object(
      'fridge_id', p_fridge_id,
      'invite_code', NULL,
      'expires_at', v_row.invite_code_expires_at,
      'rotated_at', v_row.invite_code_rotated_at,
      'is_expired', true
    );
  END IF;

  RETURN jsonb_build_object(
    'fridge_id', p_fridge_id,
    'invite_code', v_row.invite_code,
    'expires_at', v_row.invite_code_expires_at,
    'rotated_at', v_row.invite_code_rotated_at,
    'is_expired', false
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.join_fridge_by_invite_code(p_code text)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_fail_count integer;
  v_code text := upper(btrim(COALESCE(p_code, '')));
  v_fridge record;
  v_existing_role text;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  -- Serialize attempts per user to keep rate limit accurate
  PERFORM pg_advisory_xact_lock(hashtext('join_fridge:' || v_uid::text));

  SELECT COUNT(*)
  INTO v_fail_count
  FROM private.invite_join_attempts a
  WHERE a.user_id = v_uid
    AND a.success = false
    AND a.attempted_at >= now() - interval '15 minutes';

  IF v_fail_count >= 5 THEN
    -- Return controlled JSON payload (not RAISE EXCEPTION) so prior attempt logs remain committed
    RETURN jsonb_build_object(
      'status', 'RATE_LIMITED',
      'retry_after_minutes', 15
    );
  END IF;

  IF v_code = '' THEN
    INSERT INTO private.invite_join_attempts (user_id, success) VALUES (v_uid, false);
    RETURN jsonb_build_object('status', 'INVALID_OR_EXPIRED');
  END IF;

  SELECT f.id, f.name, f.invite_code_expires_at
  INTO v_fridge
  FROM public.fridges f
  WHERE f.invite_code IS NOT NULL
    AND upper(btrim(f.invite_code)) = v_code
  FOR UPDATE;

  IF NOT FOUND OR v_fridge.invite_code_expires_at <= now() THEN
    INSERT INTO private.invite_join_attempts (user_id, success) VALUES (v_uid, false);
    RETURN jsonb_build_object('status', 'INVALID_OR_EXPIRED');
  END IF;

  SELECT fm.role
  INTO v_existing_role
  FROM public.fridge_members fm
  WHERE fm.fridge_id = v_fridge.id
    AND fm.user_id = v_uid;

  IF FOUND THEN
    INSERT INTO private.invite_join_attempts (user_id, success) VALUES (v_uid, true);
    RETURN jsonb_build_object(
      'status', 'ALREADY_MEMBER',
      'fridge_id', v_fridge.id,
      'name', v_fridge.name,
      'role', v_existing_role
    );
  END IF;

  INSERT INTO public.fridge_members (fridge_id, user_id, role)
  VALUES (v_fridge.id, v_uid, 'EDITOR');

  UPDATE public.user_settings
  SET active_fridge_id = v_fridge.id
  WHERE user_id = v_uid
    AND active_fridge_id IS NULL;

  INSERT INTO private.invite_join_attempts (user_id, success) VALUES (v_uid, true);

  RETURN jsonb_build_object(
    'status', 'JOINED',
    'fridge_id', v_fridge.id,
    'name', v_fridge.name,
    'role', 'EDITOR'
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.get_fridge_members(p_fridge_id uuid)
RETURNS TABLE (
  user_id uuid,
  name text,
  avatar_url text,
  role text,
  joined_at timestamptz
)
LANGUAGE plpgsql
SECURITY DEFINER
STABLE
SET search_path = ''
AS $$
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.is_fridge_member(p_fridge_id) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;

  RETURN QUERY
  SELECT fm.user_id, p.name, p.avatar_url, fm.role, fm.joined_at
  FROM public.fridge_members fm
  JOIN public.profiles p ON p.id = fm.user_id
  WHERE fm.fridge_id = p_fridge_id
  ORDER BY
    CASE fm.role WHEN 'OWNER' THEN 1 WHEN 'EDITOR' THEN 2 ELSE 3 END,
    fm.joined_at ASC;
END;
$$;

CREATE OR REPLACE FUNCTION public.update_fridge_member_role(
  p_fridge_id uuid,
  p_target_user_id uuid,
  p_new_role text
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
  IF auth.uid() IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.has_fridge_role(p_fridge_id, ARRAY['OWNER']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;
  IF p_new_role NOT IN ('OWNER', 'EDITOR', 'VIEWER') THEN
    RAISE EXCEPTION 'INVALID_ROLE';
  END IF;

  UPDATE public.fridge_members
  SET role = p_new_role
  WHERE fridge_id = p_fridge_id
    AND user_id = p_target_user_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'MEMBER_NOT_FOUND';
  END IF;

  RETURN jsonb_build_object(
    'fridge_id', p_fridge_id,
    'user_id', p_target_user_id,
    'role', p_new_role
  );
END;
$$;

CREATE OR REPLACE FUNCTION public.remove_or_leave_fridge(
  p_fridge_id uuid,
  p_target_user_id uuid
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_next_fridge uuid;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  IF NOT (
    (v_uid = p_target_user_id AND private.is_fridge_member(p_fridge_id))
    OR private.has_fridge_role(p_fridge_id, ARRAY['OWNER'])
  ) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;

  DELETE FROM public.fridge_members
  WHERE fridge_id = p_fridge_id
    AND user_id = p_target_user_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'MEMBER_NOT_FOUND';
  END IF;

  SELECT fm.fridge_id
  INTO v_next_fridge
  FROM public.fridge_members fm
  WHERE fm.user_id = p_target_user_id
  ORDER BY fm.joined_at ASC
  LIMIT 1;

  UPDATE public.user_settings
  SET active_fridge_id = v_next_fridge
  WHERE user_id = p_target_user_id
    AND active_fridge_id = p_fridge_id;

  RETURN jsonb_build_object(
    'removed', true,
    'fridge_id', p_fridge_id,
    'user_id', p_target_user_id
  );
END;
$$;

-- ============================================================================
-- 3. Inventory, OCR & Stock Ledger RPCs
-- ============================================================================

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
  v_location text;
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
  v_location := COALESCE(NULLIF(btrim(p_payload->>'location'), ''), 'FRIDGE');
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
    location,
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
    v_location,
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

CREATE OR REPLACE FUNCTION public.update_food_details(
  p_food_id uuid,
  p_name text DEFAULT NULL,
  p_location text DEFAULT NULL,
  p_expiry_date date DEFAULT NULL,
  p_clear_expiry boolean DEFAULT false,
  p_expiry_source text DEFAULT NULL,
  p_ingredient_id uuid DEFAULT NULL,
  p_clear_ingredient boolean DEFAULT false,
  p_fallback_category text DEFAULT NULL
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
    fallback_category = COALESCE(NULLIF(btrim(p_fallback_category), ''), f.fallback_category)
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
    'status', v_food.status,
    'qty_display', v_food.qty_display
  );
END;
$$;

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
      location,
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
      v_item.location,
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

CREATE OR REPLACE FUNCTION public.confirm_cooking(
  p_fridge_id uuid,
  p_recipe_id uuid,
  p_servings integer,
  p_items jsonb,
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
  v_candidate_ids uuid[];
  v_session_id uuid;
  v_elem jsonb;
  v_food_id uuid;
  v_req_qty_display numeric(14,4);
  v_ing_id uuid;
  v_need_base numeric(14,4);
  v_req_base_unit text;
  v_avail_base numeric(14,4);
  v_lot public.foods%ROWTYPE;
  v_take_base numeric(14,4);
  v_new_qty_base numeric(14,4);
  v_deduct_display numeric(14,4);
  v_new_qty_display numeric(14,4);
  v_new_status text;
  v_remaining_vnd bigint;
  v_delta_vnd bigint;
  v_deducted_lots jsonb := '[]'::jsonb;
  v_result jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.has_fridge_role(p_fridge_id, ARRAY['OWNER', 'EDITOR']) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;
  IF p_servings IS NULL OR p_servings <= 0 THEN
    RAISE EXCEPTION 'INVALID_SERVINGS';
  END IF;
  IF p_items IS NULL OR jsonb_typeof(p_items) <> 'array' OR jsonb_array_length(p_items) = 0 THEN
    RAISE EXCEPTION 'INVALID_COOKING_ITEMS';
  END IF;
  IF v_key IS NULL THEN
    RAISE EXCEPTION 'IDEMPOTENCY_KEY_REQUIRED';
  END IF;

  v_req_hash := private.compute_request_hash(
    'confirm_cooking',
    jsonb_build_object(
      'fridge_id', p_fridge_id,
      'recipe_id', p_recipe_id,
      'servings', p_servings,
      'items', p_items
    )
  );
  v_cached := private.check_idempotency(p_fridge_id, 'confirm_cooking', v_key, v_req_hash);
  IF v_cached IS NOT NULL THEN
    RETURN v_cached;
  END IF;

  -- Gather all candidate ACTIVE lots referenced by food_id or ingredient_id
  SELECT COALESCE(array_agg(DISTINCT f.id), ARRAY[]::uuid[])
  INTO v_candidate_ids
  FROM public.foods f
  WHERE f.fridge_id = p_fridge_id
    AND f.status = 'ACTIVE'
    AND (
      f.id IN (
        SELECT NULLIF(e->>'food_id', '')::uuid
        FROM jsonb_array_elements(p_items) e
        WHERE NULLIF(e->>'food_id', '') IS NOT NULL
      )
      OR EXISTS (
        SELECT 1
        FROM jsonb_array_elements(p_items) e
        WHERE NULLIF(e->>'ingredient_id', '') IS NOT NULL
          AND f.ingredient_id = (e->>'ingredient_id')::uuid
          AND f.base_unit = (e->>'base_unit')
      )
    );

  -- Lock candidate lots in deterministic id ASC order to prevent deadlocks across concurrent sessions
  IF array_length(v_candidate_ids, 1) > 0 THEN
    PERFORM 1
    FROM public.foods f
    WHERE f.id = ANY(v_candidate_ids)
    ORDER BY f.id ASC
    FOR UPDATE;
  END IF;

  INSERT INTO public.cooking_sessions (fridge_id, recipe_id, actor_id, servings, idempotency_key)
  VALUES (p_fridge_id, p_recipe_id, v_uid, p_servings, v_key)
  RETURNING id INTO v_session_id;

  FOR v_elem IN SELECT * FROM jsonb_array_elements(p_items) LOOP
    v_food_id := NULLIF(v_elem->>'food_id', '')::uuid;

    IF v_food_id IS NOT NULL THEN
      -- Mode A: Explicit lot deduction (supports UNKNOWN unit lots)
      v_req_qty_display := (v_elem->>'qty_display')::numeric(14,4);
      IF v_req_qty_display IS NULL OR v_req_qty_display <= 0 THEN
        RAISE EXCEPTION 'INVALID_COOKING_ITEM_QTY';
      END IF;

      SELECT * INTO v_lot
      FROM public.foods f
      WHERE f.id = v_food_id
        AND f.fridge_id = p_fridge_id
        AND f.status = 'ACTIVE';

      IF NOT FOUND OR v_lot.qty_display < v_req_qty_display THEN
        RAISE EXCEPTION 'INSUFFICIENT_STOCK';
      END IF;

      v_new_qty_display := v_lot.qty_display - v_req_qty_display;
      v_remaining_vnd := CASE
        WHEN v_lot.price_vnd IS NULL THEN NULL
        ELSE GREATEST(0, v_lot.price_vnd - v_lot.settled_value_vnd)
      END;

      IF v_new_qty_display = 0 THEN
        v_new_status := 'CONSUMED';
        v_take_base := v_lot.qty_base;
        v_new_qty_base := CASE WHEN v_lot.qty_base IS NULL THEN NULL ELSE 0 END;
        v_delta_vnd := v_remaining_vnd;
      ELSE
        v_new_status := 'ACTIVE';
        IF v_lot.qty_base IS NOT NULL THEN
          v_take_base := ROUND(v_lot.qty_base * (v_req_qty_display / v_lot.qty_display), 4);
          IF v_take_base >= v_lot.qty_base THEN
            IF v_lot.qty_base > 0.0001 THEN
              v_take_base := v_lot.qty_base - 0.0001;
            ELSE
              v_take_base := v_lot.qty_base;
            END IF;
          ELSIF v_take_base <= 0 THEN
            v_take_base := LEAST(v_lot.qty_base, 0.0001);
          END IF;
          v_new_qty_base := v_lot.qty_base - v_take_base;
          IF v_new_qty_base = 0 THEN
            v_new_qty_display := 0;
            v_req_qty_display := v_lot.qty_display;
            v_new_status := 'CONSUMED';
          END IF;
        ELSE
          v_take_base := NULL;
          v_new_qty_base := NULL;
        END IF;

        v_delta_vnd := CASE
          WHEN v_remaining_vnd IS NULL THEN NULL
          WHEN v_new_status = 'CONSUMED' THEN v_remaining_vnd
          ELSE LEAST(v_remaining_vnd, ROUND(v_remaining_vnd * (v_req_qty_display / v_lot.qty_display))::bigint)
        END;
      END IF;

      UPDATE public.foods
      SET qty_display = v_new_qty_display,
          qty_base = v_new_qty_base,
          status = v_new_status,
          settled_value_vnd = settled_value_vnd + COALESCE(v_delta_vnd, 0)
      WHERE id = v_lot.id;

      INSERT INTO public.stock_events (
        fridge_id, food_id, event_type,
        delta_qty_display, unit_display,
        delta_qty_base, base_unit,
        delta_value_vnd, actor_id, cooking_session_id, reason
      )
      VALUES (
        p_fridge_id, v_lot.id, 'CONSUME',
        -v_req_qty_display, v_lot.unit_display,
        CASE WHEN v_take_base IS NULL THEN NULL ELSE -v_take_base END, v_lot.base_unit,
        v_delta_vnd, v_uid, v_session_id, 'cooking'
      );

      v_deducted_lots := v_deducted_lots || jsonb_build_array(
        jsonb_build_object(
          'food_id', v_lot.id,
          'deducted_display', v_req_qty_display,
          'unit_display', v_lot.unit_display,
          'deducted_base', v_take_base,
          'base_unit', v_lot.base_unit,
          'delta_value_vnd', v_delta_vnd
        )
      );
    ELSE
      -- Mode B: Ingredient-level FEFO deduction
      v_ing_id := NULLIF(v_elem->>'ingredient_id', '')::uuid;
      v_need_base := (v_elem->>'qty_base')::numeric(14,4);
      v_req_base_unit := NULLIF(btrim(v_elem->>'base_unit'), '');

      IF v_ing_id IS NULL OR v_need_base IS NULL OR v_need_base <= 0 OR v_req_base_unit IS NULL THEN
        RAISE EXCEPTION 'INVALID_COOKING_ITEM_SPEC';
      END IF;

      SELECT COALESCE(SUM(f.qty_base), 0)
      INTO v_avail_base
      FROM public.foods f
      WHERE f.fridge_id = p_fridge_id
        AND f.ingredient_id = v_ing_id
        AND f.base_unit = v_req_base_unit
        AND f.status = 'ACTIVE'
        AND f.qty_base > 0;

      IF v_avail_base < v_need_base THEN
        RAISE EXCEPTION 'INSUFFICIENT_STOCK';
      END IF;

      FOR v_lot IN
        SELECT f.*
        FROM public.foods f
        WHERE f.fridge_id = p_fridge_id
          AND f.ingredient_id = v_ing_id
          AND f.base_unit = v_req_base_unit
          AND f.status = 'ACTIVE'
          AND f.qty_base > 0
        ORDER BY f.expiry_date ASC NULLS LAST, f.created_at ASC, f.id ASC
      LOOP
        EXIT WHEN v_need_base <= 0;

        v_take_base := LEAST(v_need_base, v_lot.qty_base);
        v_remaining_vnd := CASE
          WHEN v_lot.price_vnd IS NULL THEN NULL
          ELSE GREATEST(0, v_lot.price_vnd - v_lot.settled_value_vnd)
        END;

        IF v_take_base >= v_lot.qty_base OR v_lot.qty_display <= 0.0001 THEN
          -- Consume entire lot cleanly without leaving fractional dust
          v_take_base := v_lot.qty_base;
          v_new_qty_base := 0;
          v_deduct_display := v_lot.qty_display;
          v_new_qty_display := 0;
          v_new_status := 'CONSUMED';
          v_delta_vnd := v_remaining_vnd;
        ELSE
          v_new_qty_base := v_lot.qty_base - v_take_base;
          v_deduct_display := ROUND(v_lot.qty_display * (v_take_base / v_lot.qty_base), 4);
          IF v_deduct_display >= v_lot.qty_display THEN
            v_deduct_display := v_lot.qty_display - 0.0001;
          ELSIF v_deduct_display <= 0 THEN
            v_deduct_display := 0.0001;
          END IF;
          v_new_qty_display := v_lot.qty_display - v_deduct_display;
          v_new_status := 'ACTIVE';
          v_delta_vnd := CASE
            WHEN v_remaining_vnd IS NULL THEN NULL
            ELSE LEAST(v_remaining_vnd, ROUND(v_remaining_vnd * (v_take_base / v_lot.qty_base))::bigint)
          END;
        END IF;

        UPDATE public.foods
        SET qty_display = v_new_qty_display,
            qty_base = v_new_qty_base,
            status = v_new_status,
            settled_value_vnd = settled_value_vnd + COALESCE(v_delta_vnd, 0)
        WHERE id = v_lot.id;

        INSERT INTO public.stock_events (
          fridge_id, food_id, event_type,
          delta_qty_display, unit_display,
          delta_qty_base, base_unit,
          delta_value_vnd, actor_id, cooking_session_id, reason
        )
        VALUES (
          p_fridge_id, v_lot.id, 'CONSUME',
          -v_deduct_display, v_lot.unit_display,
          -v_take_base, v_lot.base_unit,
          v_delta_vnd, v_uid, v_session_id, 'cooking_fefo'
        );

        v_deducted_lots := v_deducted_lots || jsonb_build_array(
          jsonb_build_object(
            'food_id', v_lot.id,
            'deducted_display', v_deduct_display,
            'unit_display', v_lot.unit_display,
            'deducted_base', v_take_base,
            'base_unit', v_lot.base_unit,
            'delta_value_vnd', v_delta_vnd
          )
        );

        v_need_base := v_need_base - v_take_base;
      END LOOP;
    END IF;
  END LOOP;

  v_result := jsonb_build_object(
    'cooking_session_id', v_session_id,
    'fridge_id', p_fridge_id,
    'recipe_id', p_recipe_id,
    'servings', p_servings,
    'deducted_lots', v_deducted_lots
  );

  PERFORM private.save_idempotency(p_fridge_id, 'confirm_cooking', v_key, v_req_hash, v_result);
  RETURN v_result;
END;
$$;

CREATE OR REPLACE FUNCTION public.mutate_food_stock(
  p_food_id uuid,
  p_action text,
  p_delta_qty_display numeric,
  p_reason text DEFAULT NULL,
  p_idempotency_key text DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_key text := NULLIF(btrim(p_idempotency_key), '');
  v_food public.foods%ROWTYPE;
  v_req_hash text;
  v_cached jsonb;
  v_delta_disp numeric(14,4) := ROUND(p_delta_qty_display, 4);
  v_new_qty_display numeric(14,4);
  v_new_init_display numeric(14,4);
  v_delta_base numeric(14,4);
  v_new_qty_base numeric(14,4);
  v_new_init_base numeric(14,4);
  v_new_status text;
  v_remaining_vnd bigint;
  v_delta_vnd bigint;
  v_signed_disp numeric(14,4);
  v_signed_base numeric(14,4);
  v_event_id uuid;
  v_result jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF p_action NOT IN ('CONSUME', 'DISCARD', 'ADJUSTMENT_IN', 'ADJUSTMENT_OUT') THEN
    RAISE EXCEPTION 'INVALID_STOCK_ACTION';
  END IF;
  IF v_delta_disp IS NULL OR v_delta_disp <= 0 THEN
    RAISE EXCEPTION 'INVALID_DELTA_QUANTITY';
  END IF;
  IF v_key IS NULL THEN
    RAISE EXCEPTION 'IDEMPOTENCY_KEY_REQUIRED';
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

  v_req_hash := private.compute_request_hash(
    'mutate_food_stock',
    jsonb_build_object(
      'food_id', p_food_id,
      'action', p_action,
      'delta_qty_display', v_delta_disp,
      'reason', p_reason
    )
  );
  v_cached := private.check_idempotency(v_food.fridge_id, 'mutate_food_stock', v_key, v_req_hash);
  IF v_cached IS NOT NULL THEN
    RETURN v_cached;
  END IF;

  IF p_action IN ('CONSUME', 'DISCARD', 'ADJUSTMENT_OUT') THEN
    IF v_food.status <> 'ACTIVE' THEN
      RAISE EXCEPTION 'FOOD_NOT_ACTIVE';
    END IF;
    IF v_delta_disp > v_food.qty_display THEN
      RAISE EXCEPTION 'INSUFFICIENT_STOCK';
    END IF;

    v_new_qty_display := v_food.qty_display - v_delta_disp;
    v_new_init_display := v_food.initial_qty_display;
    v_new_init_base := v_food.initial_qty_base;

    v_remaining_vnd := CASE
      WHEN v_food.price_vnd IS NULL THEN NULL
      ELSE GREATEST(0, v_food.price_vnd - v_food.settled_value_vnd)
    END;

    IF v_new_qty_display = 0 THEN
      v_new_status := CASE WHEN p_action = 'DISCARD' THEN 'DISCARDED' ELSE 'CONSUMED' END;
      v_delta_base := v_food.qty_base;
      v_new_qty_base := CASE WHEN v_food.qty_base IS NULL THEN NULL ELSE 0 END;
      v_delta_vnd := CASE
        WHEN p_action = 'ADJUSTMENT_OUT' THEN 0
        ELSE v_remaining_vnd
      END;
    ELSE
      v_new_status := 'ACTIVE';
      IF v_food.qty_base IS NOT NULL THEN
        v_delta_base := ROUND(v_food.qty_base * (v_delta_disp / v_food.qty_display), 4);
        IF v_delta_base >= v_food.qty_base THEN
          IF v_food.qty_base > 0.0001 THEN
            v_delta_base := v_food.qty_base - 0.0001;
          ELSE
            v_delta_base := v_food.qty_base;
          END IF;
        ELSIF v_delta_base <= 0 THEN
          v_delta_base := LEAST(v_food.qty_base, 0.0001);
        END IF;
        v_new_qty_base := v_food.qty_base - v_delta_base;
      ELSE
        v_delta_base := NULL;
        v_new_qty_base := NULL;
      END IF;

      v_delta_vnd := CASE
        WHEN p_action = 'ADJUSTMENT_OUT' THEN 0
        WHEN v_remaining_vnd IS NULL THEN NULL
        ELSE LEAST(v_remaining_vnd, ROUND(v_remaining_vnd * (v_delta_disp / v_food.qty_display))::bigint)
      END;
    END IF;

    v_signed_disp := -v_delta_disp;
    v_signed_base := CASE WHEN v_delta_base IS NULL THEN NULL ELSE -v_delta_base END;
  ELSE
    -- ADJUSTMENT_IN: allow on ACTIVE or re-activate CONSUMED lot
    IF v_food.status = 'DISCARDED' THEN
      RAISE EXCEPTION 'CANNOT_ADJUST_DISCARDED_LOT';
    END IF;

    v_new_qty_display := v_food.qty_display + v_delta_disp;
    v_new_init_display := GREATEST(v_food.initial_qty_display, v_new_qty_display);
    v_new_status := 'ACTIVE';
    v_delta_vnd := 0;

    IF v_food.initial_qty_base IS NOT NULL THEN
      v_delta_base := GREATEST(
        0.0001,
        ROUND(v_delta_disp * (v_food.initial_qty_base / v_food.initial_qty_display), 4)
      );
      v_new_qty_base := COALESCE(v_food.qty_base, 0) + v_delta_base;
      v_new_init_base := GREATEST(v_food.initial_qty_base, v_new_qty_base);
    ELSE
      v_delta_base := NULL;
      v_new_qty_base := NULL;
      v_new_init_base := NULL;
    END IF;

    v_signed_disp := v_delta_disp;
    v_signed_base := v_delta_base;
  END IF;

  UPDATE public.foods
  SET qty_display = v_new_qty_display,
      initial_qty_display = v_new_init_display,
      qty_base = v_new_qty_base,
      initial_qty_base = v_new_init_base,
      status = v_new_status,
      settled_value_vnd = settled_value_vnd + CASE
        WHEN p_action IN ('CONSUME', 'DISCARD') THEN COALESCE(v_delta_vnd, 0)
        ELSE 0
      END
  WHERE id = v_food.id;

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
    v_food.fridge_id,
    v_food.id,
    p_action,
    v_signed_disp,
    v_food.unit_display,
    v_signed_base,
    v_food.base_unit,
    v_delta_vnd,
    v_uid,
    p_reason,
    v_key
  )
  RETURNING id INTO v_event_id;

  v_result := jsonb_build_object(
    'food_id', v_food.id,
    'status', v_new_status,
    'qty_display', v_new_qty_display,
    'qty_base', v_new_qty_base,
    'stock_event_id', v_event_id,
    'delta_value_vnd', v_delta_vnd
  );

  PERFORM private.save_idempotency(v_food.fridge_id, 'mutate_food_stock', v_key, v_req_hash, v_result);
  RETURN v_result;
END;
$$;

-- ============================================================================
-- 4. Analytics RPC (separating CONSUME & DISCARD waste from ACTIVE expired)
-- ============================================================================

CREATE OR REPLACE FUNCTION public.get_fridge_analytics(
  p_fridge_id uuid,
  p_from_ts timestamptz DEFAULT NULL,
  p_to_ts timestamptz DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY DEFINER
STABLE
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_tz text := 'Asia/Ho_Chi_Minh';
  v_lead_days smallint := 3;
  v_today date;
  v_purchased_vnd bigint := 0;
  v_consumed_vnd bigint := 0;
  v_discarded_vnd bigint := 0;
  v_active_expired_vnd bigint := 0;
  v_total_active_lots integer := 0;
  v_expiring_soon_lots integer := 0;
  v_expired_active_lots integer := 0;
  v_no_expiry_lots integer := 0;
  v_categories jsonb := '[]'::jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;
  IF NOT private.is_fridge_member(p_fridge_id) THEN
    RAISE EXCEPTION 'FORBIDDEN';
  END IF;

  SELECT us.timezone, us.reminder_lead_days
  INTO v_tz, v_lead_days
  FROM public.user_settings us
  WHERE us.user_id = v_uid;

  v_tz := COALESCE(NULLIF(btrim(v_tz), ''), 'Asia/Ho_Chi_Minh');
  v_lead_days := COALESCE(v_lead_days, 3);
  v_today := (now() AT TIME ZONE v_tz)::date;

  -- Ledger-derived spending, consumption & real waste (DISCARD != EXPIRED)
  SELECT
    COALESCE(SUM(CASE WHEN se.event_type = 'PURCHASE' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0),
    COALESCE(SUM(CASE WHEN se.event_type = 'CONSUME' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0),
    COALESCE(SUM(CASE WHEN se.event_type = 'DISCARD' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)
  INTO v_purchased_vnd, v_consumed_vnd, v_discarded_vnd
  FROM public.stock_events se
  WHERE se.fridge_id = p_fridge_id
    AND (p_from_ts IS NULL OR se.created_at >= p_from_ts)
    AND (p_to_ts IS NULL OR se.created_at <= p_to_ts);

  -- Dynamic lot expiry summary (only ACTIVE lots)
  SELECT
    COUNT(*) FILTER (WHERE f.status = 'ACTIVE'),
    COUNT(*) FILTER (
      WHERE f.status = 'ACTIVE'
        AND f.expiry_date IS NOT NULL
        AND f.expiry_date >= v_today
        AND f.expiry_date <= v_today + v_lead_days
    ),
    COUNT(*) FILTER (
      WHERE f.status = 'ACTIVE'
        AND f.expiry_date IS NOT NULL
        AND f.expiry_date < v_today
    ),
    COUNT(*) FILTER (WHERE f.status = 'ACTIVE' AND f.expiry_date IS NULL),
    COALESCE(
      SUM(
        CASE
          WHEN f.status = 'ACTIVE' AND f.expiry_date IS NOT NULL AND f.expiry_date < v_today
          THEN GREATEST(0, COALESCE(f.price_vnd, 0) - f.settled_value_vnd)
          ELSE 0
        END
      ),
      0
    )
  INTO
    v_total_active_lots,
    v_expiring_soon_lots,
    v_expired_active_lots,
    v_no_expiry_lots,
    v_active_expired_vnd
  FROM public.foods f
  WHERE f.fridge_id = p_fridge_id;

  -- Category distribution for Donut chart
  SELECT COALESCE(
    jsonb_agg(
      jsonb_build_object(
        'category', t.cat,
        'lot_count', t.lot_count,
        'active_lot_count', t.active_lot_count,
        'total_value_vnd', t.total_value_vnd
      )
      ORDER BY t.lot_count DESC, t.cat ASC
    ),
    '[]'::jsonb
  )
  INTO v_categories
  FROM (
    SELECT
      COALESCE(i.category, f.fallback_category) AS cat,
      COUNT(*) AS lot_count,
      COUNT(*) FILTER (WHERE f.status = 'ACTIVE') AS active_lot_count,
      COALESCE(SUM(COALESCE(f.price_vnd, 0)), 0) AS total_value_vnd
    FROM public.foods f
    LEFT JOIN public.ingredients i ON i.id = f.ingredient_id
    WHERE f.fridge_id = p_fridge_id
      AND (p_from_ts IS NULL OR COALESCE(f.purchased_at, f.created_at) >= p_from_ts)
      AND (p_to_ts IS NULL OR COALESCE(f.purchased_at, f.created_at) <= p_to_ts)
    GROUP BY COALESCE(i.category, f.fallback_category)
  ) t;

  RETURN jsonb_build_object(
    'fridge_id', p_fridge_id,
    'as_of_date', v_today,
    'total_purchased_vnd', v_purchased_vnd,
    'total_consumed_vnd', v_consumed_vnd,
    'total_discarded_vnd', v_discarded_vnd,
    'active_expired_value_vnd', v_active_expired_vnd,
    'lot_summary', jsonb_build_object(
      'total_active_lots', v_total_active_lots,
      'expiring_soon_lots', v_expiring_soon_lots,
      'expired_active_lots', v_expired_active_lots,
      'no_expiry_lots', v_no_expiry_lots
    ),
    'category_distribution', v_categories
  );
END;
$$;

-- ============================================================================
-- 5. Lock Down Function Execution Grants
-- ============================================================================

REVOKE ALL ON FUNCTION public.create_fridge(text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.ensure_default_fridge() FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.rotate_fridge_invite_code(uuid, integer) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_fridge_invite_code(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.join_fridge_by_invite_code(text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_fridge_members(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.update_fridge_member_role(uuid, uuid, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.remove_or_leave_fridge(uuid, uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.add_manual_food(uuid, jsonb, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.update_food_details(uuid, text, text, date, boolean, text, uuid, boolean, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.confirm_scan(uuid, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.confirm_cooking(uuid, uuid, integer, jsonb, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.mutate_food_stock(uuid, text, numeric, text, text) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_fridge_analytics(uuid, timestamptz, timestamptz) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.create_fridge(text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.ensure_default_fridge() TO authenticated;
GRANT EXECUTE ON FUNCTION public.rotate_fridge_invite_code(uuid, integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_fridge_invite_code(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.join_fridge_by_invite_code(text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_fridge_members(uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.update_fridge_member_role(uuid, uuid, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.remove_or_leave_fridge(uuid, uuid) TO authenticated;
GRANT EXECUTE ON FUNCTION public.add_manual_food(uuid, jsonb, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.update_food_details(uuid, text, text, date, boolean, text, uuid, boolean, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.confirm_scan(uuid, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.confirm_cooking(uuid, uuid, integer, jsonb, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.mutate_food_stock(uuid, text, numeric, text, text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.get_fridge_analytics(uuid, timestamptz, timestamptz) TO authenticated;
