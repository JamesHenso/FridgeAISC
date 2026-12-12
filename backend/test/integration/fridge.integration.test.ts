import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { createApp } from '../../src/app.js';
import { parseEnv } from '../../src/config/env.js';
import { createLogger } from '../../src/config/logger.js';
import type { AuthTokenVerifier } from '../../src/models/auth.model.js';
import type {
  FridgeRepository,
  FridgeSummary,
  SettingsRepository,
  UserSettings,
} from '../../src/models/fridge.model.js';
import { FridgeService } from '../../src/services/fridge.service.js';
import { HealthService } from '../../src/services/health.service.js';
import { SettingsService } from '../../src/services/settings.service.js';
import { AppError, ERROR_CODES } from '../../src/utils/appError.js';

const USER_ID = 'a781fc23-6db9-481e-b75b-64136d391cff';
const OWNED_FRIDGE_ID = '14832a84-3df0-4973-8c72-a4f5a9f191f0';
const SHARED_FRIDGE_ID = '24b7ebc0-1ae5-45b6-8e8c-1b158e8c2f6b';
const OTHER_FRIDGE_ID = 'fd107223-230c-4161-88c1-a3202ac0b2e6';

function buildFridgeTestApp() {
  const fridges: FridgeSummary[] = [
    { id: OWNED_FRIDGE_ID, name: 'Tủ bếp chính', role: 'OWNER' },
    { id: SHARED_FRIDGE_ID, name: 'Tủ chung', role: 'EDITOR' },
  ];

  let settings: UserSettings = {
    user_id: USER_ID,
    expiry_reminder_enabled: true,
    reminder_lead_days: 3,
    quiet_hours_start: '20:00:00',
    quiet_hours_end: '08:00:00',
    timezone: 'Asia/Ho_Chi_Minh',
    active_fridge_id: OWNED_FRIDGE_ID,
  };

  const authVerifier: AuthTokenVerifier = {
    async verifyAccessToken(token) {
      if (token !== 'valid-jwt') {
        throw AppError.unauthorized('Invalid JWT');
      }
      return { id: USER_ID, email: 'test@example.com', accessToken: token };
    },
  };

  const fridgeRepository: FridgeRepository = {
    async listMyFridges() {
      return [...fridges];
    },
    async createFridge(_token, name) {
      const created = {
        fridge_id: '88ea1fa1-d04d-472b-9138-0600b2ffcae2',
        name,
        role: 'OWNER' as const,
      };
      fridges.push({ id: created.fridge_id, name, role: 'OWNER' });
      return created;
    },
    async ensureDefaultFridge() {
      return { created: false, fridge_id: fridges[0]!.id };
    },
    async renameFridge(_token, fridgeId, name) {
      const target = fridges.find((f) => f.id === fridgeId);
      if (target) {
        target.name = name;
      }
      return { id: fridgeId, name, role: 'OWNER' as const };
    },
    async joinFridgeByInviteCode(_token, inviteCode) {
      if (inviteCode === 'JOIN2026') {
        const joinedId = '99ea1fa1-d04d-472b-9138-0600b2ffcae9';
        fridges.push({ id: joinedId, name: 'Tủ gia đình', role: 'EDITOR' });
        return {
          status: 'JOINED',
          fridge_id: joinedId,
          name: 'Tủ gia đình',
          role: 'EDITOR',
        };
      }
      if (inviteCode === 'MEMBER01') {
        return {
          status: 'ALREADY_MEMBER',
          fridge_id: SHARED_FRIDGE_ID,
          name: 'Tủ chung',
          role: 'EDITOR',
        };
      }
      if (inviteCode === 'LIMIT999') {
        return {
          status: 'RATE_LIMITED',
          retry_after_minutes: 15,
        };
      }
      return { status: 'INVALID_OR_EXPIRED' };
    },
    async getInviteCode(_token, fridgeId) {
      return {
        fridge_id: fridgeId,
        invite_code: 'ABCD2345',
        expires_at: '2026-11-25T04:00:00Z',
        rotated_at: '2026-11-18T04:00:00Z',
        is_expired: false,
      };
    },
    async rotateInviteCode(_token, fridgeId, ttlDays) {
      return {
        fridge_id: fridgeId,
        invite_code: 'WXYZ6789',
        expires_at: `2026-11-${String(18 + ttlDays).padStart(2, '0')}T04:00:00Z`,
        rotated_at: '2026-11-18T04:00:00Z',
      };
    },
  };

  const settingsRepository: SettingsRepository = {
    async getSettings() {
      return { ...settings };
    },
    async updateSettings(_token, _userId, input) {
      settings = { ...settings, ...input };
      return { ...settings };
    },
  };

  const config = parseEnv({
    NODE_ENV: 'test',
    LOG_LEVEL: 'silent',
    API_PREFIX: '/api/v1',
  });
  const logger = createLogger(config);
  const healthService = new HealthService({
    serviceName: config.APP_NAME,
    version: config.APP_VERSION,
    environment: config.NODE_ENV,
  });

  return createApp({
    config,
    logger,
    healthService,
    authVerifier,
    fridgeService: new FridgeService(fridgeRepository),
    settingsService: new SettingsService(settingsRepository, fridgeRepository),
  });
}

