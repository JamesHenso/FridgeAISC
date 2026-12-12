-- 20261118000002_core_tables_and_constraints.sql
-- Phase 3: 18 core v1 tables (16 public.* + 2 private.*), PKs, FKs, CHECKs, UNIQUEs, Indexes, and Triggers.

-- ============================================================================
-- 1. Auth, User Settings & Shared Fridges
-- ============================================================================

CREATE TABLE public.profiles (
  id uuid PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE ON UPDATE CASCADE,
  email text NOT NULL,
  name text NOT NULL DEFAULT '',
  avatar_url text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_profiles_email_non_empty CHECK (btrim(email) <> '')
);

CREATE TABLE public.fridges (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
  name text NOT NULL,
  invite_code text,
  invite_code_expires_at timestamptz,
  invite_code_rotated_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_fridges_name_len CHECK (char_length(btrim(name)) BETWEEN 1 AND 100),
  CONSTRAINT chk_fridges_invite_code_len CHECK (
    invite_code IS NULL OR char_length(btrim(invite_code)) BETWEEN 6 AND 16
  ),
  CONSTRAINT chk_fridges_invite_expiry_pair CHECK (
    (invite_code IS NULL) = (invite_code_expires_at IS NULL)
  )
);

CREATE UNIQUE INDEX uq_fridges_invite_code
  ON public.fridges (upper(btrim(invite_code)))
  WHERE invite_code IS NOT NULL;

CREATE INDEX idx_fridges_owner
  ON public.fridges (owner_id);

