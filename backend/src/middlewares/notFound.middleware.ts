import type { RequestHandler } from 'express';
import { AppError } from '../utils/appError.js';

/**
 * Catches unmatched routes and forwards a standardized 404 AppError.
 */
export const notFoundMiddleware: RequestHandler = (req, _res, next) => {
  next(AppError.notFound(`Route ${req.method} ${req.originalUrl} not found`));
};
