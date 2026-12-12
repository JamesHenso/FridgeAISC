import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { createApp } from '../../src/app.js';
import { parseEnv } from '../../src/config/env.js';
import { createLogger } from '../../src/config/logger.js';
import type { HealthCheckProvider } from '../../src/models/health.model.js';
import { HealthService } from '../../src/services/health.service.js';
import { ERROR_CODES } from '../../src/utils/appError.js';

function buildTestApp(options?: {
  providers?: HealthCheckProvider[];
  corsOrigin?: string;
  jsonBodyLimit?: string;
}) {
  const config = parseEnv({
    NODE_ENV: 'test',
    LOG_LEVEL: 'silent',
    API_PREFIX: '/api/v1',
    CORS_ORIGIN: options?.corsOrigin,
    JSON_BODY_LIMIT: options?.jsonBodyLimit,
  });
  const logger = createLogger(config);
  const healthService = new HealthService({
    serviceName: config.APP_NAME,
    version: config.APP_VERSION,
    environment: config.NODE_ENV,
    providers: options?.providers,
  });

  return createApp({ config, logger, healthService });
}

describe('Backend HTTP Integration', () => {
  it('GET /health returns 200 liveness response with x-request-id and security headers', async () => {
    const app = buildTestApp();

    const res = await request(app).get('/health');

    expect(res.status).toBe(200);
    expect(res.headers['x-request-id']).toBeTruthy();
    expect(res.headers['x-content-type-options']).toBe('nosniff');
    expect(res.body).toMatchObject({
      success: true,
      data: {
        status: 'ok',
        service: 'fridgewise-backend',
      },
    });
  });

  it('GET /api/v1/health/live returns 200 liveness response under API prefix', async () => {
    const app = buildTestApp();

    const res = await request(app).get('/api/v1/health/live');

    expect(res.status).toBe(200);
    expect(res.body).toMatchObject({
      success: true,
      data: {
        status: 'ok',
        service: 'fridgewise-backend',
      },
    });
  });

  it('GET /api/v1/health returns 200 readiness report through full Clean Architecture flow', async () => {
    const app = buildTestApp({
      providers: [
        {
          name: 'process',
          check: async () => ({ name: 'process', status: 'ok' }),
        },
      ],
    });

    const res = await request(app).get('/api/v1/health');

    expect(res.status).toBe(200);
    expect(res.body.success).toBe(true);
    expect(res.body.data.status).toBe('ok');
    expect(res.body.data.checks).toEqual([{ name: 'process', status: 'ok' }]);
  });

  it('GET /api/v1/health returns 503 when a dependency reports down', async () => {
    const app = buildTestApp({
      providers: [
        {
          name: 'supabase',
          check: async () => ({ name: 'supabase', status: 'down', message: 'Timeout' }),
        },
      ],
    });

    const res = await request(app).get('/api/v1/health');

    expect(res.status).toBe(503);
    expect(res.body.success).toBe(true);
    expect(res.body.data.status).toBe('down');
  });

  it('preserves x-request-id and error envelope when JSON body parsing fails', async () => {
    const app = buildTestApp({ jsonBodyLimit: '100b' });

    const malformed = await request(app)
      .post('/api/v1/health')
      .set('x-request-id', 'req-bad-json')
      .set('Content-Type', 'application/json')
      .send('{"invalid":');

    expect(malformed.status).toBe(400);
    expect(malformed.headers['x-request-id']).toBe('req-bad-json');
    expect(malformed.body).toMatchObject({
      success: false,
      error: {
        code: ERROR_CODES.VALIDATION_ERROR,
        requestId: 'req-bad-json',
      },
    });

    const oversized = await request(app)
      .post('/api/v1/health')
      .set('x-request-id', 'req-too-big')
      .send({ data: 'a'.repeat(500) });

    expect(oversized.status).toBe(413);
    expect(oversized.headers['x-request-id']).toBe('req-too-big');
    expect(oversized.body.error.code).toBe(ERROR_CODES.PAYLOAD_TOO_LARGE);
    expect(oversized.body.error.requestId).toBe('req-too-big');
  });

  it('does not enable Access-Control-Allow-Credentials when CORS_ORIGIN is wildcard *', async () => {
    const app = buildTestApp({ corsOrigin: '*' });

    const res = await request(app).get('/health').set('Origin', 'https://example.com');

    expect(res.status).toBe(200);
    expect(res.headers['access-control-allow-origin']).toBe('*');
    expect(res.headers['access-control-allow-credentials']).toBeUndefined();
  });

  it('returns standardized 404 envelope for unknown routes', async () => {
    const app = buildTestApp();

    const res = await request(app).get('/api/v1/non-existent');

    expect(res.status).toBe(404);
    expect(res.body).toMatchObject({
      success: false,
      error: {
        code: ERROR_CODES.NOT_FOUND,
      },
    });
    expect(res.body.error.requestId).toBe(res.headers['x-request-id']);
  });
});