CREATE TABLE public.user_settings (
  user_id uuid PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
  expiry_reminder_enabled boolean NOT NULL DEFAULT true,
  reminder_lead_days smallint NOT NULL DEFAULT 3,
  quiet_hours_start time NOT NULL DEFAULT '20:00',
  quiet_hours_end time NOT NULL DEFAULT '08:00',
  timezone text NOT NULL DEFAULT 'Asia/Ho_Chi_Minh',
  active_fridge_id uuid REFERENCES public.fridges(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_user_settings_lead_days CHECK (reminder_lead_days IN (3, 5, 7)),
  CONSTRAINT chk_user_settings_timezone_non_empty CHECK (btrim(timezone) <> '')
);

CREATE INDEX idx_user_settings_active_fridge
  ON public.user_settings (active_fridge_id)
  WHERE active_fridge_id IS NOT NULL;

CREATE TABLE public.fridge_members (
  fridge_id uuid NOT NULL REFERENCES public.fridges(id) ON DELETE CASCADE,
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  role text NOT NULL,
  invited_by uuid REFERENCES public.profiles(id) ON DELETE SET NULL,
  joined_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (fridge_id, user_id),
  CONSTRAINT chk_fridge_members_role CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER'))
);

CREATE INDEX idx_fridge_members_user_fridge
  ON public.fridge_members (user_id, fridge_id);

CREATE INDEX idx_fridge_members_fridge_role
  ON public.fridge_members (fridge_id, role);

-- ============================================================================
-- 2. Catalog, Vietnamese Search & Unit Conversions
-- ============================================================================

CREATE TABLE public.ingredients (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL,
  search_text text NOT NULL,
  base_unit text NOT NULL,
  pcs_to_gram numeric(12,4),
  category text NOT NULL,
  image_url text,
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_ingredients_name_non_empty CHECK (btrim(name) <> ''),
  CONSTRAINT chk_ingredients_base_unit CHECK (base_unit IN ('g', 'ml', 'pcs')),
  CONSTRAINT chk_ingredients_pcs_to_gram CHECK (pcs_to_gram IS NULL OR pcs_to_gram > 0),
  CONSTRAINT chk_ingredients_category_non_empty CHECK (btrim(category) <> '')
);

CREATE INDEX idx_ingredients_search_trgm
  ON public.ingredients USING gin (search_text extensions.gin_trgm_ops);

CREATE INDEX idx_ingredients_category_active
  ON public.ingredients (category)
  WHERE is_active;

CREATE TABLE public.ingredient_aliases (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  ingredient_id uuid NOT NULL REFERENCES public.ingredients(id) ON DELETE CASCADE,
  alias_name text NOT NULL,
  search_text text NOT NULL,
  alias_type text NOT NULL,
  confidence numeric(4,3) NOT NULL DEFAULT 1.000,
  source text NOT NULL DEFAULT 'CATALOG',
  is_approved boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_ingredient_aliases_name_non_empty CHECK (btrim(alias_name) <> ''),
  CONSTRAINT chk_ingredient_aliases_type CHECK (
    alias_type IN ('RECIPE_VARIANT', 'OCR_SYNONYM', 'COMMON_NAME', 'MANUAL')
  ),
  CONSTRAINT chk_ingredient_aliases_confidence CHECK (confidence > 0 AND confidence <= 1.0),
  CONSTRAINT uq_ingredient_aliases_ing_search UNIQUE (ingredient_id, search_text)
);

CREATE INDEX idx_ingredient_aliases_search_trgm
  ON public.ingredient_aliases USING gin (search_text extensions.gin_trgm_ops)
  WHERE is_approved;

CREATE INDEX idx_ingredient_aliases_ingredient
  ON public.ingredient_aliases (ingredient_id);

CREATE TABLE public.unit_conversions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  ingredient_id uuid REFERENCES public.ingredients(id) ON DELETE CASCADE,
  from_unit text NOT NULL,
  to_base_unit text NOT NULL,
  dimension text NOT NULL,
  factor numeric(14,6) NOT NULL,
  conversion_status text NOT NULL,
  source text NOT NULL DEFAULT 'SYSTEM',
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_unit_conversions_from_unit CHECK (btrim(from_unit) <> ''),
  CONSTRAINT chk_unit_conversions_to_base_unit CHECK (to_base_unit IN ('g', 'ml', 'pcs')),
  CONSTRAINT chk_unit_conversions_dimension CHECK (dimension IN ('MASS', 'VOLUME', 'COUNT')),
  CONSTRAINT chk_unit_conversions_dim_unit_pair CHECK (
    (dimension = 'MASS' AND to_base_unit = 'g')
    OR (dimension = 'VOLUME' AND to_base_unit = 'ml')
    OR (dimension = 'COUNT' AND to_base_unit = 'pcs')
  ),
  CONSTRAINT chk_unit_conversions_factor_pos CHECK (factor > 0),
  CONSTRAINT chk_unit_conversions_status CHECK (conversion_status IN ('EXACT', 'ESTIMATED'))
);

-- Case-sensitive uniqueness so 'M' (15 ml, tablespoon) and 'm' (5 ml, teaspoon) coexist.
CREATE UNIQUE INDEX uq_unit_conversions_key
  ON public.unit_conversions (ingredient_id, btrim(from_unit), to_base_unit)
  NULLS NOT DISTINCT;

-- ============================================================================
-- 3. OCR Scans & Inventory Lots
-- ============================================================================

CREATE TABLE public.scans (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fridge_id uuid NOT NULL REFERENCES public.fridges(id) ON DELETE CASCADE,
  created_by uuid NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
  confirmed_by uuid REFERENCES public.profiles(id) ON DELETE SET NULL,
  source_type text NOT NULL,
  bill_storage_path text,
  status text NOT NULL DEFAULT 'UPLOADED',
  merchant text,
  receipt_subtotal_vnd bigint,
  receipt_discount_vnd bigint,
  receipt_line_total_vnd bigint,
  receipt_total_vnd bigint,
  ocr_version text,
  error_message text,
  confirm_idempotency_key text,
  confirmed_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_scans_source_type CHECK (source_type IN ('RECEIPT', 'EXPIRY_LABEL', 'PRODUCT_LABEL')),
  CONSTRAINT chk_scans_status CHECK (
    status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW', 'CONFIRMED', 'FAILED', 'CANCELLED')
  ),
  CONSTRAINT chk_scans_amounts_non_neg CHECK (
    (receipt_subtotal_vnd IS NULL OR receipt_subtotal_vnd >= 0)
    AND (receipt_discount_vnd IS NULL OR receipt_discount_vnd >= 0)
    AND (receipt_line_total_vnd IS NULL OR receipt_line_total_vnd >= 0)
    AND (receipt_total_vnd IS NULL OR receipt_total_vnd >= 0)
  ),
  CONSTRAINT chk_scans_confirmed_at_pair CHECK ((status = 'CONFIRMED') = (confirmed_at IS NOT NULL))
);

