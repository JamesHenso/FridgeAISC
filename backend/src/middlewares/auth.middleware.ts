import type { RequestHandler } from 'express';
import type { AuthTokenVerifier } from '../models/auth.model.js';
import { AppError } from '../utils/appError.js';

/**
 * Extracts and verifies the Supabase Bearer JWT from the Authorization header.
 */
export function createAuthMiddleware(authVerifier: AuthTokenVerifier): RequestHandler {
  return async (req, _res, next) => {
    const authHeader = req.header('authorization');
    if (!authHeader || !authHeader.startsWith('Bearer ')) {
      next(AppError.unauthorized('Thiếu header Authorization Bearer token'));
      return;
    }

    const token = authHeader.slice('Bearer '.length).trim();
    if (token.length === 0) {
      next(AppError.unauthorized('Bearer token không hợp lệ'));
      return;
    }

    try {
      const user = await authVerifier.verifyAccessToken(token);
      req.auth = {
        userId: user.id,
        email: user.email,
        accessToken: user.accessToken,
      };
      next();
    } catch (err) {
      next(err);
    }
  };
}
