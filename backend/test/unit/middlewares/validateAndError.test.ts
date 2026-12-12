import express from 'express';
import request from 'supertest';
import { describe, expect, it } from 'vitest';
import { z } from 'zod';
import { errorHandlerMiddleware } from '../../../src/middlewares/errorHandler.middleware.js';
import { requestIdMiddleware } from '../../../src/middlewares/requestId.middleware.js';
import { validateRequest } from '../../../src/middlewares/validate.middleware.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

describe('validateRequest & errorHandlerMiddleware', () => {
  it('validates body/query/params and strips unknown fields by default', async () => {
    const app = express();
    app.use(requestIdMiddleware);
    app.use(express.json());

    const schema = {
      params: z.object({
        fridgeId: z.string().uuid(),
      }),
      body: z.object({
        name: z.string().min(2),
      }),
      query: z.object({
        limit: z.coerce.number().int().min(1).max(50).default(10),
      }),
    };

    app.post('/fridges/:fridgeId/items', validateRequest(schema), (req, res) => {
      res.status(200).json({ params: req.params, body: req.body, query: req.query });
    });

    app.use(errorHandlerMiddleware({ includeStack: false }));

    const fridgeId = '550e8400-e29b-41d4-a716-446655440000';
    const validRes = await request(app)
      .post(`/fridges/${fridgeId}/items?limit=5`)
      .send({ name: 'Milk', unexpectedField: 'ignore-me' });

    expect(validRes.status).toBe(200);
    expect(validRes.body).toEqual({
      params: { fridgeId },
      body: { name: 'Milk' },
      query: { limit: 5 },
    });

    const invalidRes = await request(app)
      .post('/fridges/not-a-uuid/items?limit=999')
      .set('x-request-id', 'req-test-123')
      .send({ name: 'A' });

    expect(invalidRes.status).toBe(400);
    expect(invalidRes.headers['x-request-id']).toBe('req-test-123');
    expect(invalidRes.body).toMatchObject({
      success: false,
      error: {
        code: ERROR_CODES.VALIDATION_ERROR,
        requestId: 'req-test-123',
      },
    });
    expect(invalidRes.body.error.details).toHaveLength(3);
  });

  it('maps oversized payloads to 413 PAYLOAD_TOO_LARGE with requestId preserved', async () => {
    const app = express();
    app.use(requestIdMiddleware);
    app.use(express.json({ limit: '100b' }));
    app.post('/items', (req, res) => {
      res.status(200).json(req.body);
    });
    app.use(errorHandlerMiddleware({ includeStack: false }));

    const res = await request(app)
      .post('/items')
      .set('x-request-id', 'req-large-1')
      .send({ payload: 'x'.repeat(500) });

    expect(res.status).toBe(413);
    expect(res.headers['x-request-id']).toBe('req-large-1');
    expect(res.body).toEqual({
      success: false,
      error: {
        code: ERROR_CODES.PAYLOAD_TOO_LARGE,
        message: 'Request payload exceeds allowed size limit',
        requestId: 'req-large-1',
      },
    });
  });

  it('formats unexpected errors as 500 INTERNAL_ERROR without leaking details when includeStack is false', async () => {
    const app = express();
    app.use(requestIdMiddleware);
    app.get('/boom', () => {
      throw new Error('secret db connection string');
    });
    app.get('/known', () => {
      throw AppError.conflict('Already exists');
    });
    app.use(errorHandlerMiddleware({ includeStack: false }));

    const boomRes = await request(app).get('/boom');
    expect(boomRes.status).toBe(500);
    expect(boomRes.body.error.code).toBe(ERROR_CODES.INTERNAL_ERROR);
    expect(boomRes.body.error.message).toBe('Internal server error');
    expect(JSON.stringify(boomRes.body)).not.toContain('secret db connection string');

    const knownRes = await request(app).get('/known');
    expect(knownRes.status).toBe(409);
    expect(knownRes.body.error.code).toBe(ERROR_CODES.CONFLICT);
    expect(knownRes.body.error.message).toBe('Already exists');
  });
});
