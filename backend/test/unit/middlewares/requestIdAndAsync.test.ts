import express from 'express';
import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { errorHandlerMiddleware } from '../../../src/middlewares/errorHandler.middleware.js';
import { requestIdMiddleware } from '../../../src/middlewares/requestId.middleware.js';
import { asyncHandler } from '../../../src/utils/asyncHandler.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

describe('requestIdMiddleware', () => {
  it('reuses a safe incoming x-request-id and replaces unsafe ones', async () => {
    const app = express();
    app.use(requestIdMiddleware);
    app.get('/id', (req, res) => {
      res.status(200).json({ requestId: req.requestId });
    });

    const reused = await request(app).get('/id').set('x-request-id', 'trace_abc-123.45');
    expect(reused.status).toBe(200);
    expect(reused.body.requestId).toBe('trace_abc-123.45');
    expect(reused.headers['x-request-id']).toBe('trace_abc-123.45');

    const replaced = await request(app).get('/id').set('x-request-id', 'bad id with spaces!');
    expect(replaced.status).toBe(200);
    expect(replaced.body.requestId).not.toBe('bad id with spaces!');
    expect(replaced.body.requestId).toMatch(
      /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i,
    );
  });
});

describe('asyncHandler & malformed JSON error handling', () => {
  it('forwards rejected async route errors to errorHandlerMiddleware', async () => {
    const app = express();
    app.use(express.json());
    app.use(requestIdMiddleware);
    app.get(
      '/async-fail',
      asyncHandler(async () => {
        throw AppError.forbidden('Access denied');
      }),
    );
    app.post('/json', (req, res) => {
      res.status(200).json(req.body);
    });
    app.use(errorHandlerMiddleware());

    const asyncRes = await request(app).get('/async-fail');
    expect(asyncRes.status).toBe(403);
    expect(asyncRes.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const badJsonRes = await request(app)
      .post('/json')
      .set('Content-Type', 'application/json')
      .send('{"broken":');
    expect(badJsonRes.status).toBe(400);
    expect(badJsonRes.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(badJsonRes.body.error.message).toBe('Malformed JSON payload');
  });
});
