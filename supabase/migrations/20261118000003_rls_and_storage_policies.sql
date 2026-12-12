-- 20261118000003_rls_and_storage_policies.sql
-- Phase 3: Private security helpers, column-level security on fridges, RLS policies, and Storage bucket 'receipts'.

-- ============================================================================
-- 1. Private Security Helpers (non-recursive membership & role checks)
-- ============================================================================

CREATE OR REPLACE FUNCTION private.is_fridge_member(p_fridge_id uuid)
RETURNS boolean
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = ''
AS $$
  SELECT EXISTS (
    SELECT 1
    FROM public.fridge_members fm
    WHERE fm.fridge_id = p_fridge_id
      AND fm.user_id = (SELECT auth.uid())
  );
$$;

CREATE OR REPLACE FUNCTION private.has_fridge_role(p_fridge_id uuid, p_roles text[])
RETURNS boolean
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = ''
AS $$
  SELECT EXISTS (
    SELECT 1
    FROM public.fridge_members fm
    WHERE fm.fridge_id = p_fridge_id
      AND fm.user_id = (SELECT auth.uid())
      AND fm.role = ANY(p_roles)
  );
$$;

GRANT USAGE ON SCHEMA private TO authenticated, service_role;
REVOKE ALL ON ALL TABLES IN SCHEMA private FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION private.is_fridge_member(uuid) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION private.has_fridge_role(uuid, text[]) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION private.is_fridge_member(uuid) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION private.has_fridge_role(uuid, text[]) TO authenticated, service_role;

-- ============================================================================
-- 2. Enable RLS on all 16 public.* and 2 private.* tables
-- ============================================================================

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fridges ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.fridge_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ingredients ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.ingredient_aliases ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.unit_conversions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.foods ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.scans ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.scan_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.recipes ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.recipe_details ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.recipe_ingredients ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.favorites ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.cooking_sessions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stock_events ENABLE ROW LEVEL SECURITY;

ALTER TABLE private.idempotency_records ENABLE ROW LEVEL SECURITY;
ALTER TABLE private.invite_join_attempts ENABLE ROW LEVEL SECURITY;

-- ============================================================================
-- 3. Strict Table & Column Grants (defense-in-depth alongside RLS)
-- ============================================================================

REVOKE ALL ON ALL TABLES IN SCHEMA public FROM PUBLIC, anon, authenticated;

-- Read-only catalog tables for authenticated users
GRANT SELECT ON public.ingredients TO authenticated;
GRANT SELECT ON public.ingredient_aliases TO authenticated;
GRANT SELECT ON public.unit_conversions TO authenticated;
GRANT SELECT ON public.recipes TO authenticated;
GRANT SELECT ON public.recipe_details TO authenticated;
GRANT SELECT ON public.recipe_ingredients TO authenticated;

-- Profiles: co-members read via get_fridge_members RPC; owner can select/update name & avatar_url
GRANT SELECT, UPDATE (name, avatar_url) ON public.profiles TO authenticated;

-- User settings: own row read/insert/update
GRANT SELECT, INSERT, UPDATE ON public.user_settings TO authenticated;

-- Fridges: column-level REVOKE prevents SELECT */invite_code leak; read invite_code only via get_fridge_invite_code RPC
GRANT SELECT (id, owner_id, name, created_at, updated_at) ON public.fridges TO authenticated;
GRANT UPDATE (name) ON public.fridges TO authenticated;
GRANT DELETE ON public.fridges TO authenticated;

-- Fridge members: inserts only via create_fridge / join_fridge_by_invite_code RPCs
GRANT SELECT, UPDATE (role), DELETE ON public.fridge_members TO authenticated;

-- Inventory, ledger & cooking sessions: read-only to members; all writes go through SECURITY DEFINER RPCs
GRANT SELECT ON public.foods TO authenticated;
GRANT SELECT ON public.stock_events TO authenticated;
GRANT SELECT ON public.cooking_sessions TO authenticated;

-- OCR drafts & Favorites
GRANT SELECT, INSERT, UPDATE, DELETE ON public.scans TO authenticated;
GRANT SELECT, INSERT, UPDATE, DELETE ON public.scan_items TO authenticated;
GRANT SELECT, INSERT, DELETE ON public.favorites TO authenticated;