CREATE INDEX idx_scans_fridge_created
  ON public.scans (fridge_id, created_at DESC);

CREATE UNIQUE INDEX uq_scans_fridge_confirm_idempotency
  ON public.scans (fridge_id, confirm_idempotency_key)
  WHERE confirm_idempotency_key IS NOT NULL;

CREATE TABLE public.scan_items (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  scan_id uuid NOT NULL REFERENCES public.scans(id) ON DELETE CASCADE,
  line_number integer NOT NULL DEFAULT 1,
  ingredient_id uuid REFERENCES public.ingredients(id) ON DELETE SET NULL,
  raw_name text NOT NULL,
  name text NOT NULL,
  qty_display numeric(14,4),
  unit_display text,
  qty_base numeric(14,4),
  base_unit text,
  conversion_status text NOT NULL DEFAULT 'UNKNOWN',
  expiry_date date,
  expiry_source text NOT NULL DEFAULT 'NONE',
  purchased_at timestamptz,
  location text NOT NULL DEFAULT 'FRIDGE',
  unit_price_vnd bigint,
  price_vnd bigint,
  source_type text NOT NULL,
  match_status text NOT NULL DEFAULT 'UNMATCHED',
  review_status text NOT NULL DEFAULT 'PENDING',
  confidence_score numeric(4,3),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_scan_items_line_pos CHECK (line_number > 0),
  CONSTRAINT chk_scan_items_name_non_empty CHECK (btrim(name) <> ''),
  CONSTRAINT chk_scan_items_qty_display_pos CHECK (qty_display IS NULL OR qty_display > 0),
  CONSTRAINT chk_scan_items_qty_base_pos CHECK (qty_base IS NULL OR qty_base > 0),
  CONSTRAINT chk_scan_items_base_unit CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs')),
  CONSTRAINT chk_scan_items_base_pair CHECK ((qty_base IS NULL) = (base_unit IS NULL)),
  CONSTRAINT chk_scan_items_conv_status CHECK (conversion_status IN ('EXACT', 'ESTIMATED', 'UNKNOWN')),
  CONSTRAINT chk_scan_items_unknown_base CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL)),
  CONSTRAINT chk_scan_items_expiry_source CHECK (expiry_source IN ('LABEL', 'USER_INPUT', 'ESTIMATED', 'NONE')),
  CONSTRAINT chk_scan_items_location CHECK (location IN ('FRIDGE', 'FREEZER', 'PANTRY')),
  CONSTRAINT chk_scan_items_source_type CHECK (source_type IN ('RECEIPT', 'EXPIRY_LABEL', 'PRODUCT_LABEL')),
  CONSTRAINT chk_scan_items_match_status CHECK (match_status IN ('AUTO_MATCHED', 'USER_MATCHED', 'UNMATCHED')),
  CONSTRAINT chk_scan_items_review_status CHECK (review_status IN ('PENDING', 'APPROVED', 'SKIPPED')),
  CONSTRAINT chk_scan_items_confidence CHECK (
    confidence_score IS NULL OR (confidence_score >= 0 AND confidence_score <= 1.0)
  ),
  CONSTRAINT chk_scan_items_prices_non_neg CHECK (
    (unit_price_vnd IS NULL OR unit_price_vnd >= 0)
    AND (price_vnd IS NULL OR price_vnd >= 0)
  )
);

