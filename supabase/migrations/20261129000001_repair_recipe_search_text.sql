-- Repair catalogs that still contain name-only search_text after the original F15 migration.
CREATE OR REPLACE FUNCTION private.recipe_search_text(p_name text, p_method text)
RETURNS text
LANGUAGE sql
STABLE
SET search_path = ''
AS $$
  SELECT btrim(regexp_replace(
    lower(translate(
      extensions.unaccent(
        'extensions.unaccent'::regdictionary,
        concat_ws(' ', NULLIF(btrim(p_name), ''), NULLIF(btrim(p_method), ''))
      ),
      'đĐ', 'dd'
    )),
    '\s+', ' ', 'g'
  ));
$$;

GRANT EXECUTE ON FUNCTION private.recipe_search_text(text, text) TO service_role;

CREATE OR REPLACE FUNCTION private.sync_recipe_search_text()
RETURNS trigger
LANGUAGE plpgsql
SET search_path = ''
AS $$
BEGIN
  NEW.search_text := private.recipe_search_text(NEW.name, NEW.method);
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_recipes_search_text ON public.recipes;
CREATE TRIGGER trg_recipes_search_text
  BEFORE INSERT OR UPDATE OF name, method, search_text ON public.recipes
  FOR EACH ROW EXECUTE FUNCTION private.sync_recipe_search_text();

UPDATE public.recipes
SET search_text = private.recipe_search_text(name, method)
WHERE search_text IS DISTINCT FROM private.recipe_search_text(name, method);
