import { randomUUID } from 'node:crypto';
import { expect, expectStatus, pgCall } from '../lib/recorder.js';
import { postgrest } from '../lib/supabase.js';
import type { SmokeScenario } from '../lib/types.js';

interface ProfileRow {
  id: string;
  email?: string;
  name?: string | null;
  avatar_url?: string | null;
}

const scenario: SmokeScenario = {
  name: 'profile',
  feature: 'F04',

  async run(ctx) {
    const token = ctx.session.accessToken;
    const uid = ctx.session.userId;
    let originalName: string | null | undefined;

    await ctx.rec.step('P1', 'F04', 'smoke', 'GET /profiles own row -> email matches', async () => {
      const res = await postgrest<ProfileRow[]>(
        ctx.supa,
        token,
        'GET',
        `/profiles?select=id,email,name,avatar_url&id=eq.${uid}`,
      );
      expectStatus(res, 200);
      const row = res.json?.[0];
      expect(row !== undefined, 'own profile row visible');
      expect(row?.email === ctx.config.email, `email=${row?.email}`);
      originalName = row?.name ?? null;
      return {
        ...pgCall('GET', '/profiles?select=id,email,name,avatar_url', res),
        note: 'email match',
      };
    });

    await ctx.rec.step(
      'P2',
      'F04',
      'smoke',
      'GET /profiles (no filter) -> only own row (RLS)',
      async () => {
        const res = await postgrest<ProfileRow[]>(ctx.supa, token, 'GET', '/profiles?select=id');
        expectStatus(res, 200);
        const rows = res.json ?? [];
        expect(
          rows.length === 1 && rows[0]?.id === uid,
          `expected only own row, got ${rows.length} row(s)`,
        );
        return { ...pgCall('GET', '/profiles?select=id', res), note: `${rows.length} row(s)` };
      },
    );

    await ctx.rec.step(
      'P3',
      'F04',
      'smoke',
      'PATCH name round trip -> set temp, verify, restore original',
      async () => {
        if (originalName === undefined) {
          const res = await postgrest<ProfileRow[]>(
            ctx.supa,
            token,
            'GET',
            `/profiles?select=name&id=eq.${uid}`,
          );
          originalName = res.json?.[0]?.name ?? null;
        }
        const temp = `F04C smoke ${Math.floor(Math.random() * 9000) + 1000}`;
        const setRes = await postgrest<ProfileRow[]>(
          ctx.supa,
          token,
          'PATCH',
          `/profiles?id=eq.${uid}`,
          { name: temp },
          { Prefer: 'return=representation' },
        );
        expectStatus(setRes, 200);
        expect(setRes.json?.[0]?.name === temp, 'temp name persisted');
        try {
          // Intentionally left to the finally block below.
        } finally {
          const restoreRes = await postgrest<ProfileRow[]>(
            ctx.supa,
            token,
            'PATCH',
            `/profiles?id=eq.${uid}`,
            { name: originalName },
            { Prefer: 'return=representation' },
          );
          expect(
            restoreRes.status === 200 && restoreRes.json?.[0]?.name === originalName,
            `restore failed: ${restoreRes.status}`,
          );
        }
        return {
          ...pgCall('PATCH', '/profiles?id=eq.<uid>', setRes),
          note: 'round trip + restore',
        };
      },
    );

    await ctx.rec.step(
      'P4',
      'F04',
      'smoke',
      'PATCH email -> rejected by column grant (42501)',
      async () => {
        const res = await postgrest<Record<string, unknown>>(
          ctx.supa,
          token,
          'PATCH',
          `/profiles?id=eq.${uid}`,
          { email: `smoke-${randomUUID().slice(0, 8)}@example.com` },
        );
        const code = res.json?.['code'];
        expect(
          (res.status === 401 || res.status === 403) && code === '42501',
          `expected 401/403 + 42501, got ${res.status} code=${code}`,
        );
        return { ...pgCall('PATCH', '/profiles (email)', res), note: `${res.status} code=${code}` };
      },
    );

    await ctx.rec.step(
      'P5',
      'F04',
      'smoke',
      'PATCH other user uuid -> 200 with 0 rows (RLS hides)',
      async () => {
        const res = await postgrest<ProfileRow[]>(
          ctx.supa,
          token,
          'PATCH',
          `/profiles?id=eq.${randomUUID()}`,
          { name: 'should-not-apply' },
          { Prefer: 'return=representation' },
        );
        expectStatus(res, [200, 204]);
        expect(
          !Array.isArray(res.json) || res.json.length === 0,
          `expected 0 affected rows, got ${JSON.stringify(res.json)?.slice(0, 120)}`,
        );
        return { ...pgCall('PATCH', '/profiles?id=eq.<other>', res), note: '0 rows affected' };
      },
    );
  },
};

export default scenario;
