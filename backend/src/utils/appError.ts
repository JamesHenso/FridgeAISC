/**
 * Stable application error codes aligned with API contract conventions.
 */
export const ERROR_CODES = {
  VALIDATION_ERROR: 'VALIDATION_ERROR',
  UNAUTHORIZED: 'UNAUTHORIZED',
  FORBIDDEN: 'FORBIDDEN',
  NOT_FOUND: 'NOT_FOUND',
  CONFLICT: 'CONFLICT',
  PAYLOAD_TOO_LARGE: 'PAYLOAD_TOO_LARGE',
  UNSUPPORTED_MEDIA_TYPE: 'UNSUPPORTED_MEDIA_TYPE',
  RATE_LIMITED: 'RATE_LIMITED',
  INTERNAL_ERROR: 'INTERNAL_ERROR',
  SERVICE_UNAVAILABLE: 'SERVICE_UNAVAILABLE',
} as const;

export type ErrorCode = (typeof ERROR_CODES)[keyof typeof ERROR_CODES];

export interface AppErrorOptions {
  statusCode: number;
  code: ErrorCode;
  message: string;
  isOperational?: boolean;
  details?: unknown;
  cause?: unknown;
}

/**
 * Operational application error carrying an HTTP status code and stable error code.
 */
export class AppError extends Error {
  public readonly statusCode: number;
  public readonly code: ErrorCode;
  public readonly isOperational: boolean;
  public readonly details?: unknown;

  constructor(options: AppErrorOptions) {
    super(options.message, options.cause !== undefined ? { cause: options.cause } : undefined);
    this.name = 'AppError';
    this.statusCode = options.statusCode;
    this.code = options.code;
    this.isOperational = options.isOperational ?? true;
    this.details = options.details;
    Object.setPrototypeOf(this, new.target.prototype);
  }

  static badRequest(message = 'Validation failed', details?: unknown): AppError {
    return new AppError({
      statusCode: 400,
      code: ERROR_CODES.VALIDATION_ERROR,
      message,
      details,
    });
  }

  static unauthorized(message = 'Authentication required'): AppError {
    return new AppError({
      statusCode: 401,
      code: ERROR_CODES.UNAUTHORIZED,
      message,
    });
  }

  static forbidden(message = 'You do not have permission to perform this action'): AppError {
    return new AppError({
      statusCode: 403,
      code: ERROR_CODES.FORBIDDEN,
      message,
    });
  }

  static notFound(message = 'Resource not found', details?: unknown): AppError {
    return new AppError({
      statusCode: 404,
      code: ERROR_CODES.NOT_FOUND,
      message,
      details,
    });
  }

  static conflict(message = 'Resource conflict', details?: unknown): AppError {
    return new AppError({
      statusCode: 409,
      code: ERROR_CODES.CONFLICT,
      message,
      details,
    });
  }

  static payloadTooLarge(message = 'Payload too large', details?: unknown): AppError {
    return new AppError({
      statusCode: 413,
      code: ERROR_CODES.PAYLOAD_TOO_LARGE,
      message,
      details,
    });
  }

  static unsupportedMediaType(message = 'Unsupported media type', details?: unknown): AppError {
    return new AppError({
      statusCode: 415,
      code: ERROR_CODES.UNSUPPORTED_MEDIA_TYPE,
      message,
      details,
    });
  }

  static rateLimited(message = 'Too many requests', details?: unknown): AppError {
    return new AppError({
      statusCode: 429,
      code: ERROR_CODES.RATE_LIMITED,
      message,
      details,
    });
  }

  static internal(message = 'Internal server error', cause?: unknown): AppError {
    return new AppError({
      statusCode: 500,
      code: ERROR_CODES.INTERNAL_ERROR,
      message,
      isOperational: false,
      cause,
    });
  }

  static serviceUnavailable(
    message = 'Service temporarily unavailable',
    details?: unknown,
  ): AppError {
    return new AppError({
      statusCode: 503,
      code: ERROR_CODES.SERVICE_UNAVAILABLE,
      message,
      details,
    });
  }
}
