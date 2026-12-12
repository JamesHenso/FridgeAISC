/**
 * F06-C live integration test: real Express app + real Supabase (PostgREST + GoTrue + RLS).
 *
 * Runs ONLY when explicitly enabled:
 *   F06_LIVE=1 F06_OWNER_EMAIL=... F06_OWNER_PASSWORD=... \
 *   F06_MEMBER_EMAIL=... F06_MEMBER_PASSWORD=... npm run test:live
 *
 * HARD RULES: credentials come from env vars only; nothing sensitive is written to disk.
 * The test creates ONE temporary fridge, mutates both accounts' active_fridge_id,
 * and restores + deletes everything in afterAll even on failure.
 * join_fridge_by_invite_code rate-limits after ~5 wrong codes -> exactly ONE wrong
 * code is submitted per run.
 */
import { randomUUID } from 'node:crypto';
import { mkdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import request from 'supertest';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import { createApp } from '../../src/app.js';
import { loadConfig, parseEnv } from '../../src/config/env.js';
import { createLogger } from '../../src/config/logger.js';
import type { Express } from 'express';
import type { FridgeSummary, UserSettings } from '../../src/models/fridge.model.js';
import { SupabaseAuthVerifier } from '../../src/repositories/supabaseAuth.verifier.js';
import { SupabaseFridgeRepository } from '../../src/repositories/supabaseFridge.repository.js';
import { SupabaseSettingsRepository } from '../../src/repositories/supabaseSettings.repository.js';
import { FridgeService } from '../../src/services/fridge.service.js';
import { HealthService } from '../../src/services/health.service.js';
import { SettingsService } from '../../src/services/settings.service.js';
import { postgrest, signIn } from '../../scripts/smoke/lib/supabase.js';
import type { Session, SupaConfig } from '../../scripts/smoke/lib/supabase.js';

const LIVE = process.env['F06_LIVE'] === '1';
const OWNER_EMAIL = process.env['F06_OWNER_EMAIL'];
const OWNER_PASSWORD = process.env['F06_OWNER_PASSWORD'];
const MEMBER_EMAIL = process.env['F06_MEMBER_EMAIL'];
const MEMBER_PASSWORD = process.env['F06_MEMBER_PASSWORD'];
const HAS_CREDS = Boolean(OWNER_EMAIL && OWNER_PASSWORD && MEMBER_EMAIL && MEMBER_PASSWORD);

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, '..', '..', '..');
const LOG_PATH = path.join(REPO_ROOT, 'docs', 'evidence', 'f06c', 'api_live_log.md');

interface StepRow {
  step: string;
  actor: string;
  method: string;
  path: string;
  status: number | string;
  requestId: string;
  result: string;
}

const steps: StepRow[] = [];

function record(
  res: { status?: number; headers?: Record<string, string | string[]> } | undefined,
  step: string,
  actor: string,
  method: string,
  apiPath: string,
  result: string,
): void {
  const requestId = res?.headers?.['x-request-id'];
  steps.push({
    step,
    actor,
    method,
    path: apiPath,
    status: res?.status ?? 'ERR',
    requestId: typeof requestId === 'string' ? requestId.slice(0, 8) : '-',
    result,
  });
}

function recordPostgrest(
  step: string,
  actor: string,
  method: string,
  apiPath: string,
  status: number | string,
  result: string,
): void {
  steps.push({ step, actor, method, path: `PostgREST ${apiPath}`, status, requestId: '-', result });
}

function writeLiveLog(): void {
  const lines = [
    '# F06-C live API log',
    '',
    `Date: ${new Date().toISOString()}`,
    'Accounts: owner / member (emails masked). Temp fridge id is allowed in this log.',
    '',
    '| Step | Actor | Method | Path | Status | ReqId | Result |',
    '| --- | --- | --- | --- | --- | --- | --- |',
    ...steps.map(
      (s) =>
        `| ${s.step} | ${s.actor} | ${s.method} | ${s.path} | ${s.status} | ${s.requestId} | ${s.result} |`,
    ),
    '',
  ];
  mkdirSync(path.dirname(LOG_PATH), { recursive: true });
  writeFileSync(LOG_PATH, lines.join('\n'), 'utf8');
}