CREATE INDEX idx_scan_items_scan_line
  ON public.scan_items (scan_id, line_number);

CREATE INDEX idx_scan_items_ingredient
  ON public.scan_items (ingredient_id);

CREATE TABLE public.foods (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fridge_id uuid NOT NULL REFERENCES public.fridges(id) ON DELETE CASCADE,
  ingredient_id uuid REFERENCES public.ingredients(id) ON DELETE SET NULL,
  source_scan_item_id uuid UNIQUE REFERENCES public.scan_items(id) ON DELETE SET NULL,
  name text NOT NULL,
  raw_name text,
  fallback_category text NOT NULL DEFAULT 'Khác',
  location text NOT NULL DEFAULT 'FRIDGE',
  initial_qty_display numeric(14,4) NOT NULL,
  qty_display numeric(14,4) NOT NULL,
  unit_display text NOT NULL,
  initial_qty_base numeric(14,4),
  qty_base numeric(14,4),
  base_unit text,
  conversion_status text NOT NULL DEFAULT 'UNKNOWN',
  expiry_date date,
  expiry_source text NOT NULL DEFAULT 'NONE',
  purchased_at timestamptz,
  unit_price_vnd bigint,
  price_vnd bigint,
  settled_value_vnd bigint NOT NULL DEFAULT 0,
  source_type text NOT NULL DEFAULT 'MANUAL',
  status text NOT NULL DEFAULT 'ACTIVE',
  created_by uuid REFERENCES public.profiles(id) ON DELETE SET NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_foods_non_empty_text CHECK (
    btrim(name) <> '' AND btrim(unit_display) <> '' AND btrim(fallback_category) <> ''
  ),
  CONSTRAINT chk_foods_location CHECK (location IN ('FRIDGE', 'FREEZER', 'PANTRY')),
  CONSTRAINT chk_foods_qty_display_range CHECK (initial_qty_display > 0 AND qty_display >= 0),
  CONSTRAINT chk_foods_qty_base_range CHECK (
    (initial_qty_base IS NULL OR initial_qty_base > 0)
    AND (qty_base IS NULL OR qty_base >= 0)
  ),
  CONSTRAINT chk_foods_base_unit CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs')),
  CONSTRAINT chk_foods_conv_status CHECK (conversion_status IN ('EXACT', 'ESTIMATED', 'UNKNOWN')),
  CONSTRAINT chk_foods_unknown_null_base CHECK (
    (conversion_status = 'UNKNOWN') = (qty_base IS NULL AND base_unit IS NULL AND initial_qty_base IS NULL)
  ),
  CONSTRAINT chk_foods_expiry_source CHECK (expiry_source IN ('LABEL', 'USER_INPUT', 'ESTIMATED', 'NONE')),
  CONSTRAINT chk_foods_source_type CHECK (source_type IN ('MANUAL', 'RECEIPT_OCR', 'LABEL_OCR')),
  CONSTRAINT chk_foods_status CHECK (status IN ('ACTIVE', 'CONSUMED', 'DISCARDED')),
  CONSTRAINT chk_foods_status_qty_invariant CHECK (
    (status = 'ACTIVE' AND qty_display > 0 AND (qty_base IS NULL OR qty_base > 0))
    OR (status IN ('CONSUMED', 'DISCARDED') AND qty_display = 0 AND (qty_base IS NULL OR qty_base = 0))
  ),
  CONSTRAINT chk_foods_prices_and_settled CHECK (
    (unit_price_vnd IS NULL OR unit_price_vnd >= 0)
    AND (price_vnd IS NULL OR price_vnd >= 0)
    AND settled_value_vnd >= 0
    AND (price_vnd IS NULL OR settled_value_vnd <= price_vnd)
  )
);

