import type { Request, RequestHandler } from 'express';
import type { ZodIssue, ZodTypeAny } from 'zod';
import { AppError } from '../utils/appError.js';

export interface RequestValidationSchemas {
  body?: ZodTypeAny;
  query?: ZodTypeAny;
  params?: ZodTypeAny;
}

interface ValidationIssueDetail {
  location: 'body' | 'query' | 'params';
  path: string;
  message: string;
}

function formatZodIssues(
  location: ValidationIssueDetail['location'],
  issues: ZodIssue[],
): ValidationIssueDetail[] {
  return issues.map((issue) => ({
    location,
    path: issue.path.join('.'),
    message: issue.message,
  }));
}

function assignValidatedProperty(
  req: Request,
  key: 'body' | 'query' | 'params',
  value: unknown,
): void {
  // Express 5 defines `req.query` as a getter on the request prototype, so direct assignment throws.
  if (key === 'query') {
    Object.defineProperty(req, 'query', {
      value,
      configurable: true,
      enumerable: true,
      writable: true,
    });
    return;
  }

  req[key] = value;
}

/**
 * Validates `req.body`, `req.query`, and `req.params` using Zod schemas.
 * Forwards a structured `AppError` (400 VALIDATION_ERROR) if any schema fails.
 */
export function validateRequest(schemas: RequestValidationSchemas): RequestHandler {
  return (req, _res, next) => {
    const errors: ValidationIssueDetail[] = [];

    const targets: Array<{ key: 'body' | 'query' | 'params'; schema?: ZodTypeAny }> = [
      { key: 'params', schema: schemas.params },
      { key: 'query', schema: schemas.query },
      { key: 'body', schema: schemas.body },
    ];

    for (const target of targets) {
      if (!target.schema) {
        continue;
      }

      const parsed = target.schema.safeParse(req[target.key]);
      if (!parsed.success) {
        errors.push(...formatZodIssues(target.key, parsed.error.issues));
      } else {
        assignValidatedProperty(req, target.key, parsed.data);
      }
    }

    if (errors.length > 0) {
      next(AppError.badRequest('Request validation failed', errors));
      return;
    }

    next();
  };
}
