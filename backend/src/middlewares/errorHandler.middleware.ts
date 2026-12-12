import type { ErrorRequestHandler } from 'express';
import type { Logger } from 'pino';
import { ZodError } from 'zod';
import { buildErrorResponse } from '../utils/apiResponse.js';
import { AppError, ERROR_CODES, type ErrorCode } from '../utils/appError.js';

export interface ErrorHandlerOptions {
  logger?: Logger;
  includeStack?: boolean;
}

interface HttpBodyParserError extends Error {
  status?: number;
  type?: string;
}

function resolveBodyParserError(
  err: unknown,
): { statusCode: number; code: ErrorCode; message: string } | null {
  if (!(err instanceof Error)) {
    return null;
  }

  const candidate = err as HttpBodyParserError;
  if (candidate.type === 'entity.too.large' || candidate.status === 413) {
    return {
      statusCode: 413,
      code: ERROR_CODES.PAYLOAD_TOO_LARGE,
      message: 'Request payload exceeds allowed size limit',
    };
  }
  if (candidate.type === 'encoding.unsupported' || candidate.status === 415) {
    return {
      statusCode: 415,
      code: ERROR_CODES.UNSUPPORTED_MEDIA_TYPE,
      message: 'Unsupported request content encoding or media type',
    };
  }
  if (err instanceof SyntaxError && candidate.status === 400) {
    return {
      statusCode: 400,
      code: ERROR_CODES.VALIDATION_ERROR,
      message: 'Malformed JSON payload',
    };
  }

  return null;
}

/**
 * Centralized Express error-handling middleware returning standardized error envelopes.
 */
export function errorHandlerMiddleware(options: ErrorHandlerOptions = {}): ErrorRequestHandler {
  const includeStack = options.includeStack ?? false;

  return (err, req, res, next) => {
    if (res.headersSent) {
      next(err);
      return;
    }

    const requestId = req.requestId;

    if (err instanceof AppError) {
      if (!err.isOperational || err.statusCode >= 500) {
        options.logger?.error({ err, requestId }, err.message);
      }

      if (
        err.statusCode === 429 &&
        typeof err.details === 'object' &&
        err.details !== null &&
        'retry_after_seconds' in err.details
      ) {
        const retryAfter = (err.details as { retry_after_seconds?: unknown }).retry_after_seconds;
        if (typeof retryAfter === 'number' && Number.isFinite(retryAfter) && retryAfter > 0) {
          res.setHeader('Retry-After', String(Math.max(1, Math.ceil(retryAfter))));
        }
      }

      res
        .status(err.statusCode)
        .json(buildErrorResponse(err.code, err.message, err.details, requestId));
      return;
    }

    if (err instanceof ZodError) {
      const details = err.issues.map((issue) => ({
        path: issue.path.join('.'),
        message: issue.message,
      }));
      res
        .status(400)
        .json(
          buildErrorResponse(
            ERROR_CODES.VALIDATION_ERROR,
            'Request validation failed',
            details,
            requestId,
          ),
        );
      return;
    }

    const bodyError = resolveBodyParserError(err);
    if (bodyError) {
      res
        .status(bodyError.statusCode)
        .json(buildErrorResponse(bodyError.code, bodyError.message, undefined, requestId));
      return;
    }

    options.logger?.error({ err, requestId }, 'Unhandled server error');

    const details =
      includeStack && err instanceof Error
        ? { name: err.name, message: err.message, stack: err.stack }
        : undefined;

    res
      .status(500)
      .json(
        buildErrorResponse(ERROR_CODES.INTERNAL_ERROR, 'Internal server error', details, requestId),
      );
  };
}