CREATE INDEX idx_foods_active_fefo
  ON public.foods (fridge_id, expiry_date ASC NULLS LAST, created_at ASC, id ASC)
  WHERE status = 'ACTIVE';

CREATE INDEX idx_foods_fridge_status
  ON public.foods (fridge_id, status);

CREATE INDEX idx_foods_active_ingredient_fridge
  ON public.foods (ingredient_id, fridge_id)
  WHERE status = 'ACTIVE';

CREATE INDEX idx_foods_fridge_purchased
  ON public.foods (fridge_id, purchased_at DESC);

-- ============================================================================
-- 4. Recipes, Cooking Sessions, Stock Ledger & Favorites
-- ============================================================================

CREATE TABLE public.recipes (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  name text NOT NULL,
  slug text NOT NULL UNIQUE,
  search_text text NOT NULL,
  description text,
  image_url text,
  category text NOT NULL,
  method text NOT NULL,
  video_id text,
  video_provider text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_recipes_non_empty_fields CHECK (
    btrim(name) <> '' AND btrim(slug) <> '' AND btrim(category) <> '' AND btrim(method) <> ''
  ),
  CONSTRAINT chk_recipes_video_provider CHECK (
    video_provider IS NULL OR video_provider IN ('youtube')
  ),
  CONSTRAINT chk_recipes_video_pair CHECK (
    (video_id IS NULL AND video_provider IS NULL)
    OR (video_id IS NOT NULL AND btrim(video_id) <> '' AND video_provider IS NOT NULL)
  )
);

CREATE INDEX idx_recipes_search_trgm
  ON public.recipes USING gin (search_text extensions.gin_trgm_ops);

CREATE INDEX idx_recipes_category_method
  ON public.recipes (category, method);

CREATE INDEX idx_recipes_reels
  ON public.recipes (created_at DESC)
  WHERE video_id IS NOT NULL;

CREATE TABLE public.recipe_details (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  recipe_id uuid NOT NULL UNIQUE REFERENCES public.recipes(id) ON DELETE CASCADE,
  servings integer,
  time_minutes integer,
  difficulty text NOT NULL,
  video_url text,
  preparation text NOT NULL DEFAULT '',
  instructions jsonb NOT NULL DEFAULT '[]'::jsonb,
  serving_text text NOT NULL DEFAULT '',
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_recipe_details_servings_pos CHECK (servings IS NULL OR servings > 0),
  CONSTRAINT chk_recipe_details_time_pos CHECK (time_minutes IS NULL OR time_minutes > 0),
  CONSTRAINT chk_recipe_details_difficulty CHECK (difficulty IN ('Dễ', 'Trung bình', 'Khó')),
  CONSTRAINT chk_recipe_details_instructions_array CHECK (jsonb_typeof(instructions) = 'array')
);

CREATE TABLE public.recipe_ingredients (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  recipe_id uuid NOT NULL REFERENCES public.recipes(id) ON DELETE CASCADE,
  ingredient_id uuid NOT NULL REFERENCES public.ingredients(id) ON DELETE RESTRICT,
  name text NOT NULL,
  quantity_text text,
  quantity_num numeric(14,4),
  unit_text text,
  qty_base numeric(14,4),
  base_unit text,
  conversion_status text NOT NULL DEFAULT 'UNKNOWN',
  is_estimate boolean NOT NULL DEFAULT false,
  step_group text,
  sort_order integer NOT NULL DEFAULT 0,
  CONSTRAINT chk_recipe_ingredients_name_non_empty CHECK (btrim(name) <> ''),
  CONSTRAINT chk_recipe_ingredients_qty_num_pos CHECK (quantity_num IS NULL OR quantity_num > 0),
  CONSTRAINT chk_recipe_ingredients_qty_base_pos CHECK (qty_base IS NULL OR qty_base > 0),
  CONSTRAINT chk_recipe_ingredients_base_unit CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs')),
  CONSTRAINT chk_recipe_ingredients_base_pair CHECK ((qty_base IS NULL) = (base_unit IS NULL)),
  CONSTRAINT chk_recipe_ingredients_conv_status CHECK (conversion_status IN ('EXACT', 'ESTIMATED', 'UNKNOWN')),
  CONSTRAINT chk_recipe_ingredients_unknown_base CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL)),
  CONSTRAINT chk_recipe_ingredients_estimate_null_qty CHECK (
    NOT is_estimate OR (quantity_num IS NULL AND qty_base IS NULL)
  )
);