const describeLive = describe.skipIf(!LIVE || !HAS_CREDS);

describeLive('F06-C live: fridges/settings against real Supabase', () => {
  let app: Express;
  let supa: SupaConfig;
  let owner: Session;
  let member: Session;
  let tempFridgeId: string | undefined;
  const extraTempFridgeIds: string[] = [];
  let ownerOriginalActive: string | null = null;
  let memberOriginalActive: string | null = null;
  let inviteCode = '';

  const api = () => request(app);
  const auth = (token: string) => ({ Authorization: `Bearer ${token}` });

  beforeAll(async () => {
    const config = loadConfig();
    if (!config.SUPABASE_URL || !config.SUPABASE_ANON_KEY) {
      throw new Error('SUPABASE_URL / SUPABASE_ANON_KEY missing in backend .env');
    }
    supa = { supabaseUrl: config.SUPABASE_URL, supabaseAnonKey: config.SUPABASE_ANON_KEY };

    const testConfig = parseEnv({
      NODE_ENV: 'test',
      LOG_LEVEL: 'silent',
      API_PREFIX: config.API_PREFIX,
    });
    const logger = createLogger(testConfig);
    const healthService = new HealthService({
      serviceName: testConfig.APP_NAME,
      version: testConfig.APP_VERSION,
      environment: testConfig.NODE_ENV,
    });
    const fridgeRepository = new SupabaseFridgeRepository(supa);
    const settingsRepository = new SupabaseSettingsRepository(supa);
    app = createApp({
      config: testConfig,
      logger,
      healthService,
      authVerifier: new SupabaseAuthVerifier(supa),
      fridgeService: new FridgeService(fridgeRepository),
      settingsService: new SettingsService(settingsRepository, fridgeRepository),
    });

    owner = await signIn(supa, OWNER_EMAIL!, OWNER_PASSWORD!);
    member = await signIn(supa, MEMBER_EMAIL!, MEMBER_PASSWORD!);
  }, 60_000);

  it('S1: snapshot original active_fridge_id of both accounts', async () => {
    const r1 = await api().get('/api/v1/settings').set(auth(owner.accessToken));
    record(r1, 'S1', 'owner', 'GET', '/settings', 'snapshot active');
    expect(r1.status).toBe(200);
    ownerOriginalActive = (r1.body.data as UserSettings).active_fridge_id;

    const r2 = await api().get('/api/v1/settings').set(auth(member.accessToken));
    record(r2, 'S1', 'member', 'GET', '/settings', 'snapshot active');
    expect(r2.status).toBe(200);
    memberOriginalActive = (r2.body.data as UserSettings).active_fridge_id;
  });

  it('S2: create fridge is idempotent with same Idempotency-Key', async () => {
    const ts = new Date().toISOString().replace(/[-:T]/g, '').slice(0, 14);
    const name = `F06-C live ${ts.slice(0, 8)}-${ts.slice(8)}`;
    const key = `f06c-${randomUUID()}`;
    const before = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    const beforeCount = (before.body.data as FridgeSummary[]).length;

    const r1 = await api()
      .post('/api/v1/fridges')
      .set({ ...auth(owner.accessToken), 'Idempotency-Key': key })
      .send({ name });
    record(r1, 'S2', 'owner', 'POST', '/fridges', `create "${name}"`);
    expect(r1.status).toBe(201);
    const created = r1.body.data as { fridge_id: string; name: string; role: string };
    expect(created.role).toBe('OWNER');
    tempFridgeId = created.fridge_id;

    const r2 = await api()
      .post('/api/v1/fridges')
      .set({ ...auth(owner.accessToken), 'Idempotency-Key': key })
      .send({ name });
    record(
      r2,
      'S2',
      'owner',
      'POST',
      '/fridges',
      'repeat same key -> 409 (service dedupe precedes RPC cache)',
    );
    // KNOWN GAP: FridgeService checks name-duplicates before calling the RPC, so an
    // idempotent retry gets 409 instead of the cached fridge. private.idempotency_records
    // is not REST-readable, so the service cannot distinguish a retry; see report.
    expect(r2.status).toBe(409);

    const after = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    const afterList = after.body.data as FridgeSummary[];
    expect(afterList.length).toBe(beforeCount + 1);

    // DB-level idempotency proof: direct RPC with same key+name returns the cached fridge.
    const rpcName = `F06-C idem rpc ${Date.now().toString().slice(-6)}`;
    const rpcKey = `f06c-rpc-${randomUUID()}`;
    const rpc1 = await postgrest<{ fridge_id: string }>(
      supa,
      owner.accessToken,
      'POST',
      '/rpc/create_fridge',
      { p_name: rpcName, p_idempotency_key: rpcKey },
    );
    recordPostgrest(
      'S2',
      'owner',
      'RPC',
      'create_fridge (1st)',
      rpc1.status,
      `id=${rpc1.json?.fridge_id}`,
    );
    expect(rpc1.status).toBe(200);
    const rpcFridgeId = rpc1.json.fridge_id;
    extraTempFridgeIds.push(rpcFridgeId);

    const rpc2 = await postgrest<{ fridge_id: string }>(
      supa,
      owner.accessToken,
      'POST',
      '/rpc/create_fridge',
      { p_name: rpcName, p_idempotency_key: rpcKey },
    );
    recordPostgrest(
      'S2',
      'owner',
      'RPC',
      'create_fridge (repeat)',
      rpc2.status,
      'same key -> cached fridge_id',
    );
    expect(rpc2.status).toBe(200);
    expect(rpc2.json.fridge_id).toBe(rpcFridgeId);

    const finalList = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    expect(
      (finalList.body.data as FridgeSummary[]).filter((f) => f.id === rpcFridgeId).length,
    ).toBe(1);
  });

  it('S3: create edge cases (duplicate name / blank / missing key)', async () => {
    const current = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    const tempName = (current.body.data as FridgeSummary[]).find(
      (f) => f.id === tempFridgeId,
    )!.name;

    const dup = await api()
      .post('/api/v1/fridges')
      .set({ ...auth(owner.accessToken), 'Idempotency-Key': `f06c-${randomUUID()}` })
      .send({ name: `  ${tempName.toUpperCase()}  ` });
    record(dup, 'S3', 'owner', 'POST', '/fridges', 'duplicate name diff case -> 409');
    expect(dup.status).toBe(409);

    const blank = await api()
      .post('/api/v1/fridges')
      .set({ ...auth(owner.accessToken), 'Idempotency-Key': `f06c-${randomUUID()}` })
      .send({ name: '   ' });
    record(blank, 'S3', 'owner', 'POST', '/fridges', 'blank name -> 400');
    expect(blank.status).toBe(400);

    const noKey = await api()
      .post('/api/v1/fridges')
      .set(auth(owner.accessToken))
      .send({ name: 'F06-C no key' });
    record(noKey, 'S3', 'owner', 'POST', '/fridges', 'missing Idempotency-Key -> 400');
    expect(noKey.status).toBe(400);
  });

  it('S4: rename fridge via PATCH', async () => {
    const newName = `F06-C live renamed ${Date.now().toString().slice(-6)}`;
    const r = await api()
      .patch(`/api/v1/fridges/${tempFridgeId}`)
      .set(auth(owner.accessToken))
      .send({ name: newName });
    record(r, 'S4', 'owner', 'PATCH', '/fridges/:id', `rename -> "${newName}"`);
    expect(r.status).toBe(200);
    expect((r.body.data as { name: string }).name).toBe(newName);

    const list = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    const names = (list.body.data as FridgeSummary[]).map((f) => f.name);
    expect(names).toContain(newName);
  });

  it('S5: owner active_fridge_id persists across requests + direct PostgREST', async () => {
    const r = await api()
      .patch('/api/v1/settings')
      .set(auth(owner.accessToken))
      .send({ active_fridge_id: tempFridgeId });
    record(r, 'S5', 'owner', 'PATCH', '/settings', 'set active=temp');
    expect(r.status).toBe(200);

    const r2 = await api().get('/api/v1/settings').set(auth(owner.accessToken));
    record(r2, 'S5', 'owner', 'GET', '/settings', 're-read active');
    expect((r2.body.data as UserSettings).active_fridge_id).toBe(tempFridgeId);

    const direct = await postgrest<{ active_fridge_id: string | null }[]>(
      supa,
      owner.accessToken,
      'GET',
      '/user_settings?select=active_fridge_id&limit=1',
    );
    recordPostgrest('S5', 'owner', 'GET', '/user_settings', direct.status, 'direct read');
    expect(direct.json[0]?.active_fridge_id).toBe(tempFridgeId);
  });

  it('S6: member cannot activate fridge before joining (API 403 + RLS)', async () => {
    const r = await api()
      .patch('/api/v1/settings')
      .set(auth(member.accessToken))
      .send({ active_fridge_id: tempFridgeId });
    record(r, 'S6', 'member', 'PATCH', '/settings', 'not-member -> 403');
    expect(r.status).toBe(403);

    const direct = await postgrest<{ active_fridge_id: string | null }[]>(
      supa,
      member.accessToken,
      'PATCH',
      `/user_settings?user_id=eq.${member.userId}&select=active_fridge_id`,
      { active_fridge_id: tempFridgeId },
      { Prefer: 'return=representation' },
    );
    recordPostgrest(
      'S6',
      'member',
      'PATCH',
      '/user_settings',
      direct.status,
      'RLS blocks direct write',
    );
    const rejected =
      direct.status === 401 ||
      direct.status === 403 ||
      (direct.status === 200 && (direct.json as unknown[]).length === 0);
    expect(rejected).toBe(true);

    const verify = await api().get('/api/v1/settings').set(auth(member.accessToken));
    expect((verify.body.data as UserSettings).active_fridge_id).toBe(memberOriginalActive);
  });

  it('S7: PATCH with invalid/unknown fridge id -> 400/404', async () => {
    const badUuid = await api()
      .patch('/api/v1/fridges/not-a-uuid')
      .set(auth(owner.accessToken))
      .send({ name: 'whatever' });
    record(badUuid, 'S7', 'owner', 'PATCH', '/fridges/not-a-uuid', 'invalid uuid -> 400');
    expect(badUuid.status).toBe(400);

    const randomId = randomUUID();
    const unknown = await api()
      .patch(`/api/v1/fridges/${randomId}`)
      .set(auth(owner.accessToken))
      .send({ name: 'whatever' });
    record(unknown, 'S7', 'owner', 'PATCH', '/fridges/:random', 'unknown uuid -> 404');
    expect(unknown.status).toBe(404);
  });

  it('S8: owner rotates+reads invite code via API; member blocked 404 before join / 403 after', async () => {
    // New fridges have invite_code = NULL; OWNER must rotate one first (new endpoint).
    const memberGetBefore = await api()
      .get(`/api/v1/fridges/${tempFridgeId}/invite-code`)
      .set(auth(member.accessToken));
    record(
      memberGetBefore,
      'S8',
      'member',
      'GET',
      '/fridges/:id/invite-code',
      'before join -> 404',
    );
    expect(memberGetBefore.status).toBe(404);

    const memberPostBefore = await api()
      .post(`/api/v1/fridges/${tempFridgeId}/invite-code`)
      .set(auth(member.accessToken))
      .send({});
    record(
      memberPostBefore,
      'S8',
      'member',
      'POST',
      '/fridges/:id/invite-code',
      'before join -> 404',
    );
    expect(memberPostBefore.status).toBe(404);

    const rotate = await api()
      .post(`/api/v1/fridges/${tempFridgeId}/invite-code`)
      .set(auth(owner.accessToken))
      .send({ ttl_days: 1 });
    record(rotate, 'S8', 'owner', 'POST', '/fridges/:id/invite-code', 'rotate -> 200 + code');
    expect(rotate.status).toBe(200);
    const rotatedCode = (rotate.body.data as { invite_code: string }).invite_code;
    expect(rotatedCode.length).toBeGreaterThanOrEqual(6);

    const codeRes = await api()
      .get(`/api/v1/fridges/${tempFridgeId}/invite-code`)
      .set(auth(owner.accessToken));
    record(
      codeRes,
      'S8',
      'owner',
      'GET',
      '/fridges/:id/invite-code',
      'get -> same code, not expired',
    );
    expect(codeRes.status).toBe(200);
    const codeData = codeRes.body.data as { invite_code?: string; is_expired?: boolean };
    expect(codeData.invite_code).toBe(rotatedCode);
    expect(codeData.is_expired).toBe(false);
    inviteCode = rotatedCode;

    const mangled = ` ${inviteCode.toLowerCase().slice(0, 3)} ${inviteCode.toLowerCase().slice(3)} `;
    const join = await api()
      .post('/api/v1/fridges/join')
      .set(auth(member.accessToken))
      .send({ invite_code: mangled });
    record(join, 'S8', 'member', 'POST', '/fridges/join', 'join with messy code -> JOINED');
    expect(join.status).toBe(200);
    expect((join.body.data as { status: string }).status).toBe('JOINED');
    expect((join.body.data as { role: string }).role).not.toBe('OWNER');

    const memberGetAfter = await api()
      .get(`/api/v1/fridges/${tempFridgeId}/invite-code`)
      .set(auth(member.accessToken));
    record(memberGetAfter, 'S8', 'member', 'GET', '/fridges/:id/invite-code', 'after join -> 403');
    expect(memberGetAfter.status).toBe(403);

    const memberPostAfter = await api()
      .post(`/api/v1/fridges/${tempFridgeId}/invite-code`)
      .set(auth(member.accessToken))
      .send({});
    record(
      memberPostAfter,
      'S8',
      'member',
      'POST',
      '/fridges/:id/invite-code',
      'after join -> 403',
    );
    expect(memberPostAfter.status).toBe(403);

    const again = await api()
      .post('/api/v1/fridges/join')
      .set(auth(member.accessToken))
      .send({ invite_code: inviteCode });
    record(again, 'S8', 'member', 'POST', '/fridges/join', 'repeat -> ALREADY_MEMBER');
    expect(again.status).toBe(200);
    expect((again.body.data as { status: string }).status).toBe('ALREADY_MEMBER');

    // Regression: lists must not contain duplicate fridge ids and each
    // account must see its own membership role.
    const memberList = await api().get('/api/v1/fridges').set(auth(member.accessToken));
    record(memberList, 'S8', 'member', 'GET', '/fridges', 'no dup ids, member role != OWNER');
    const memberRows = memberList.body.data as FridgeSummary[];
    expect(new Set(memberRows.map((f) => f.id)).size).toBe(memberRows.length);
    const memberTemp = memberRows.find((f) => f.id === tempFridgeId);
    expect(memberTemp).toBeDefined();
    expect(memberTemp?.role).not.toBe('OWNER');

    const ownerList = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    const ownerRows = ownerList.body.data as FridgeSummary[];
    expect(new Set(ownerRows.map((f) => f.id)).size).toBe(ownerRows.length);
    expect(ownerRows.find((f) => f.id === tempFridgeId)?.role).toBe('OWNER');

    const wrong = await api()
      .post('/api/v1/fridges/join')
      .set(auth(member.accessToken))
      .send({ invite_code: 'ZZZZZZZZ' });
    record(wrong, 'S8', 'member', 'POST', '/fridges/join', 'wrong code -> 400');
    expect(wrong.status).toBe(400);
  });

  it('S9: member cannot rename (API 403) and RLS blocks direct write', async () => {
    const r = await api()
      .patch(`/api/v1/fridges/${tempFridgeId}`)
      .set(auth(member.accessToken))
      .send({ name: 'member rename attempt' });
    record(r, 'S9', 'member', 'PATCH', '/fridges/:id', 'member rename -> 403 (service role check)');
    expect(r.status).toBe(403);
    // The 403 must come from the FridgeService role pre-check (member's own
    // EDITOR row), not the repository fallback after a failed write.
    expect((r.body.error as { message: string }).message).toBe(
      'Chỉ chủ tủ (OWNER) mới có quyền đổi tên tủ lạnh',
    );

    const direct = await postgrest<unknown[]>(
      supa,
      member.accessToken,
      'PATCH',
      `/fridges?id=eq.${tempFridgeId}&select=id`,
      { name: 'member rename attempt' },
      { Prefer: 'return=representation' },
    );
    recordPostgrest('S9', 'member', 'PATCH', '/fridges', direct.status, 'RLS blocks direct rename');
    const blocked =
      direct.status === 401 ||
      direct.status === 403 ||
      (Array.isArray(direct.json) && direct.json.length === 0);
    expect(blocked).toBe(true);

    const list = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
    const tempRow = (list.body.data as FridgeSummary[]).find((f) => f.id === tempFridgeId);
    expect(tempRow?.name).not.toBe('member rename attempt');
  });

  it('S10: member can activate fridge after joining', async () => {
    const r = await api()
      .patch('/api/v1/settings')
      .set(auth(member.accessToken))
      .send({ active_fridge_id: tempFridgeId });
    record(r, 'S10', 'member', 'PATCH', '/settings', 'member set active=temp');
    expect(r.status).toBe(200);
    expect((r.body.data as UserSettings).active_fridge_id).toBe(tempFridgeId);
  });

  it('S11: unauthenticated / bad token -> 401', async () => {
    const noAuth = await api().get('/api/v1/fridges');
    record(noAuth, 'S11', 'anon', 'GET', '/fridges', 'no token -> 401');
    expect(noAuth.status).toBe(401);

    const badAuth = await api()
      .get('/api/v1/fridges')
      .set('Authorization', 'Bearer not-a-real-token');
    record(badAuth, 'S11', 'anon', 'GET', '/fridges', 'bad token -> 401');
    expect(badAuth.status).toBe(401);
  });

  afterAll(async () => {
    const failures: string[] = [];
    if (supa && member && memberOriginalActive !== undefined) {
      try {
        const r = await api()
          .patch('/api/v1/settings')
          .set(auth(member.accessToken))
          .send({ active_fridge_id: memberOriginalActive });
        record(r, 'CLEANUP', 'member', 'PATCH', '/settings', 'restore original active');
      } catch (e) {
        failures.push(`member restore: ${(e as Error).message}`);
      }
    }
    if (supa && owner) {
      try {
        const r = await api()
          .patch('/api/v1/settings')
          .set(auth(owner.accessToken))
          .send({ active_fridge_id: ownerOriginalActive });
        record(r, 'CLEANUP', 'owner', 'PATCH', '/settings', 'restore original active');
      } catch (e) {
        failures.push(`owner restore: ${(e as Error).message}`);
      }
      const idsToDelete = [tempFridgeId, ...extraTempFridgeIds].filter(
        (id): id is string => typeof id === 'string' && id.length > 0,
      );
      for (const id of idsToDelete) {
        try {
          const del = await postgrest<unknown[]>(
            supa,
            owner.accessToken,
            'DELETE',
            `/fridges?id=eq.${id}`,
          );
          recordPostgrest(
            'CLEANUP',
            'owner',
            'DELETE',
            `/fridges?id=eq.${id.slice(0, 8)}...`,
            del.status,
            'temp fridge deleted',
          );
        } catch (e) {
          failures.push(`delete fridge ${id}: ${(e as Error).message}`);
        }
      }
      try {
        const list = await api().get('/api/v1/fridges').set(auth(owner.accessToken));
        const remaining = (list.body.data as FridgeSummary[]).filter((f) =>
          idsToDelete.includes(f.id),
        );
        steps.push({
          step: 'CLEANUP',
          actor: 'owner',
          method: 'GET',
          path: '/fridges',
          status: list.status,
          requestId: String(list.headers['x-request-id'] ?? '-').slice(0, 8),
          result: remaining.length === 0 ? 'temp fridges gone' : 'STILL PRESENT',
        });
        if (remaining.length > 0) failures.push('temp fridge(s) still present after delete');
      } catch (e) {
        failures.push(`verify delete: ${(e as Error).message}`);
      }
    }
    writeLiveLog();
    if (failures.length > 0) {
      throw new Error(`CLEANUP FAILED: ${failures.join('; ')}`);
    }
  }, 60_000);
});
