import { apiCall, expectError, expectStatus, expectSuccess } from '../lib/recorder.js';
import type { SmokeScenario } from '../lib/types.js';

const scenario: SmokeScenario = {
  name: 'auth',
  feature: 'F01/Shared',

  async run(ctx) {
    await ctx.rec.step('A1', 'F01', 'anon', 'GET /fridges without token -> 401', async () => {
      const res = await ctx.api('GET', '/fridges');
      expectStatus(res, 401);
      expectError(res, 'UNAUTHORIZED');
      return apiCall(res);
    });

    await ctx.rec.step('A2', 'F01', 'anon', 'GET /fridges with garbage bearer -> 401', async () => {
      const res = await ctx.api('GET', '/fridges', { token: 'not-a-real-jwt' });
      expectStatus(res, 401);
      expectError(res, 'UNAUTHORIZED');
      return apiCall(res);
    });

    await ctx.rec.step('A3', 'F01', 'smoke', 'GET /fridges with valid JWT -> 200', async () => {
      const res = await ctx.api('GET', '/fridges', { token: ctx.session.accessToken });
      expectStatus(res, 200);
      expectSuccess<unknown[]>(res);
      return apiCall(res);
    });
  },
};

export default scenario;