CREATE INDEX idx_recipe_ingredients_recipe_order
  ON public.recipe_ingredients (recipe_id, sort_order);

CREATE INDEX idx_recipe_ingredients_ingredient
  ON public.recipe_ingredients (ingredient_id);

CREATE TABLE public.favorites (
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  recipe_id uuid NOT NULL REFERENCES public.recipes(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, recipe_id)
);

CREATE INDEX idx_favorites_recipe
  ON public.favorites (recipe_id);

CREATE TABLE public.cooking_sessions (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fridge_id uuid NOT NULL REFERENCES public.fridges(id) ON DELETE CASCADE,
  recipe_id uuid REFERENCES public.recipes(id) ON DELETE SET NULL,
  actor_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
  servings integer NOT NULL,
  idempotency_key text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_cooking_sessions_servings_pos CHECK (servings > 0),
  CONSTRAINT uq_cooking_sessions_fridge_idempotency UNIQUE (fridge_id, idempotency_key)
);

CREATE INDEX idx_cooking_sessions_fridge_created
  ON public.cooking_sessions (fridge_id, created_at DESC);

CREATE INDEX idx_cooking_sessions_recipe
  ON public.cooking_sessions (recipe_id)
  WHERE recipe_id IS NOT NULL;

CREATE TABLE public.stock_events (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  fridge_id uuid NOT NULL REFERENCES public.fridges(id) ON DELETE CASCADE,
  food_id uuid NOT NULL REFERENCES public.foods(id) ON DELETE CASCADE,
  event_type text NOT NULL,
  delta_qty_display numeric(14,4) NOT NULL,
  unit_display text NOT NULL,
  delta_qty_base numeric(14,4),
  base_unit text,
  delta_value_vnd bigint,
  actor_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
  cooking_session_id uuid REFERENCES public.cooking_sessions(id) ON DELETE SET NULL,
  scan_item_id uuid REFERENCES public.scan_items(id) ON DELETE SET NULL,
  reason text,
  idempotency_key text,
  created_at timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT chk_stock_events_type CHECK (
    event_type IN ('PURCHASE', 'CONSUME', 'DISCARD', 'ADJUSTMENT_IN', 'ADJUSTMENT_OUT')
  ),
  CONSTRAINT chk_stock_events_unit_non_empty CHECK (btrim(unit_display) <> ''),
  CONSTRAINT chk_stock_events_base_unit CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs')),
  CONSTRAINT chk_stock_events_base_pair CHECK ((delta_qty_base IS NULL) = (base_unit IS NULL)),
  CONSTRAINT chk_stock_events_delta_sign CHECK (
    (
      event_type IN ('PURCHASE', 'ADJUSTMENT_IN')
      AND delta_qty_display > 0
      AND (delta_qty_base IS NULL OR delta_qty_base > 0)
    )
    OR (
      event_type IN ('CONSUME', 'DISCARD', 'ADJUSTMENT_OUT')
      AND delta_qty_display < 0
      AND (delta_qty_base IS NULL OR delta_qty_base < 0)
    )
  ),
  CONSTRAINT chk_stock_events_value_non_neg CHECK (delta_value_vnd IS NULL OR delta_value_vnd >= 0)
);

CREATE INDEX idx_stock_events_fridge_created
  ON public.stock_events (fridge_id, created_at DESC);

