import pino, { type Logger, type LoggerOptions } from 'pino';
import type { AppConfig } from './env.js';

const REDACTED_PATHS = [
  'password',
  'token',
  'accessToken',
  'refreshToken',
  'serviceRoleKey',
  'apiKey',
  'databaseUrl',
  'req.headers.authorization',
  'req.headers.cookie',
  'req.headers.apikey',
  'req.headers["x-api-key"]',
  'req.headers["x-goog-api-key"]',
  'res.headers["set-cookie"]',
  'req.body.password',
  'req.body.token',
  'req.body.accessToken',
  'req.body.refreshToken',
  'err.config.headers.authorization',
  '*.password',
  '*.token',
  '*.accessToken',
  '*.refreshToken',
  '*.serviceRoleKey',
  '*.apiKey',
  '*.databaseUrl',
  '*.*.password',
  '*.*.token',
  '*.*.accessToken',
  '*.*.refreshToken',
  '*.*.serviceRoleKey',
  '*.*.apiKey',
  '*.*.databaseUrl',
];

/**
 * Creates a structured Pino logger with sensitive headers and token fields redacted.
 */
export function createLogger(
  config: Pick<AppConfig, 'APP_NAME' | 'LOG_LEVEL' | 'NODE_ENV'>,
): Logger {
  const options: LoggerOptions = {
    name: config.APP_NAME,
    level: config.NODE_ENV === 'test' ? 'silent' : config.LOG_LEVEL,
    redact: {
      paths: REDACTED_PATHS,
      censor: '[REDACTED]',
    },
  };

  if (config.NODE_ENV === 'development') {
    options.transport = {
      target: 'pino-pretty',
      options: {
        colorize: true,
        translateTime: 'SYS:standard',
        ignore: 'pid,hostname',
      },
    };
  }

  return pino(options);
}
