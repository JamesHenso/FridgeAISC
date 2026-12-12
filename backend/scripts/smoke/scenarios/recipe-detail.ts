import { randomUUID } from 'node:crypto';
import { expect, expectStatus, pgCall } from '../lib/recorder.js';
import { postgrest, rpc } from '../lib/supabase.js';
import type { SmokeScenario } from '../lib/types.js';

/**
 * FW-F16-C — chi tiết công thức (read-only qua PostgREST + RPC người dùng).
 * Công thức cố định "Miến gà trộn" (khớp live test Android):
 * 12 dòng nguyên liệu, khẩu phần gốc 2, hướng dẫn trong recipe_details.instructions.
 */
const RECIPE_ID = '00c96c89-cbe0-4c78-9e17-838eb97e013b';
const RECIPE_NAME = 'Miến gà trộn';
const BASE_SERVINGS = 2;

interface RecipeRow {
  id: string;
  name: string;
  category: string | null;
  recipe_details:
    | { servings: number | null; instructions: unknown }
    | { servings: number | null; instructions: unknown }[]
    | null;
}

interface IngredientRow {
  id: string;
  name: string;
  quantity_num: number | null;
  qty_base: number | null;
  base_unit: string | null;
  is_estimate: boolean;
}

interface AvailabilityItem {
  recipe_ingredient_id: string;
  availability: string;
  required_qty_base: number | null;
}

interface AvailabilityResult {
  fridge_status?: string;
  summary?: Record<string, unknown>;
  items?: AvailabilityItem[];
}

const scenario: SmokeScenario = {
  name: 'recipe-detail',
  feature: 'F16',

  async run(ctx) {
    const token = ctx.session.accessToken;

    await ctx.rec.step(
      'D1',
      'F16',
      'smoke',
      'recipe row + recipe_details (servings, instructions) non-empty',
      async () => {
        const res = await postgrest<RecipeRow[]>(
          ctx.supa,
          token,
          'GET',
          `/recipes?select=id,name,category,recipe_details(servings,instructions)&id=eq.${RECIPE_ID}`,
        );
        expectStatus(res, 200);
        const row = res.json?.[0];
        expect(row !== undefined && row.name === RECIPE_NAME, `recipe ${RECIPE_NAME}`);
        const details = Array.isArray(row?.recipe_details)
          ? row?.recipe_details[0]
          : row?.recipe_details;
        expect(details?.servings === BASE_SERVINGS, `servings=${details?.servings}`);
        const steps = details?.instructions;
        expect(Array.isArray(steps) && steps.length > 0, 'instructions non-empty');
        return pgCall('GET', `/recipes?id=eq.${RECIPE_ID}&select=...,recipe_details(...)`, res);
      },
    );

    await ctx.rec.step(
      'D2',
      'F16',
      'smoke',
      'recipe_ingredients rows non-empty, numeric where expected',
      async () => {
        const res = await postgrest<IngredientRow[]>(
          ctx.supa,
          token,
          'GET',
          `/recipe_ingredients?select=id,name,quantity_num,qty_base,base_unit,is_estimate&recipe_id=eq.${RECIPE_ID}&order=sort_order`,
        );
        expectStatus(res, 200);
        const rows = res.json ?? [];
        expect(rows.length === 12, `12 lines, got ${rows.length}`);
        const numeric = rows.filter((r) => !r.is_estimate && r.qty_base !== null);
        expect(numeric.length >= 4, `>=4 numeric qty_base lines, got ${numeric.length}`);
        expect(
          numeric.every((r) => typeof r.qty_base === 'number' && r.qty_base > 0 && !!r.base_unit),
          'numeric qty_base > 0 with base_unit',
        );
        expect(
          rows.some((r) => r.is_estimate),
          'at least one is_estimate line',
        );
        return {
          call: {
            status: res.status,
            requestId: '-',
            method: 'GET',
            path: 'PostgREST /recipe_ingredients?recipe_id=eq.…',
          },
          note: `${rows.length} lines, ${numeric.length} numeric`,
        };
      },
    );

    await ctx.rec.step(
      'D3',
      'F16',
      'smoke',
      'RPC servings=2x base -> required_qty_base doubles on numeric lines',
      async () => {
        const base = await rpc<AvailabilityResult>(ctx.supa, token, 'get_recipe_availability', {
          p_recipe_id: RECIPE_ID,
          p_servings: BASE_SERVINGS,
        });
        expectStatus(base, 200);
        const doubled = await rpc<AvailabilityResult>(ctx.supa, token, 'get_recipe_availability', {
          p_recipe_id: RECIPE_ID,
          p_servings: BASE_SERVINGS * 2,
        });
        expectStatus(doubled, 200);
        const baseItems = new Map(
          (base.json?.items ?? []).map((i) => [i.recipe_ingredient_id, i.required_qty_base]),
        );
        const checked = (doubled.json?.items ?? []).filter(
          (i) => baseItems.get(i.recipe_ingredient_id) != null && i.required_qty_base != null,
        );
        expect(checked.length >= 4, `>=4 numeric lines compared, got ${checked.length}`);
        expect(
          checked.every(
            (i) =>
              Math.abs(
                (i.required_qty_base ?? 0) - 2 * (baseItems.get(i.recipe_ingredient_id) ?? 0),
              ) < 0.0001,
          ),
          'required_qty_base = 2x base for every numeric line',
        );
        return {
          call: {
            status: doubled.status,
            requestId: '-',
            method: 'POST',
            path: 'PostgREST /rpc/get_recipe_availability',
          },
          note: `${checked.length} numeric lines doubled, fridge_status=${doubled.json?.fridge_status}`,
        };
      },
    );

    await ctx.rec.step('D4', 'F16', 'smoke', 'RPC p_servings=0 -> INVALID_SERVINGS', async () => {
      const res = await rpc<Record<string, unknown>>(ctx.supa, token, 'get_recipe_availability', {
        p_recipe_id: RECIPE_ID,
        p_servings: 0,
      });
      const text = JSON.stringify(res.json ?? {});
      expect(
        res.status >= 400 && text.includes('INVALID_SERVINGS'),
        `expected INVALID_SERVINGS, got ${res.status} ${text.slice(0, 120)}`,
      );
      return {
        call: {
          status: res.status,
          requestId: '-',
          method: 'POST',
          path: 'PostgREST /rpc/get_recipe_availability',
        },
        note: `p_servings=0 -> ${res.status}`,
      };
    });

    await ctx.rec.step(
      'D5',
      'F16',
      'smoke',
      'RPC random recipe uuid -> RECIPE_NOT_FOUND',
      async () => {
        const res = await rpc<Record<string, unknown>>(ctx.supa, token, 'get_recipe_availability', {
          p_recipe_id: randomUUID(),
        });
        const text = JSON.stringify(res.json ?? {});
        expect(
          res.status >= 400 && text.includes('RECIPE_NOT_FOUND'),
          `expected RECIPE_NOT_FOUND, got ${res.status} ${text.slice(0, 120)}`,
        );
        return {
          call: {
            status: res.status,
            requestId: '-',
            method: 'POST',
            path: 'PostgREST /rpc/get_recipe_availability',
          },
          note: `random recipe -> ${res.status}`,
        };
      },
    );
  },
};

export default scenario;