-- Service role full access for backend/admin maintenance
GRANT ALL ON ALL TABLES IN SCHEMA public TO service_role;

-- ============================================================================
-- 4. RLS Policies per Table
-- ============================================================================

-- Catalog (read-only for authenticated)
CREATE POLICY ingredients_select_authenticated
  ON public.ingredients FOR SELECT TO authenticated
  USING (true);

CREATE POLICY ingredient_aliases_select_authenticated
  ON public.ingredient_aliases FOR SELECT TO authenticated
  USING (true);

CREATE POLICY unit_conversions_select_authenticated
  ON public.unit_conversions FOR SELECT TO authenticated
  USING (true);

CREATE POLICY recipes_select_authenticated
  ON public.recipes FOR SELECT TO authenticated
  USING (true);

CREATE POLICY recipe_details_select_authenticated
  ON public.recipe_details FOR SELECT TO authenticated
  USING (true);

CREATE POLICY recipe_ingredients_select_authenticated
  ON public.recipe_ingredients FOR SELECT TO authenticated
  USING (true);

-- Profiles
CREATE POLICY profiles_select_own
  ON public.profiles FOR SELECT TO authenticated
  USING ((SELECT auth.uid()) = id);

CREATE POLICY profiles_update_own
  ON public.profiles FOR UPDATE TO authenticated
  USING ((SELECT auth.uid()) = id)
  WITH CHECK ((SELECT auth.uid()) = id);

-- User Settings
CREATE POLICY user_settings_select_own
  ON public.user_settings FOR SELECT TO authenticated
  USING ((SELECT auth.uid()) = user_id);

CREATE POLICY user_settings_insert_own
  ON public.user_settings FOR INSERT TO authenticated
  WITH CHECK (
    (SELECT auth.uid()) = user_id
    AND (active_fridge_id IS NULL OR private.is_fridge_member(active_fridge_id))
  );

CREATE POLICY user_settings_update_own
  ON public.user_settings FOR UPDATE TO authenticated
  USING ((SELECT auth.uid()) = user_id)
  WITH CHECK (
    (SELECT auth.uid()) = user_id
    AND (active_fridge_id IS NULL OR private.is_fridge_member(active_fridge_id))
  );

-- Fridges
CREATE POLICY fridges_select_member
  ON public.fridges FOR SELECT TO authenticated
  USING (private.is_fridge_member(id));

CREATE POLICY fridges_update_owner
  ON public.fridges FOR UPDATE TO authenticated
  USING (private.has_fridge_role(id, ARRAY['OWNER']))
  WITH CHECK (private.has_fridge_role(id, ARRAY['OWNER']));

CREATE POLICY fridges_delete_owner
  ON public.fridges FOR DELETE TO authenticated
  USING (private.has_fridge_role(id, ARRAY['OWNER']));

-- Fridge Members
CREATE POLICY fridge_members_select_member
  ON public.fridge_members FOR SELECT TO authenticated
  USING (private.is_fridge_member(fridge_id));

CREATE POLICY fridge_members_update_owner
  ON public.fridge_members FOR UPDATE TO authenticated
  USING (private.has_fridge_role(fridge_id, ARRAY['OWNER']))
  WITH CHECK (private.has_fridge_role(fridge_id, ARRAY['OWNER']));

CREATE POLICY fridge_members_delete_owner_or_self
  ON public.fridge_members FOR DELETE TO authenticated
  USING (
    private.has_fridge_role(fridge_id, ARRAY['OWNER'])
    OR user_id = (SELECT auth.uid())
  );

-- Foods, Stock Events, Cooking Sessions (read-only via RLS; writes via atomic RPCs only)
CREATE POLICY foods_select_member
  ON public.foods FOR SELECT TO authenticated
  USING (private.is_fridge_member(fridge_id));

CREATE POLICY stock_events_select_member
  ON public.stock_events FOR SELECT TO authenticated
  USING (private.is_fridge_member(fridge_id));

CREATE POLICY cooking_sessions_select_member
  ON public.cooking_sessions FOR SELECT TO authenticated
  USING (private.is_fridge_member(fridge_id));

