import { randomUUID } from 'node:crypto';
import { apiCall, expect, expectError, expectStatus, expectSuccess } from '../lib/recorder.js';
import type { SmokeContext, SmokeScenario } from '../lib/types.js';

function activeFridge(ctx: SmokeContext): string {
  if (!ctx.activeFridgeId) {
    throw new Error('no active_fridge_id on the test account — cannot run scans scenario');
  }
  return ctx.activeFridgeId;
}

const scenario: SmokeScenario = {
  name: 'scans',
  feature: 'F11-F15',

  async run(ctx) {
    const fridgeId = activeFridge(ctx);

    await ctx.rec.step(
      'S1',
      'F11-F15',
      'smoke',
      'GET /fridges/:id/scans?limit=5 -> 200 list',
      async () => {
        const res = await ctx.api('GET', `/fridges/${fridgeId}/scans`, {
          token: ctx.session.accessToken,
          query: { limit: 5 },
        });
        expectStatus(res, 200);
        const items = expectSuccess<unknown[]>(res) ?? [];
        expect(Array.isArray(items), 'data is a list');
        return apiCall(res, `${items.length} scan(s)`);
      },
    );

    await ctx.rec.step('S2', 'F11-F15', 'smoke', 'scans limit=1000 -> 400', async () => {
      const res = await ctx.api('GET', `/fridges/${fridgeId}/scans`, {
        token: ctx.session.accessToken,
        query: { limit: 1000 },
      });
      expectStatus(res, 400);
      expectError(res, 'VALIDATION_ERROR');
      return apiCall(res);
    });

    await ctx.rec.step(
      'S3',
      'F11-F15',
      'smoke',
      'GET /scans/<random uuid> -> 404 NOT_FOUND',
      async () => {
        const res = await ctx.api('GET', `/scans/${randomUUID()}`, {
          token: ctx.session.accessToken,
        });
        expectStatus(res, 404);
        expectError(res, 'NOT_FOUND');
        return apiCall(res);
      },
    );

    await ctx.rec.step(
      'S4',
      'F11-F15',
      'smoke',
      'POST /fridges/:id/scans invalid body -> 400 (no create)',
      async () => {
        const res = await ctx.api('POST', `/fridges/${fridgeId}/scans`, {
          token: ctx.session.accessToken,
          body: { id: 'not-a-uuid' },
        });
        expectStatus(res, 400);
        expectError(res, 'VALIDATION_ERROR');
        return apiCall(res);
      },
    );
  },
};

export default scenario;
