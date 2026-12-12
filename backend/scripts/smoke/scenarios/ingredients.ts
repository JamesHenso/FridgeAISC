import { apiCall, expect, expectError, expectStatus, expectSuccess } from '../lib/recorder.js';
import type { SmokeScenario } from '../lib/types.js';

interface IngredientSearchItem {
  id: string;
  name: string;
  category: string;
}

function stripAccents(value: string): string {
  return value
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/đ/g, 'd');
}

const scenario: SmokeScenario = {
  name: 'ingredients',
  feature: 'F21',

  async run(ctx) {
    await ctx.rec.step(
      'I1',
      'F21',
      'smoke',
      'GET /ingredients?q=ca chua finds tomato',
      async () => {
        const res = await ctx.api('GET', '/ingredients', {
          token: ctx.session.accessToken,
          query: { q: 'ca chua' },
        });
        expectStatus(res, 200);
        const items = expectSuccess<IngredientSearchItem[]>(res) ?? [];
        const hit = items.find((item) => stripAccents(item.name).includes('ca chua'));
        expect(hit !== undefined, `tomato matched (got ${items.length} rows)`);
        return apiCall(res, `${items.length} rows, matched "${hit?.name}"`);
      },
    );

    await ctx.rec.step('I2', 'F21', 'smoke', 'limit over max (999) -> 400', async () => {
      const res = await ctx.api('GET', '/ingredients', {
        token: ctx.session.accessToken,
        query: { q: 'ca', limit: 999 },
      });
      expectStatus(res, 400);
      expectError(res, 'VALIDATION_ERROR');
      return apiCall(res);
    });

    await ctx.rec.step('I3', 'F21', 'smoke', 'empty q -> 200', async () => {
      const res = await ctx.api('GET', '/ingredients', {
        token: ctx.session.accessToken,
        query: { q: '' },
      });
      expectStatus(res, 200);
      expectSuccess<IngredientSearchItem[]>(res);
      return apiCall(res);
    });
  },
};

export default scenario;
