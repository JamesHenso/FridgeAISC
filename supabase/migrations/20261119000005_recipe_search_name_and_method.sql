-- F15 Recipe Search: keep one normalized, indexed search field for both recipe
-- name and cooking method. Existing rows are backfilled by re-firing the trigger.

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
  ELSIF TG_TABLE_NAME = 'recipes' THEN
    v_source := concat_ws(' ', NULLIF(btrim(NEW.name), ''), NULLIF(btrim(NEW.method), ''));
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

DROP TRIGGER IF EXISTS trg_recipes_search_text ON public.recipes;
CREATE TRIGGER trg_recipes_search_text
  BEFORE INSERT OR UPDATE OF name, method ON public.recipes
  FOR EACH ROW EXECUTE FUNCTION private.sync_search_text();

UPDATE public.recipes SET name = name;