describe('Fridges & Settings HTTP Integration (F06)', () => {
  it('returns 401 when Authorization header is missing or invalid', async () => {
    const app = buildFridgeTestApp();

    const missing = await request(app).get('/api/v1/fridges');
    expect(missing.status).toBe(401);
    expect(missing.body.error.code).toBe(ERROR_CODES.UNAUTHORIZED);

    const invalid = await request(app)
      .get('/api/v1/fridges')
      .set('Authorization', 'Bearer wrong-token');
    expect(invalid.status).toBe(401);
  });

  it('GET /api/v1/fridges returns member fridges with roles', async () => {
    const app = buildFridgeTestApp();

    const res = await request(app).get('/api/v1/fridges').set('Authorization', 'Bearer valid-jwt');

    expect(res.status).toBe(200);
    expect(res.body).toEqual({
      success: true,
      data: [
        { id: OWNED_FRIDGE_ID, name: 'Tủ bếp chính', role: 'OWNER' },
        { id: SHARED_FRIDGE_ID, name: 'Tủ chung', role: 'EDITOR' },
      ],
    });
  });

  it('POST /api/v1/fridges enforces Idempotency-Key, validation, and duplicate name check', async () => {
    const app = buildFridgeTestApp();

    const missingKey = await request(app)
      .post('/api/v1/fridges')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ name: 'Tủ mới' });
    expect(missingKey.status).toBe(400);

    const duplicate = await request(app)
      .post('/api/v1/fridges')
      .set('Authorization', 'Bearer valid-jwt')
      .set('Idempotency-Key', 'key-dup')
      .send({ name: '  tủ bếp chính ' });
    expect(duplicate.status).toBe(409);
    expect(duplicate.body.error.code).toBe(ERROR_CODES.CONFLICT);

    const created = await request(app)
      .post('/api/v1/fridges')
      .set('Authorization', 'Bearer valid-jwt')
      .set('Idempotency-Key', 'key-ok')
      .send({ name: '  Tủ   phòng trọ  ' });
    expect(created.status).toBe(201);
    expect(created.body).toEqual({
      success: true,
      data: {
        fridge_id: '88ea1fa1-d04d-472b-9138-0600b2ffcae2',
        name: 'Tủ phòng trọ',
        role: 'OWNER',
      },
    });
  });

  it('PATCH /api/v1/fridges/:fridge_id allows OWNER and blocks EDITOR with 403', async () => {
    const app = buildFridgeTestApp();

    const forbidden = await request(app)
      .patch(`/api/v1/fridges/${SHARED_FRIDGE_ID}`)
      .set('Authorization', 'Bearer valid-jwt')
      .send({ name: 'Tủ đổi trái phép' });
    expect(forbidden.status).toBe(403);
    expect(forbidden.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const ok = await request(app)
      .patch(`/api/v1/fridges/${OWNED_FRIDGE_ID}`)
      .set('Authorization', 'Bearer valid-jwt')
      .send({ name: 'Tủ bếp tầng 1' });
    expect(ok.status).toBe(200);
    expect(ok.body.data).toEqual({
      id: OWNED_FRIDGE_ID,
      name: 'Tủ bếp tầng 1',
      role: 'OWNER',
    });
  });

  it('GET/PATCH /api/v1/settings switches active_fridge_id for members and rejects non-members', async () => {
    const app = buildFridgeTestApp();

    const getRes = await request(app)
      .get('/api/v1/settings')
      .set('Authorization', 'Bearer valid-jwt');
    expect(getRes.status).toBe(200);
    expect(getRes.body.data.active_fridge_id).toBe(OWNED_FRIDGE_ID);

    const switchOk = await request(app)
      .patch('/api/v1/settings')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ active_fridge_id: SHARED_FRIDGE_ID });
    expect(switchOk.status).toBe(200);
    expect(switchOk.body.data.active_fridge_id).toBe(SHARED_FRIDGE_ID);

    const switchForbidden = await request(app)
      .patch('/api/v1/settings')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ active_fridge_id: OTHER_FRIDGE_ID });
    expect(switchForbidden.status).toBe(403);
    expect(switchForbidden.body.error.code).toBe(ERROR_CODES.FORBIDDEN);
  });

  it('POST /api/v1/fridges/join handles JOINED, ALREADY_MEMBER, invalid code, and rate limiting', async () => {
    const app = buildFridgeTestApp();

    const tooShort = await request(app)
      .post('/api/v1/fridges/join')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ invite_code: 'AB12' });
    expect(tooShort.status).toBe(400);

    const invalid = await request(app)
      .post('/api/v1/fridges/join')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ invite_code: 'BADCODE1' });
    expect(invalid.status).toBe(400);
    expect(invalid.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);

    const rateLimited = await request(app)
      .post('/api/v1/fridges/join')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ invite_code: 'limit999' });
    expect(rateLimited.status).toBe(429);
    expect(rateLimited.headers['retry-after']).toBe('900');
    expect(rateLimited.body.error.code).toBe(ERROR_CODES.RATE_LIMITED);

    const joined = await request(app)
      .post('/api/v1/fridges/join')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ invite_code: '  join 2026 ' });
    expect(joined.status).toBe(200);
    expect(joined.body).toEqual({
      success: true,
      data: {
        status: 'JOINED',
        fridge_id: '99ea1fa1-d04d-472b-9138-0600b2ffcae9',
        name: 'Tủ gia đình',
        role: 'EDITOR',
      },
    });

    const already = await request(app)
      .post('/api/v1/fridges/join')
      .set('Authorization', 'Bearer valid-jwt')
      .send({ invite_code: 'MEMBER01' });
    expect(already.status).toBe(200);
    expect(already.body.data.status).toBe('ALREADY_MEMBER');
  });

  it('GET /api/v1/fridges/:fridge_id/invite-code returns code for OWNER, 403 EDITOR, 404 unknown, 400 bad uuid, 401 no auth', async () => {
    const app = buildFridgeTestApp();

    const unauth = await request(app).get(`/api/v1/fridges/${OWNED_FRIDGE_ID}/invite-code`);
    expect(unauth.status).toBe(401);

    const ok = await request(app)
      .get(`/api/v1/fridges/${OWNED_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt');
    expect(ok.status).toBe(200);
    expect(ok.body.data).toEqual({
      fridge_id: OWNED_FRIDGE_ID,
      invite_code: 'ABCD2345',
      expires_at: '2026-11-25T04:00:00Z',
      rotated_at: '2026-11-18T04:00:00Z',
      is_expired: false,
    });

    const forbidden = await request(app)
      .get(`/api/v1/fridges/${SHARED_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt');
    expect(forbidden.status).toBe(403);
    expect(forbidden.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const unknown = await request(app)
      .get(`/api/v1/fridges/${OTHER_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt');
    expect(unknown.status).toBe(404);

    const badUuid = await request(app)
      .get('/api/v1/fridges/not-a-uuid/invite-code')
      .set('Authorization', 'Bearer valid-jwt');
    expect(badUuid.status).toBe(400);
  });

  it('POST /api/v1/fridges/:fridge_id/invite-code rotates for OWNER, validates ttl, blocks EDITOR/unknown/unauth', async () => {
    const app = buildFridgeTestApp();

    const unauth = await request(app).post(`/api/v1/fridges/${OWNED_FRIDGE_ID}/invite-code`);
    expect(unauth.status).toBe(401);

    const ok = await request(app)
      .post(`/api/v1/fridges/${OWNED_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt')
      .send({ ttl_days: 14 });
    expect(ok.status).toBe(200);
    expect(ok.body.data.fridge_id).toBe(OWNED_FRIDGE_ID);
    expect(ok.body.data.invite_code).toBe('WXYZ6789');

    const okDefault = await request(app)
      .post(`/api/v1/fridges/${OWNED_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt')
      .send({});
    expect(okDefault.status).toBe(200);

    for (const badTtl of [0, 31]) {
      const bad = await request(app)
        .post(`/api/v1/fridges/${OWNED_FRIDGE_ID}/invite-code`)
        .set('Authorization', 'Bearer valid-jwt')
        .send({ ttl_days: badTtl });
      expect(bad.status).toBe(400);
    }

    const forbidden = await request(app)
      .post(`/api/v1/fridges/${SHARED_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt')
      .send({});
    expect(forbidden.status).toBe(403);

    const unknown = await request(app)
      .post(`/api/v1/fridges/${OTHER_FRIDGE_ID}/invite-code`)
      .set('Authorization', 'Bearer valid-jwt')
      .send({});
    expect(unknown.status).toBe(404);

    const badUuid = await request(app)
      .post('/api/v1/fridges/not-a-uuid/invite-code')
      .set('Authorization', 'Bearer valid-jwt')
      .send({});
    expect(badUuid.status).toBe(400);
  });
});
