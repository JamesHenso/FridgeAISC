import { randomUUID } from 'node:crypto';
import { expect, expectStatus, pgCall } from '../lib/recorder.js';
import { postgrest, rpc } from '../lib/supabase.js';
import type { SmokeScenario } from '../lib/types.js';

interface RecipeRow {
  id: string;
  name?: string;
  category?: string | null;
}

interface AvailabilityResult {
  fridge_status?: string;
  fridge_id?: string | null;
  evaluated_on?: string;
  summary?: Record<string, unknown>;
  items?: unknown[];
}

function contentRangeTotal(headers: Record<string, string>): number | undefined {
  const range = headers['content-range'];
  if (!range) return undefined;
  const total = Number.parseInt(range.split('/')[1] ?? '', 10);
  return Number.isFinite(total) ? total : undefined;
}

const scenario: SmokeScenario = {
  name: 'recipes-dataset',
  feature: 'F15/F16/F20',

  async run(ctx) {
    const token = ctx.session.accessToken;

    let recipeTotal: number | undefined;
    await ctx.rec.step(
      'R1',
      'F15',
      'smoke',
      'recipes count > 0 (Prefer: count=exact)',
      async () => {
        const res = await postgrest<RecipeRow[]>(
          ctx.supa,
          token,
          'GET',
          '/recipes?select=id&limit=1',
          undefined,
          { Prefer: 'count=exact' },
        );
        // PostgREST answers 206 Partial Content when the range is partial
        // (limit < total); both carry Content-Range "<from>-<to>/<total>".
        expectStatus(res, [200, 206]);
        recipeTotal = contentRangeTotal(res.headers);
        expect((recipeTotal ?? 0) > 0, 'recipe count > 0');
        if (ctx.config.expectRecipes !== undefined) {
          expect(
            recipeTotal === ctx.config.expectRecipes,
            `expected ${ctx.config.expectRecipes}, got ${recipeTotal}`,
          );
        }
        return pgCall('GET', '/recipes?select=id&limit=1', res);
      },
    );

    await ctx.rec.step('R2', 'F15', 'smoke', 'distinct categories > 0', async () => {
      const res = await postgrest<{ category: string | null }[]>(
        ctx.supa,
        token,
        'GET',
        '/recipes?select=category&limit=5000',
      );
      expectStatus(res, 200);
      const categories = new Set(
        (res.json ?? []).map((row) => row.category?.trim()).filter((c): c is string => Boolean(c)),
      );
      expect(categories.size > 0, 'categories > 0');
      if (ctx.config.expectCategories !== undefined) {
        expect(
          categories.size === ctx.config.expectCategories,
          `expected ${ctx.config.expectCategories}, got ${categories.size}`,
        );
      }
      return {
        call: {
          status: res.status,
          requestId: '-',
          method: 'GET',
          path: 'PostgREST /recipes?select=category',
        },
        note: `${recipeTotal ?? '?'} recipes, ${categories.size} categories`,
      };
    });

    await ctx.rec.step(
      'R3',
      'F15',
      'smoke',
      'search "hap" like the app (search_text ilike) > 0',
      async () => {
        const res = await postgrest<RecipeRow[]>(
          ctx.supa,
          token,
          'GET',
          '/recipes?select=id,name,method&search_text=ilike.*hap*&order=name.asc,id.asc&limit=10',
        );
        expectStatus(res, 200);
        expect((res.json ?? []).length > 0, 'search_text "hap" returned rows');
        return {
          call: {
            status: res.status,
            requestId: '-',
            method: 'GET',
            path: 'PostgREST /recipes?search_text=ilike.*hap*',
          },
          note: `${(res.json ?? []).length} row(s): ${(res.json ?? [])
            .slice(0, 3)
            .map((r) => r.name)
            .join(', ')}`,
        };
      },
    );

    await ctx.rec.step(
      'R4',
      'F16',
      'smoke',
      'RPC get_recipe_availability(p_recipe_id) -> 200 OK/NO_ACTIVE_FRIDGE shape',
      async () => {
        const recipeId = await firstRecipeId(ctx);
        const res = await rpc<AvailabilityResult>(ctx.supa, token, 'get_recipe_availability', {
          p_recipe_id: recipeId,
        });
        expectStatus(res, 200);
        const body = res.json ?? {};
        expect(
          body.fridge_status === 'OK' || body.fridge_status === 'NO_ACTIVE_FRIDGE',
          `fridge_status=${body.fridge_status}`,
        );
        expect(body.summary !== undefined && Array.isArray(body.items), 'summary + items present');
        return {
          call: {
            status: res.status,
            requestId: '-',
            method: 'POST',
            path: 'PostgREST /rpc/get_recipe_availability',
          },
          note: `fridge_status=${body.fridge_status}`,
        };
      },
    );

    await ctx.rec.step(
      'R5',
      'F16',
      'smoke',
      'RPC with random non-member fridge -> error (SQL raises FORBIDDEN)',
      async () => {
        const recipeId = await firstRecipeId(ctx);
        const res = await rpc<Record<string, unknown>>(ctx.supa, token, 'get_recipe_availability', {
          p_recipe_id: recipeId,
          p_fridge_id: randomUUID(),
        });
        // The function raises EXCEPTION 'FORBIDDEN' before returning; PostgREST
        // surfaces it as an error response (HTTP >= 400) carrying the message.
        const text = JSON.stringify(res.json ?? {});
        expect(
          res.status >= 400 && text.includes('FORBIDDEN'),
          `expected FORBIDDEN error, got ${res.status} ${text.slice(0, 120)}`,
        );
        return {
          call: {
            status: res.status,
            requestId: '-',
            method: 'POST',
            path: 'PostgREST /rpc/get_recipe_availability',
          },
          note: `non-member fridge -> ${res.status}`,
        };
      },
    );
  },
};

async function firstRecipeId(ctx: Parameters<SmokeScenario['run']>[0]): Promise<string> {
  const res = await postgrest<RecipeRow[]>(
    ctx.supa,
    ctx.session.accessToken,
    'GET',
    '/recipes?select=id&order=name.asc&limit=1',
  );
  const id = res.json?.[0]?.id;
  if (!id) throw new Error('no recipe rows to pick for RPC');
  return id;
}

export default scenario;
