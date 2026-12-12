-- 20261201000001_recipe_availability_rpc.sql
-- FW-F16-A: read-only RPC matching recipe ingredients against the active fridge's valid lots.
-- Contract: docs/contracts/F16_RECIPE_DETAIL.md (sections 4-5).

CREATE OR REPLACE FUNCTION public.get_recipe_availability(
  p_recipe_id uuid,
  p_servings integer DEFAULT NULL,
  p_fridge_id uuid DEFAULT NULL
)
RETURNS jsonb
LANGUAGE plpgsql
SECURITY INVOKER
STABLE
SET search_path = ''
AS $$
DECLARE
  v_uid uuid := auth.uid();
  v_base_servings integer;
  v_servings integer;
  v_scalable boolean;
  v_factor numeric;
  v_tz text;
  v_today date;
  v_fridge_id uuid;
  v_items jsonb;
  v_summary jsonb;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'UNAUTHORIZED';
  END IF;

  SELECT rd.servings
  INTO v_base_servings
  FROM public.recipes r
  LEFT JOIN public.recipe_details rd ON rd.recipe_id = r.id
  WHERE r.id = p_recipe_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'RECIPE_NOT_FOUND';
  END IF;

  IF p_servings IS NOT NULL AND (p_servings < 1 OR p_servings > 50) THEN
    RAISE EXCEPTION 'INVALID_SERVINGS';
  END IF;

  v_scalable := v_base_servings IS NOT NULL;
  IF v_scalable THEN
    v_servings := COALESCE(p_servings, v_base_servings);
    v_factor := v_servings::numeric / v_base_servings;
  ELSE
    v_servings := NULL;
    v_factor := 1;
  END IF;

  SELECT us.timezone, us.active_fridge_id
  INTO v_tz, v_fridge_id
  FROM public.user_settings us
  WHERE us.user_id = v_uid;

  v_tz := COALESCE(NULLIF(btrim(v_tz), ''), 'Asia/Ho_Chi_Minh');
  IF NOT EXISTS (
    SELECT 1 FROM pg_catalog.pg_timezone_names WHERE name = v_tz
  ) THEN
    v_tz := 'Asia/Ho_Chi_Minh';
  END IF;
  v_today := (now() AT TIME ZONE v_tz)::date;

  IF p_fridge_id IS NOT NULL THEN
    IF NOT private.is_fridge_member(p_fridge_id) THEN
      RAISE EXCEPTION 'FORBIDDEN';
    END IF;
    v_fridge_id := p_fridge_id;
  ELSIF v_fridge_id IS NULL OR NOT private.is_fridge_member(v_fridge_id) THEN
    RETURN jsonb_build_object(
      'recipe_id', p_recipe_id,
      'fridge_status', 'NO_ACTIVE_FRIDGE',
      'fridge_id', NULL,
      'evaluated_on', v_today,
      'base_servings', v_base_servings,
      'servings', v_servings,
      'servings_scalable', v_scalable,
      'summary', jsonb_build_object(
        'total', 0,
        'available', 0,
        'possibly_available', 0,
        'insufficient', 0,
        'missing', 0
      ),
      'items', '[]'::jsonb
    );
  END IF;

  WITH lines AS (
    SELECT
      ri.id,
      ri.ingredient_id,
      ri.sort_order,
      ri.is_estimate,
      ri.base_unit,
      CASE
        WHEN ri.qty_base IS NULL THEN NULL
        ELSE round(ri.qty_base * v_factor, 4)
      END AS need,
      EXISTS (
        SELECT 1
        FROM public.foods f
        WHERE f.fridge_id = v_fridge_id
          AND f.ingredient_id = ri.ingredient_id
          AND f.status = 'ACTIVE'
          AND f.qty_display > 0
          AND (f.expiry_date IS NULL OR f.expiry_date >= v_today)
      ) AS has_lots,
      COALESCE((
        SELECT sum(f.qty_base)
        FROM public.foods f
        WHERE f.fridge_id = v_fridge_id
          AND f.ingredient_id = ri.ingredient_id
          AND f.status = 'ACTIVE'
          AND f.qty_display > 0
          AND (f.expiry_date IS NULL OR f.expiry_date >= v_today)
          AND f.qty_base IS NOT NULL
          AND f.base_unit = ri.base_unit
      ), 0) AS have_same_unit,
      EXISTS (
        SELECT 1
        FROM public.foods f
        WHERE f.fridge_id = v_fridge_id
          AND f.ingredient_id = ri.ingredient_id
          AND f.status = 'ACTIVE'
          AND f.qty_display > 0
          AND (f.expiry_date IS NULL OR f.expiry_date >= v_today)
          AND (f.qty_base IS NULL OR f.base_unit IS DISTINCT FROM ri.base_unit)
      ) AS has_unmeasured,
      EXISTS (
        SELECT 1
        FROM public.foods f
        WHERE f.fridge_id = v_fridge_id
          AND f.ingredient_id = ri.ingredient_id
          AND f.status = 'ACTIVE'
          AND f.expiry_date IS NOT NULL
          AND f.expiry_date < v_today
      ) AS has_expired
    FROM public.recipe_ingredients ri
    WHERE ri.recipe_id = p_recipe_id
  ),
  evaluated AS (
    SELECT
      l.id,
      l.ingredient_id,
      l.sort_order,
      l.base_unit,
      l.need,
      l.have_same_unit,
      l.has_expired,
      CASE
        WHEN NOT l.has_lots THEN 'MISSING'
        WHEN l.is_estimate THEN 'AVAILABLE'
        WHEN l.need IS NULL THEN 'POSSIBLY_AVAILABLE'
        WHEN l.have_same_unit >= l.need THEN 'AVAILABLE'
        WHEN l.has_unmeasured THEN 'POSSIBLY_AVAILABLE'
        ELSE 'INSUFFICIENT'
      END AS availability
    FROM lines l
  )
  SELECT COALESCE(
    jsonb_agg(
      jsonb_build_object(
        'recipe_ingredient_id', e.id,
        'ingredient_id', e.ingredient_id,
        'availability', e.availability,
        'required_qty_base', e.need,
        'available_qty_base', CASE
          WHEN e.need IS NULL THEN NULL
          WHEN e.availability = 'MISSING' THEN 0
          ELSE e.have_same_unit
        END,
        'missing_qty_base', CASE
          WHEN e.need IS NULL THEN NULL
          WHEN e.availability = 'MISSING' THEN e.need
          WHEN e.availability = 'AVAILABLE' THEN 0
          ELSE e.need - e.have_same_unit
        END,
        'base_unit', e.base_unit,
        'expired_in_fridge', (e.availability = 'MISSING' AND e.has_expired)
      )
      ORDER BY e.sort_order, e.id
    ),
    '[]'::jsonb
  )
  INTO v_items
  FROM evaluated e;

  SELECT jsonb_build_object(
    'total', count(*),
    'available', count(*) FILTER (WHERE item ->> 'availability' = 'AVAILABLE'),
    'possibly_available', count(*) FILTER (WHERE item ->> 'availability' = 'POSSIBLY_AVAILABLE'),
    'insufficient', count(*) FILTER (WHERE item ->> 'availability' = 'INSUFFICIENT'),
    'missing', count(*) FILTER (WHERE item ->> 'availability' = 'MISSING')
  )
  INTO v_summary
  FROM jsonb_array_elements(v_items) item;

  RETURN jsonb_build_object(
    'recipe_id', p_recipe_id,
    'fridge_status', 'OK',
    'fridge_id', v_fridge_id,
    'evaluated_on', v_today,
    'base_servings', v_base_servings,
    'servings', v_servings,
    'servings_scalable', v_scalable,
    'summary', v_summary,
    'items', v_items
  );
END;
$$;

REVOKE ALL ON FUNCTION public.get_recipe_availability(uuid, integer, uuid) FROM PUBLIC, anon;

GRANT EXECUTE ON FUNCTION public.get_recipe_availability(uuid, integer, uuid) TO authenticated;
