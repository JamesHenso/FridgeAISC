-- 20261118000001_init_extensions_and_schemas.sql
-- Phase 3: Schemas, PostgreSQL extensions, and shared trigger helpers for FridgeWise v1.

CREATE SCHEMA IF NOT EXISTS extensions;
CREATE SCHEMA IF NOT EXISTS private;

-- Restrict private schema objects; USAGE is granted selectively in migration 000003 ONLY so
-- RLS policies on public tables can invoke private.is_fridge_member / private.has_fridge_role.
-- PostgREST never exposes schema `private` via Data API.
REVOKE ALL ON SCHEMA private FROM PUBLIC;
REVOKE ALL ON SCHEMA private FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA private REVOKE ALL ON TABLES FROM PUBLIC, anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA private REVOKE ALL ON FUNCTIONS FROM PUBLIC, anon, authenticated;

-- Enable required extensions inside dedicated extensions schema.
CREATE EXTENSION IF NOT EXISTS pgcrypto WITH SCHEMA extensions;
CREATE EXTENSION IF NOT EXISTS pg_trgm WITH SCHEMA extensions;
CREATE EXTENSION IF NOT EXISTS unaccent WITH SCHEMA extensions;

GRANT USAGE ON SCHEMA extensions TO anon, authenticated, service_role;

-- Generic updated_at trigger function.
CREATE OR REPLACE FUNCTION private.set_updated_at()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
  NEW.updated_at := now();
  RETURN NEW;
END;
$$;

-- Trigger function maintaining normalized Vietnamese accent-stripped search_text
-- (avoids STABLE unaccent() inside stored generated columns or index expressions).
CREATE OR REPLACE FUNCTION private.sync_search_text()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = ''
AS $$
DECLARE
  v_source text;
BEGIN
  IF TG_TABLE_NAME = 'ingredient_aliases' THEN
    v_source := COALESCE(NEW.alias_name, '');
  ELSE
    v_source := COALESCE(NEW.name, '');
  END IF;

  NEW.search_text := btrim(
    regexp_replace(
      lower(
        replace(
          replace(
            extensions.unaccent('extensions.unaccent'::regdictionary, btrim(v_source)),
            'đ',
            'd'
          ),
          'Đ',
          'd'
        )
      ),
      '\s+',
      ' ',
      'g'
    )
  );

  RETURN NEW;
END;
$$;