CREATE INDEX idx_stock_events_food_created
  ON public.stock_events (food_id, created_at DESC);

CREATE INDEX idx_stock_events_fridge_type_created
  ON public.stock_events (fridge_id, event_type, created_at DESC);

CREATE INDEX idx_stock_events_cooking_session
  ON public.stock_events (cooking_session_id)
  WHERE cooking_session_id IS NOT NULL;

CREATE UNIQUE INDEX uq_stock_events_fridge_idempotency
  ON public.stock_events (fridge_id, idempotency_key)
  WHERE idempotency_key IS NOT NULL;

-- ============================================================================
-- 5. Internal Security Tables (private.* — not exposed via PostgREST)
-- ============================================================================

CREATE TABLE private.idempotency_records (
  scope_id uuid NOT NULL,
  operation text NOT NULL,
  idempotency_key text NOT NULL,
  request_hash text NOT NULL,
  response_payload jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (scope_id, operation, idempotency_key)
);

CREATE INDEX idx_idempotency_records_created
  ON private.idempotency_records (created_at);

CREATE TABLE private.invite_join_attempts (
  id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id uuid NOT NULL,
  attempted_at timestamptz NOT NULL DEFAULT now(),
  success boolean NOT NULL
);

CREATE INDEX idx_invite_join_attempts_user_time
  ON private.invite_join_attempts (user_id, attempted_at DESC);

-- ============================================================================
-- 6. Domain Triggers
-- ============================================================================

-- updated_at triggers
CREATE TRIGGER trg_profiles_updated_at BEFORE UPDATE ON public.profiles
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_user_settings_updated_at BEFORE UPDATE ON public.user_settings
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_fridges_updated_at BEFORE UPDATE ON public.fridges
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_ingredients_updated_at BEFORE UPDATE ON public.ingredients
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_foods_updated_at BEFORE UPDATE ON public.foods
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_scans_updated_at BEFORE UPDATE ON public.scans
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_scan_items_updated_at BEFORE UPDATE ON public.scan_items
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_recipes_updated_at BEFORE UPDATE ON public.recipes
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();
CREATE TRIGGER trg_recipe_details_updated_at BEFORE UPDATE ON public.recipe_details
  FOR EACH ROW EXECUTE FUNCTION private.set_updated_at();

-- search_text triggers
CREATE TRIGGER trg_ingredients_search_text BEFORE INSERT OR UPDATE OF name ON public.ingredients
  FOR EACH ROW EXECUTE FUNCTION private.sync_search_text();
CREATE TRIGGER trg_ingredient_aliases_search_text BEFORE INSERT OR UPDATE OF alias_name ON public.ingredient_aliases
  FOR EACH ROW EXECUTE FUNCTION private.sync_search_text();
CREATE TRIGGER trg_recipes_search_text BEFORE INSERT OR UPDATE OF name ON public.recipes
  FOR EACH ROW EXECUTE FUNCTION private.sync_search_text();

-- Auto-create profile, user_settings, and optional signup fridge when auth.users is inserted
CREATE OR REPLACE FUNCTION private.handle_new_user()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_email text;
  v_name text;
  v_avatar text;
  v_fridge_name text;
  v_fridge_id uuid;
