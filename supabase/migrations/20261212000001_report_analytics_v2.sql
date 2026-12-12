-- ============================================================================
-- FridgeWise Report & Analytics v2
-- Backward-compatible extension of public.get_fridge_analytics
-- Adds: consumed_categories, wasted_categories, recent_waste_items,
--       bucket_unit, time_series, previous_period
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
  v_consumed_categories jsonb := '[]'::jsonb;
  v_wasted_categories jsonb := '[]'::jsonb;
  v_recent_waste_items jsonb := '[]'::jsonb;
  v_bucket_unit text := 'MONTH';
  v_time_series jsonb := '[]'::jsonb;
  v_previous_period jsonb := NULL;
  v_span interval;
  v_prev_from timestamptz;
  v_prev_to timestamptz;
  v_prev_purchased_vnd bigint := 0;
  v_prev_consumed_vnd bigint := 0;
  v_prev_discarded_vnd bigint := 0;
  v_start_date date;
  v_end_date date;
  v_min_event_month date;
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

  -- 1. Ledger-derived spending, consumption & real waste (DISCARD != EXPIRED)
  SELECT
    COALESCE(SUM(CASE WHEN se.event_type = 'PURCHASE' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0),
    COALESCE(SUM(CASE WHEN se.event_type = 'CONSUME' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0),
    COALESCE(SUM(CASE WHEN se.event_type = 'DISCARD' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)
  INTO v_purchased_vnd, v_consumed_vnd, v_discarded_vnd
  FROM public.stock_events se
  WHERE se.fridge_id = p_fridge_id
    AND (p_from_ts IS NULL OR se.created_at >= p_from_ts)
    AND (p_to_ts IS NULL OR se.created_at <= p_to_ts);

  -- 2. Dynamic lot expiry summary (only ACTIVE lots)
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

  -- 3. Existing category_distribution (preserved for backward compatibility)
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

  -- 4. Consumed categories breakdown (CONSUME events in [p_from_ts, p_to_ts])
  WITH consumed_agg AS (
    SELECT
      COALESCE(i.category, f.fallback_category) AS category,
      COUNT(*)::integer AS event_count,
      COUNT(DISTINCT se.food_id)::integer AS lot_count,
      COALESCE(SUM(COALESCE(se.delta_value_vnd, 0)), 0)::bigint AS total_value_vnd
    FROM public.stock_events se
    JOIN public.foods f ON f.id = se.food_id
    LEFT JOIN public.ingredients i ON i.id = f.ingredient_id
    WHERE se.fridge_id = p_fridge_id
      AND se.event_type = 'CONSUME'
      AND (p_from_ts IS NULL OR se.created_at >= p_from_ts)
      AND (p_to_ts IS NULL OR se.created_at <= p_to_ts)
    GROUP BY COALESCE(i.category, f.fallback_category)
  ),
  consumed_totals AS (
    SELECT
      COALESCE(SUM(total_value_vnd), 0)::numeric AS sum_val,
      COALESCE(SUM(lot_count), 0)::numeric AS sum_lots
    FROM consumed_agg
  )
  SELECT COALESCE(
    jsonb_agg(
      jsonb_build_object(
        'category', c.category,
        'event_count', c.event_count,
        'lot_count', c.lot_count,
        'total_value_vnd', c.total_value_vnd,
        'share_percent',
          CASE
            WHEN ct.sum_val > 0 THEN ROUND((c.total_value_vnd::numeric / ct.sum_val) * 100.0, 1)
            WHEN ct.sum_lots > 0 THEN ROUND((c.lot_count::numeric / ct.sum_lots) * 100.0, 1)
            ELSE 0.0
          END
      )
      ORDER BY c.total_value_vnd DESC, c.event_count DESC, c.category ASC
    ),
    '[]'::jsonb
  )
  INTO v_consumed_categories
  FROM consumed_agg c
  CROSS JOIN consumed_totals ct;

  -- 5. Wasted categories breakdown (DISCARD events in period + ACTIVE expired lots, kept distinct)
  WITH discarded_agg AS (
    SELECT
      COALESCE(i.category, f.fallback_category) AS category,
      COUNT(DISTINCT se.food_id)::integer AS discarded_lot_count,
      COALESCE(SUM(COALESCE(se.delta_value_vnd, 0)), 0)::bigint AS discarded_value_vnd
    FROM public.stock_events se
    JOIN public.foods f ON f.id = se.food_id
    LEFT JOIN public.ingredients i ON i.id = f.ingredient_id
    WHERE se.fridge_id = p_fridge_id
      AND se.event_type = 'DISCARD'
      AND (p_from_ts IS NULL OR se.created_at >= p_from_ts)
      AND (p_to_ts IS NULL OR se.created_at <= p_to_ts)
    GROUP BY COALESCE(i.category, f.fallback_category)
  ),
  active_expired_agg AS (
    SELECT
      COALESCE(i.category, f.fallback_category) AS category,
      COUNT(*)::integer AS expired_active_lot_count,
      COALESCE(SUM(GREATEST(0, COALESCE(f.price_vnd, 0) - f.settled_value_vnd)), 0)::bigint AS active_expired_value_vnd
    FROM public.foods f
    LEFT JOIN public.ingredients i ON i.id = f.ingredient_id
    WHERE f.fridge_id = p_fridge_id
      AND f.status = 'ACTIVE'
      AND f.expiry_date IS NOT NULL
      AND f.expiry_date < v_today
    GROUP BY COALESCE(i.category, f.fallback_category)
  ),
  wasted_merged AS (
    SELECT
      COALESCE(d.category, a.category) AS category,
      COALESCE(d.discarded_lot_count, 0) AS discarded_lot_count,
      COALESCE(a.expired_active_lot_count, 0) AS expired_active_lot_count,
      COALESCE(d.discarded_value_vnd, 0)::bigint AS discarded_value_vnd,
      COALESCE(a.active_expired_value_vnd, 0)::bigint AS active_expired_value_vnd,
      (COALESCE(d.discarded_value_vnd, 0) + COALESCE(a.active_expired_value_vnd, 0))::bigint AS total_wasted_value_vnd
    FROM discarded_agg d
    FULL OUTER JOIN active_expired_agg a ON a.category = d.category
  ),
  wasted_totals AS (
    SELECT
      COALESCE(SUM(total_wasted_value_vnd), 0)::numeric AS sum_val,
      COALESCE(SUM(discarded_lot_count + expired_active_lot_count), 0)::numeric AS sum_lots
    FROM wasted_merged
  )
  SELECT COALESCE(
    jsonb_agg(
      jsonb_build_object(
        'category', w.category,
        'discarded_lot_count', w.discarded_lot_count,
        'expired_active_lot_count', w.expired_active_lot_count,
        'discarded_value_vnd', w.discarded_value_vnd,
        'active_expired_value_vnd', w.active_expired_value_vnd,
        'total_wasted_value_vnd', w.total_wasted_value_vnd,
        'share_percent',
          CASE
            WHEN wt.sum_val > 0 THEN ROUND((w.total_wasted_value_vnd::numeric / wt.sum_val) * 100.0, 1)
            WHEN wt.sum_lots > 0 THEN ROUND(((w.discarded_lot_count + w.expired_active_lot_count)::numeric / wt.sum_lots) * 100.0, 1)
            ELSE 0.0
          END
      )
      ORDER BY w.total_wasted_value_vnd DESC, (w.discarded_lot_count + w.expired_active_lot_count) DESC, w.category ASC
    ),
    '[]'::jsonb
  )
  INTO v_wasted_categories
  FROM wasted_merged w
  CROSS JOIN wasted_totals wt;

  -- 6. Recent waste items (up to 8 most recent across DISCARDED and ACTIVE_EXPIRED)
  WITH waste_union AS (
    SELECT
      se.food_id AS food_id,
      f.name AS name,
      COALESCE(i.category, f.fallback_category) AS category,
      COALESCE(se.delta_value_vnd, 0)::bigint AS value_vnd,
      'DISCARDED'::text AS source,
      se.reason AS reason,
      se.created_at AS occurred_at
    FROM public.stock_events se
    JOIN public.foods f ON f.id = se.food_id
    LEFT JOIN public.ingredients i ON i.id = f.ingredient_id
    WHERE se.fridge_id = p_fridge_id
      AND se.event_type = 'DISCARD'
      AND (p_from_ts IS NULL OR se.created_at >= p_from_ts)
      AND (p_to_ts IS NULL OR se.created_at <= p_to_ts)

    UNION ALL

    SELECT
      f.id AS food_id,
      f.name AS name,
      COALESCE(i.category, f.fallback_category) AS category,
      GREATEST(0, COALESCE(f.price_vnd, 0) - f.settled_value_vnd)::bigint AS value_vnd,
      'ACTIVE_EXPIRED'::text AS source,
      'EXPIRED'::text AS reason,
      (f.expiry_date::timestamp AT TIME ZONE v_tz) AS occurred_at
    FROM public.foods f
    LEFT JOIN public.ingredients i ON i.id = f.ingredient_id
    WHERE f.fridge_id = p_fridge_id
      AND f.status = 'ACTIVE'
      AND f.expiry_date IS NOT NULL
      AND f.expiry_date < v_today
  ),
  top_waste AS (
    SELECT *
    FROM waste_union
    ORDER BY occurred_at DESC, value_vnd DESC
    LIMIT 8
  )
  SELECT COALESCE(
    jsonb_agg(
      jsonb_build_object(
        'food_id', tw.food_id,
        'name', tw.name,
        'category', tw.category,
        'value_vnd', tw.value_vnd,
        'source', tw.source,
        'reason', tw.reason,
        'occurred_at', tw.occurred_at
      )
      ORDER BY tw.occurred_at DESC, tw.value_vnd DESC
    ),
    '[]'::jsonb
  )
  INTO v_recent_waste_items
  FROM top_waste tw;

  -- 7. Time series (DAY <= 14d, WEEK <= 90d, MONTH > 90d or NULL)
  IF p_from_ts IS NOT NULL AND p_to_ts IS NOT NULL AND (p_to_ts - p_from_ts) <= interval '14 days' THEN
    v_bucket_unit := 'DAY';
    v_end_date := (p_to_ts AT TIME ZONE v_tz)::date;
    v_start_date := GREATEST((p_from_ts AT TIME ZONE v_tz)::date, v_end_date - 6);

    WITH buckets AS (
      SELECT gs::date AS bucket_date
      FROM generate_series(v_start_date::timestamp, v_end_date::timestamp, interval '1 day') AS gs
    ),
    events_by_day AS (
      SELECT
        (se.created_at AT TIME ZONE v_tz)::date AS bucket_date,
        COALESCE(SUM(CASE WHEN se.event_type = 'PURCHASE' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS purchased_vnd,
        COALESCE(SUM(CASE WHEN se.event_type = 'CONSUME' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS consumed_vnd,
        COALESCE(SUM(CASE WHEN se.event_type = 'DISCARD' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS discarded_vnd
      FROM public.stock_events se
      WHERE se.fridge_id = p_fridge_id
        AND se.created_at >= p_from_ts
        AND se.created_at <= p_to_ts
      GROUP BY (se.created_at AT TIME ZONE v_tz)::date
    )
    SELECT COALESCE(
      jsonb_agg(
        jsonb_build_object(
          'bucket_key', to_char(b.bucket_date, 'YYYY-MM-DD'),
          'label', to_char(b.bucket_date, 'DD/MM'),
          'purchased_vnd', COALESCE(e.purchased_vnd, 0),
          'consumed_vnd', COALESCE(e.consumed_vnd, 0),
          'discarded_vnd', COALESCE(e.discarded_vnd, 0)
        )
        ORDER BY b.bucket_date ASC
      ),
      '[]'::jsonb
    )
    INTO v_time_series
    FROM buckets b
    LEFT JOIN events_by_day e ON e.bucket_date = b.bucket_date;

  ELSIF p_from_ts IS NOT NULL AND p_to_ts IS NOT NULL AND (p_to_ts - p_from_ts) <= interval '90 days' THEN
    v_bucket_unit := 'WEEK';
    v_start_date := date_trunc('week', (p_from_ts AT TIME ZONE v_tz))::date;
    v_end_date := date_trunc('week', (p_to_ts AT TIME ZONE v_tz))::date;

    WITH buckets AS (
      SELECT gs::date AS bucket_week
      FROM generate_series(v_start_date::timestamp, v_end_date::timestamp, interval '1 week') AS gs
    ),
    events_by_week AS (
      SELECT
        date_trunc('week', (se.created_at AT TIME ZONE v_tz))::date AS bucket_week,
        COALESCE(SUM(CASE WHEN se.event_type = 'PURCHASE' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS purchased_vnd,
        COALESCE(SUM(CASE WHEN se.event_type = 'CONSUME' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS consumed_vnd,
        COALESCE(SUM(CASE WHEN se.event_type = 'DISCARD' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS discarded_vnd
      FROM public.stock_events se
      WHERE se.fridge_id = p_fridge_id
        AND se.created_at >= p_from_ts
        AND se.created_at <= p_to_ts
      GROUP BY date_trunc('week', (se.created_at AT TIME ZONE v_tz))::date
    )
    SELECT COALESCE(
      jsonb_agg(
        jsonb_build_object(
          'bucket_key', to_char(b.bucket_week, 'IYYY-"W"IW'),
          'label', to_char(b.bucket_week, 'DD/MM'),
          'purchased_vnd', COALESCE(e.purchased_vnd, 0),
          'consumed_vnd', COALESCE(e.consumed_vnd, 0),
          'discarded_vnd', COALESCE(e.discarded_vnd, 0)
        )
        ORDER BY b.bucket_week ASC
      ),
      '[]'::jsonb
    )
    INTO v_time_series
    FROM buckets b
    LEFT JOIN events_by_week e ON e.bucket_week = b.bucket_week;

  ELSE
    v_bucket_unit := 'MONTH';
    IF p_from_ts IS NOT NULL AND p_to_ts IS NOT NULL THEN
      v_end_date := date_trunc('month', (p_to_ts AT TIME ZONE v_tz))::date;
      v_start_date := GREATEST(
        date_trunc('month', (p_from_ts AT TIME ZONE v_tz))::date,
        (v_end_date - interval '11 months')::date
      );
    ELSE
      v_end_date := date_trunc('month', v_today)::date;
      SELECT MIN(date_trunc('month', (se.created_at AT TIME ZONE v_tz))::date)
      INTO v_min_event_month
      FROM public.stock_events se
      WHERE se.fridge_id = p_fridge_id;

      v_start_date := LEAST(
        (v_end_date - interval '5 months')::date,
        GREATEST(
          (v_end_date - interval '11 months')::date,
          COALESCE(v_min_event_month, (v_end_date - interval '5 months')::date)
        )
      );
    END IF;

    WITH buckets AS (
      SELECT gs::date AS bucket_month
      FROM generate_series(v_start_date::timestamp, v_end_date::timestamp, interval '1 month') AS gs
    ),
    events_by_month AS (
      SELECT
        date_trunc('month', (se.created_at AT TIME ZONE v_tz))::date AS bucket_month,
        COALESCE(SUM(CASE WHEN se.event_type = 'PURCHASE' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS purchased_vnd,
        COALESCE(SUM(CASE WHEN se.event_type = 'CONSUME' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS consumed_vnd,
        COALESCE(SUM(CASE WHEN se.event_type = 'DISCARD' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)::bigint AS discarded_vnd
      FROM public.stock_events se
      WHERE se.fridge_id = p_fridge_id
        AND (p_from_ts IS NULL OR se.created_at >= p_from_ts)
        AND (p_to_ts IS NULL OR se.created_at <= p_to_ts)
      GROUP BY date_trunc('month', (se.created_at AT TIME ZONE v_tz))::date
    )
    SELECT COALESCE(
      jsonb_agg(
        jsonb_build_object(
          'bucket_key', to_char(b.bucket_month, 'YYYY-MM'),
          'label', 'T' || EXTRACT(MONTH FROM b.bucket_month)::integer::text,
          'purchased_vnd', COALESCE(e.purchased_vnd, 0),
          'consumed_vnd', COALESCE(e.consumed_vnd, 0),
          'discarded_vnd', COALESCE(e.discarded_vnd, 0)
        )
        ORDER BY b.bucket_month ASC
      ),
      '[]'::jsonb
    )
    INTO v_time_series
    FROM buckets b
    LEFT JOIN events_by_month e ON e.bucket_month = b.bucket_month;
  END IF;

  -- 8. Previous period comparison (only when both p_from_ts and p_to_ts are provided)
  IF p_from_ts IS NOT NULL AND p_to_ts IS NOT NULL AND p_to_ts > p_from_ts THEN
    v_span := p_to_ts - p_from_ts;
    v_prev_to := p_from_ts;
    v_prev_from := p_from_ts - v_span;

    SELECT
      COALESCE(SUM(CASE WHEN se.event_type = 'PURCHASE' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0),
      COALESCE(SUM(CASE WHEN se.event_type = 'CONSUME' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0),
      COALESCE(SUM(CASE WHEN se.event_type = 'DISCARD' THEN COALESCE(se.delta_value_vnd, 0) ELSE 0 END), 0)
    INTO v_prev_purchased_vnd, v_prev_consumed_vnd, v_prev_discarded_vnd
    FROM public.stock_events se
    WHERE se.fridge_id = p_fridge_id
      AND se.created_at >= v_prev_from
      AND se.created_at < v_prev_to;

    v_previous_period := jsonb_build_object(
      'purchased_vnd', v_prev_purchased_vnd,
      'consumed_vnd', v_prev_consumed_vnd,
      'discarded_vnd', v_prev_discarded_vnd
    );
  END IF;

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
    'category_distribution', v_categories,
    'consumed_categories', v_consumed_categories,
    'wasted_categories', v_wasted_categories,
    'recent_waste_items', v_recent_waste_items,
    'bucket_unit', v_bucket_unit,
    'time_series', v_time_series,
    'previous_period', v_previous_period
  );
END;
$$;

REVOKE ALL ON FUNCTION public.get_fridge_analytics(uuid, timestamptz, timestamptz) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.get_fridge_analytics(uuid, timestamptz, timestamptz) TO authenticated;