-- Scans (block client from self-setting status = 'CONFIRMED')
CREATE POLICY scans_select_member
  ON public.scans FOR SELECT TO authenticated
  USING (private.is_fridge_member(fridge_id));

CREATE POLICY scans_insert_writer
  ON public.scans FOR INSERT TO authenticated
  WITH CHECK (
    private.has_fridge_role(fridge_id, ARRAY['OWNER', 'EDITOR'])
    AND created_by = (SELECT auth.uid())
    AND status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW')
  );

CREATE POLICY scans_update_writer
  ON public.scans FOR UPDATE TO authenticated
  USING (
    private.has_fridge_role(fridge_id, ARRAY['OWNER', 'EDITOR'])
    AND status <> 'CONFIRMED'
  )
  WITH CHECK (
    private.has_fridge_role(fridge_id, ARRAY['OWNER', 'EDITOR'])
    AND status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW', 'FAILED', 'CANCELLED')
  );

CREATE POLICY scans_delete_writer
  ON public.scans FOR DELETE TO authenticated
  USING (
    private.has_fridge_role(fridge_id, ARRAY['OWNER', 'EDITOR'])
    AND status <> 'CONFIRMED'
  );

-- Scan Items (only mutable while parent scan is still a draft)
CREATE POLICY scan_items_select_member
  ON public.scan_items FOR SELECT TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.scans s
      WHERE s.id = scan_id
        AND private.is_fridge_member(s.fridge_id)
    )
  );

CREATE POLICY scan_items_insert_writer
  ON public.scan_items FOR INSERT TO authenticated
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.scans s
      WHERE s.id = scan_id
        AND private.has_fridge_role(s.fridge_id, ARRAY['OWNER', 'EDITOR'])
        AND s.status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW')
    )
  );

CREATE POLICY scan_items_update_writer
  ON public.scan_items FOR UPDATE TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.scans s
      WHERE s.id = scan_id
        AND private.has_fridge_role(s.fridge_id, ARRAY['OWNER', 'EDITOR'])
        AND s.status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW')
    )
  )
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.scans s
      WHERE s.id = scan_id
        AND private.has_fridge_role(s.fridge_id, ARRAY['OWNER', 'EDITOR'])
        AND s.status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW')
    )
  );

CREATE POLICY scan_items_delete_writer
  ON public.scan_items FOR DELETE TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.scans s
      WHERE s.id = scan_id
        AND private.has_fridge_role(s.fridge_id, ARRAY['OWNER', 'EDITOR'])
        AND s.status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW')
    )
  );

-- Favorites
CREATE POLICY favorites_select_own
  ON public.favorites FOR SELECT TO authenticated
  USING ((SELECT auth.uid()) = user_id);

CREATE POLICY favorites_insert_own
  ON public.favorites FOR INSERT TO authenticated
  WITH CHECK ((SELECT auth.uid()) = user_id);

CREATE POLICY favorites_delete_own
  ON public.favorites FOR DELETE TO authenticated
  USING ((SELECT auth.uid()) = user_id);

-- ============================================================================
-- 5. Storage Bucket 'receipts' & Object Policies
-- ============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
  'receipts',
  'receipts',
  false,
  10485760,
  ARRAY['image/jpeg', 'image/png', 'image/webp']
)
ON CONFLICT (id) DO UPDATE
SET public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

CREATE POLICY receipts_select_member
  ON storage.objects FOR SELECT TO authenticated
  USING (
    bucket_id = 'receipts'
    AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    AND private.is_fridge_member(((storage.foldername(name))[1])::uuid)
  );

CREATE POLICY receipts_insert_writer
  ON storage.objects FOR INSERT TO authenticated
  WITH CHECK (
    bucket_id = 'receipts'
    AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    AND private.has_fridge_role(((storage.foldername(name))[1])::uuid, ARRAY['OWNER', 'EDITOR'])
  );

CREATE POLICY receipts_delete_writer
  ON storage.objects FOR DELETE TO authenticated
  USING (
    bucket_id = 'receipts'
    AND (storage.foldername(name))[1] ~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'
    AND private.has_fridge_role(((storage.foldername(name))[1])::uuid, ARRAY['OWNER', 'EDITOR'])
  );
