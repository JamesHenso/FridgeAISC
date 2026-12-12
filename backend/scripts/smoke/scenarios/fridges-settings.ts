import { apiCall, expect, expectError, expectStatus, expectSuccess } from '../lib/recorder.js';
import type { SmokeScenario } from '../lib/types.js';

interface FridgeSummary {
  id: string;
  name: string;
  role: string;
}

interface UserSettings {
  reminder_lead_days: number;
  active_fridge_id: string | null;
}

interface InviteCodeData {
  invite_code: string | null;
  is_expired: boolean;
}

const scenario: SmokeScenario = {
  name: 'fridges-settings',
  feature: 'F06',

  async run(ctx) {
    let settings: UserSettings | undefined;
    let fridges: FridgeSummary[] = [];

    await ctx.rec.step('FS1', 'F06', 'smoke', 'GET /fridges lists >=1 fridge', async () => {
      const res = await ctx.api('GET', '/fridges', { token: ctx.session.accessToken });
      expectStatus(res, 200);
      fridges = expectSuccess<FridgeSummary[]>(res) ?? [];
      expect(fridges.length >= 1, 'at least one fridge');
      const ids = new Set(fridges.map((f) => f.id));
      expect(ids.size === fridges.length, 'no duplicate fridge ids');
      return apiCall(res, `${fridges.length} fridge(s)`);
    });

    await ctx.rec.step(
      'FS2',
      'F06',
      'smoke',
      'GET /settings -> 200 with reminder_lead_days',
      async () => {
        const res = await ctx.api('GET', '/settings', { token: ctx.session.accessToken });
        expectStatus(res, 200);
        settings = expectSuccess<UserSettings>(res);
        expect(
          settings !== undefined && [3, 5, 7].includes(settings.reminder_lead_days),
          `reminder_lead_days=${settings?.reminder_lead_days}`,
        );
        return apiCall(
          res,
          `lead_days=${settings?.reminder_lead_days}, active=${settings?.active_fridge_id ?? 'null'}`,
        );
      },
    );

    await ctx.rec.step(
      'FS3',
      'F06',
      'smoke',
      'PATCH /settings re-sends current reminder_lead_days (no-op round trip)',
      async () => {
        expect(settings !== undefined, 'settings loaded in FS2');
        const res = await ctx.api('PATCH', '/settings', {
          token: ctx.session.accessToken,
          body: { reminder_lead_days: settings!.reminder_lead_days },
        });
        expectStatus(res, 200);
        const after = await ctx.api('GET', '/settings', { token: ctx.session.accessToken });
        const verify = expectSuccess<UserSettings>(after);
        expect(
          verify?.reminder_lead_days === settings!.reminder_lead_days,
          'value unchanged after no-op PATCH',
        );
        return apiCall(res, 'value unchanged');
      },
    );

    await ctx.rec.step(
      'FS4',
      'F06',
      'smoke',
      'PATCH reminder_lead_days=4 -> 400 VALIDATION',
      async () => {
        const res = await ctx.api('PATCH', '/settings', {
          token: ctx.session.accessToken,
          body: { reminder_lead_days: 4 },
        });
        expectStatus(res, 400);
        expectError(res, 'VALIDATION_ERROR');
        return apiCall(res);
      },
    );

    const ownerFridge = fridges.find((f) => f.role === 'OWNER');
    if (ownerFridge) {
      await ctx.rec.step(
        'FS5',
        'F06',
        'smoke',
        `GET /fridges/:id/invite-code as OWNER -> 200 (read only, no rotate)`,
        async () => {
          const res = await ctx.api('GET', `/fridges/${ownerFridge.id}/invite-code`, {
            token: ctx.session.accessToken,
          });
          expectStatus(res, 200);
          const data = expectSuccess<InviteCodeData>(res);
          return apiCall(
            res,
            `invite_code ${data?.invite_code ? 'set' : 'null'}, is_expired=${data?.is_expired}`,
          );
        },
      );
    } else if (fridges.length > 0) {
      await ctx.rec.step(
        'FS5',
        'F06',
        'smoke',
        `GET /fridges/:id/invite-code as non-OWNER -> 403`,
        async () => {
          const res = await ctx.api('GET', `/fridges/${fridges[0]!.id}/invite-code`, {
            token: ctx.session.accessToken,
          });
          expectStatus(res, 403);
          expectError(res, 'FORBIDDEN');
          return apiCall(res);
        },
      );
    }

    await ctx.rec.step('FS6', 'F06', 'smoke', 'invite-code with invalid uuid -> 400', async () => {
      const res = await ctx.api('GET', '/fridges/not-a-uuid/invite-code', {
        token: ctx.session.accessToken,
      });
      expectStatus(res, 400);
      expectError(res, 'VALIDATION_ERROR');
      return apiCall(res);
    });
  },
};

export default scenario;
