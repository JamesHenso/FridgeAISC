-- Run on an isolated PostgreSQL database with the Supabase shim and project migrations applied.
\set ON_ERROR_STOP on
BEGIN;

INSERT INTO auth.users (id, email)
VALUES ('79329646-2752-4b93-84d0-642e81533847', 'q2-01-smoke@example.invalid');

SET LOCAL ROLE authenticated;
SET LOCAL request.jwt.claim.sub = '79329646-2752-4b93-84d0-642e81533847';
SELECT public.ensure_default_fridge() IS NOT NULL AS default_fridge_ready;

DO $$
DECLARE
  v_fridge_id uuid;
  v_food_id uuid;
  v_payload jsonb := jsonb_build_object(
    'name', 'Táo',
    'qty_display', 1.25,
    'unit_display', 'kg',
    'expiry_date', '2028-02-29',
    'price_vnd', 25000::bigint
  );
  v_result jsonb;
BEGIN
  SELECT id INTO STRICT v_fridge_id
  FROM public.fridges
  WHERE owner_id = auth.uid();

  v_result := public.add_manual_food(v_fridge_id, v_payload, 'q2-01-smoke-attempt');
  v_food_id := (v_result->>'food_id')::uuid;
  ASSERT v_food_id IS NOT NULL, 'Expected a new food row';
  ASSERT public.add_manual_food(v_fridge_id, v_payload, 'q2-01-smoke-attempt') = v_result,
    'Expected retry to return the same result';

  ASSERT EXISTS (
    SELECT 1 FROM public.foods
    WHERE id = v_food_id AND fridge_id = v_fridge_id AND name = 'Táo'
      AND unit_display = 'kg' AND qty_display = 1.25
      AND expiry_date = DATE '2028-02-29' AND expiry_source = 'USER_INPUT'
      AND price_vnd = 25000 AND source_type = 'MANUAL'
  ), 'Expected normalized values and manual RPC defaults';

  ASSERT (
    SELECT count(*) FROM public.stock_events
    WHERE food_id = v_food_id AND event_type = 'PURCHASE'
  ) = 1, 'Expected one PURCHASE event after retry';

  RAISE NOTICE 'PASS FW-Q2-01: normalized values persisted and retry kept one PURCHASE event';
END;
$$;

ROLLBACK;
