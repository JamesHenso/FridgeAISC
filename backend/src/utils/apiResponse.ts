import type { ErrorCode } from './appError.js';

export interface ApiSuccessResponse<T> {
  success: true;
  data: T;
  meta?: Record<string, unknown>;
}

export interface ApiErrorPayload {
  code: ErrorCode | string;
  message: string;
  details?: unknown;
  requestId?: string;
}

export interface ApiErrorResponse {
  success: false;
  error: ApiErrorPayload;
}

/**
 * Builds a standardized success API response envelope.
 */
export function buildSuccessResponse<T>(
  data: T,
  meta?: Record<string, unknown>,
): ApiSuccessResponse<T> {
  return meta !== undefined ? { success: true, data, meta } : { success: true, data };
}

/**
 * Builds a standardized error API response envelope without undefined keys.
 */
export function buildErrorResponse(
  code: ErrorCode | string,
  message: string,
  details?: unknown,
  requestId?: string,
): ApiErrorResponse {
  const error: ApiErrorPayload = { code, message };

  if (details !== undefined) {
    error.details = details;
  }
  if (requestId !== undefined) {
    error.requestId = requestId;
  }

  return { success: false, error };
}
