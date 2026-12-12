import { describe, expect, it } from 'vitest';
import { buildErrorResponse, buildSuccessResponse } from '../../../src/utils/apiResponse.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

describe('AppError', () => {
  it('creates operational errors via factory methods', () => {
    const err = AppError.badRequest('Invalid input', [{ path: 'name', message: 'Required' }]);

    expect(err).toBeInstanceOf(Error);
    expect(err).toBeInstanceOf(AppError);
    expect(err.statusCode).toBe(400);
    expect(err.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(err.isOperational).toBe(true);
    expect(err.details).toEqual([{ path: 'name', message: 'Required' }]);
  });

  it('supports notFound, unauthorized, forbidden, conflict, rateLimited, payloadTooLarge, unsupportedMediaType, and internal factories', () => {
    expect(AppError.unauthorized().statusCode).toBe(401);
    expect(AppError.forbidden().statusCode).toBe(403);
    expect(AppError.notFound().statusCode).toBe(404);
    expect(AppError.conflict().statusCode).toBe(409);
    expect(AppError.rateLimited().statusCode).toBe(429);
    expect(AppError.payloadTooLarge().statusCode).toBe(413);
    expect(AppError.unsupportedMediaType().statusCode).toBe(415);
    expect(AppError.internal().statusCode).toBe(500);
    expect(AppError.serviceUnavailable().statusCode).toBe(503);

    const notFoundWithDetails = AppError.notFound('Missing scan', { reason: 'SCAN_NOT_FOUND' });
    expect(notFoundWithDetails.statusCode).toBe(404);
    expect(notFoundWithDetails.code).toBe(ERROR_CODES.NOT_FOUND);
    expect(notFoundWithDetails.message).toBe('Missing scan');
    expect(notFoundWithDetails.details).toEqual({ reason: 'SCAN_NOT_FOUND' });

    const rateLimitedWithDetails = AppError.rateLimited('Quota exceeded', {
      reason: 'SCAN_DAILY_QUOTA_EXCEEDED',
    });
    expect(rateLimitedWithDetails.statusCode).toBe(429);
    expect(rateLimitedWithDetails.code).toBe(ERROR_CODES.RATE_LIMITED);
    expect(rateLimitedWithDetails.message).toBe('Quota exceeded');
    expect(rateLimitedWithDetails.details).toEqual({ reason: 'SCAN_DAILY_QUOTA_EXCEEDED' });

    const tooLarge = AppError.payloadTooLarge('File exceeds 10MB', { reason: 'IMAGE_TOO_LARGE' });
    expect(tooLarge.statusCode).toBe(413);
    expect(tooLarge.code).toBe(ERROR_CODES.PAYLOAD_TOO_LARGE);
    expect(tooLarge.isOperational).toBe(true);
    expect(tooLarge.details).toEqual({ reason: 'IMAGE_TOO_LARGE' });

    const unsupported = AppError.unsupportedMediaType('Invalid image bytes', {
      reason: 'UNSUPPORTED_IMAGE_FORMAT',
    });
    expect(unsupported.statusCode).toBe(415);
    expect(unsupported.code).toBe(ERROR_CODES.UNSUPPORTED_MEDIA_TYPE);
    expect(unsupported.isOperational).toBe(true);
    expect(unsupported.details).toEqual({ reason: 'UNSUPPORTED_IMAGE_FORMAT' });
  });
});

describe('apiResponse', () => {
  it('builds a success response envelope with optional meta', () => {
    expect(buildSuccessResponse({ ok: true })).toEqual({
      success: true,
      data: { ok: true },
    });

    expect(buildSuccessResponse(['a'], { total: 1 })).toEqual({
      success: true,
      data: ['a'],
      meta: { total: 1 },
    });
  });

  it('builds an error response envelope without leaking undefined fields', () => {
    expect(buildErrorResponse(ERROR_CODES.NOT_FOUND, 'Resource not found')).toEqual({
      success: false,
      error: {
        code: ERROR_CODES.NOT_FOUND,
        message: 'Resource not found',
      },
    });

    expect(
      buildErrorResponse(ERROR_CODES.VALIDATION_ERROR, 'Bad payload', { field: 'email' }, 'req-1'),
    ).toEqual({
      success: false,
      error: {
        code: ERROR_CODES.VALIDATION_ERROR,
        message: 'Bad payload',
        details: { field: 'email' },
        requestId: 'req-1',
      },
    });
  });
});
