import { apiCall, expect, expectError, expectStatus, expectSuccess } from '../lib/recorder.js';
import type { SmokeScenario } from '../lib/types.js';

interface HealthData {
  status?: string;
}

const scenario: SmokeScenario = {
  name: 'health',
  feature: 'F00/Shared',

  async run(ctx) {
    await ctx.rec.step('H1', 'F00', 'anon', 'GET /health/live -> 200', async () => {
      const res = await ctx.api('GET', '/health/live');
      expectStatus(res, 200);
      const data = expectSuccess<HealthData>(res);
      expect(data?.status === 'ok', 'liveness status is ok');
      return apiCall(res);
    });

    await ctx.rec.step(
      'H2',
      'F00',
      'anon',
      'GET /health readiness -> 200|503 envelope',
      async () => {
        const res = await ctx.api('GET', '/health');
        expectStatus(res, [200, 503]);
        const data = expectSuccess<HealthData>(res);
        expect(typeof data?.status === 'string', 'readiness has status field');
        return apiCall(res, `status=${data?.status}`);
      },
    );

    await ctx.rec.step(
      'H3',
      'F00',
      'anon',
      'unknown route -> 404 NOT_FOUND + requestId echo',
      async () => {
        const res = await ctx.api('GET', '/smoke-no-such-route');
        expectStatus(res, 404);
        expectError(res, 'NOT_FOUND');
        const echoed = (res.json as { error?: { requestId?: string } }).error?.requestId;
        expect(echoed === res.requestId, `requestId echoed (${echoed})`);
        return apiCall(res);
      },
    );
  },
};

export default scenario;