BEGIN
  v_email := COALESCE(
    NULLIF(btrim(NEW.email), ''),
    NULLIF(btrim(NEW.raw_user_meta_data->>'email'), ''),
    NEW.id::text || '@no-email.local'
  );
  v_name := COALESCE(
    NULLIF(btrim(NEW.raw_user_meta_data->>'full_name'), ''),
    NULLIF(btrim(NEW.raw_user_meta_data->>'name'), ''),
    ''
  );
  v_avatar := NULLIF(btrim(NEW.raw_user_meta_data->>'avatar_url'), '');

  INSERT INTO public.profiles (id, email, name, avatar_url)
  VALUES (NEW.id, v_email, v_name, v_avatar)
  ON CONFLICT (id) DO NOTHING;

  INSERT INTO public.user_settings (user_id)
  VALUES (NEW.id)
  ON CONFLICT (user_id) DO NOTHING;

  v_fridge_name := NULLIF(btrim(NEW.raw_user_meta_data->>'fridge_name'), '');
  IF v_fridge_name IS NOT NULL THEN
    INSERT INTO public.fridges (owner_id, name)
    VALUES (NEW.id, left(v_fridge_name, 100))
    RETURNING id INTO v_fridge_id;

    INSERT INTO public.fridge_members (fridge_id, user_id, role, invited_by)
    VALUES (v_fridge_id, NEW.id, 'OWNER', NEW.id);

    UPDATE public.user_settings
    SET active_fridge_id = v_fridge_id
    WHERE user_id = NEW.id;
  END IF;

  RETURN NEW;
END;
$$;

CREATE TRIGGER on_auth_user_created
  AFTER INSERT ON auth.users
  FOR EACH ROW EXECUTE FUNCTION private.handle_new_user();

-- Prevent removing or demoting the last OWNER of an existing fridge
CREATE OR REPLACE FUNCTION private.guard_last_owner()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
BEGIN
  IF (TG_OP = 'DELETE' AND OLD.role = 'OWNER')
     OR (TG_OP = 'UPDATE' AND OLD.role = 'OWNER' AND NEW.role <> 'OWNER') THEN
    -- Serialize concurrent owner removals/demotions; returns 0 rows on parent fridge CASCADE delete
    PERFORM 1
    FROM public.fridges f
    WHERE f.id = OLD.fridge_id
    FOR UPDATE;

    IF NOT FOUND THEN
      IF TG_OP = 'DELETE' THEN
        RETURN OLD;
      END IF;
      RETURN NEW;
    END IF;

    IF NOT EXISTS (
      SELECT 1
      FROM public.fridge_members fm
      WHERE fm.fridge_id = OLD.fridge_id
        AND fm.role = 'OWNER'
    ) THEN
      RAISE EXCEPTION 'CANNOT_REMOVE_LAST_OWNER';
    END IF;
  END IF;

  IF TG_OP = 'DELETE' THEN
    RETURN OLD;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_fridge_members_guard_last_owner
  AFTER UPDATE OR DELETE ON public.fridge_members
  FOR EACH ROW EXECUTE FUNCTION private.guard_last_owner();

-- Keep fridges.owner_id synced with an active OWNER when the current owner_id leaves or is demoted
CREATE OR REPLACE FUNCTION private.sync_fridge_owner()
RETURNS trigger
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_next_owner_id uuid;
BEGIN
  IF TG_OP = 'DELETE'
     OR (TG_OP = 'UPDATE' AND OLD.role = 'OWNER' AND NEW.role <> 'OWNER') THEN
    PERFORM 1
    FROM public.fridges f
    WHERE f.id = OLD.fridge_id
      AND f.owner_id = OLD.user_id
    FOR UPDATE;

    IF FOUND THEN
      SELECT fm.user_id
      INTO v_next_owner_id
      FROM public.fridge_members fm
      WHERE fm.fridge_id = OLD.fridge_id
        AND fm.role = 'OWNER'
      ORDER BY fm.joined_at ASC, fm.user_id ASC
      LIMIT 1;

      IF v_next_owner_id IS NOT NULL THEN
        UPDATE public.fridges
        SET owner_id = v_next_owner_id
        WHERE id = OLD.fridge_id
          AND owner_id = OLD.user_id;
      END IF;
    END IF;
  END IF;

  IF TG_OP = 'DELETE' THEN
    RETURN OLD;
  END IF;
  RETURN NEW;
END;
$$;

CREATE TRIGGER trg_fridge_members_sync_owner
  AFTER UPDATE OR DELETE ON public.fridge_members
  FOR EACH ROW EXECUTE FUNCTION private.sync_fridge_owner();
