import dotenv from 'dotenv';
import { z } from 'zod';

const optionalNonEmptyString = () =>
  z
    .string()
    .trim()
    .optional()
    .transform((v) => (v && v.length > 0 ? v : undefined));

const envSchema = z.object({
  NODE_ENV: z.enum(['development', 'test', 'production']).default('development'),
  HOST: z.string().trim().min(1).default('0.0.0.0'),
  PORT: z.coerce.number().int().min(1).max(65535).default(3000),
  API_PREFIX: z
    .string()
    .trim()
    .refine((value) => value.startsWith('/'), {
      message: 'API_PREFIX must start with "/"',
    })
    .default('/api/v1'),
  SHUTDOWN_TIMEOUT_MS: z.coerce.number().int().positive().default(10000),
  LOG_LEVEL: z.enum(['fatal', 'error', 'warn', 'info', 'debug', 'trace', 'silent']).default('info'),
  CORS_ORIGIN: z.string().trim().min(1).default('http://localhost:3000'),
  JSON_BODY_LIMIT: z.string().trim().min(1).default('100kb'),
  APP_NAME: z.string().trim().min(1).default('fridgewise-backend'),
  APP_VERSION: z.string().trim().min(1).default('0.1.0'),
  SUPABASE_URL: optionalNonEmptyString().pipe(
    z.string().url('SUPABASE_URL must be a valid URL').optional(),
  ),
  SUPABASE_ANON_KEY: optionalNonEmptyString(),
  SUPABASE_API_KEY: optionalNonEmptyString(),
  DATABASE_URL: optionalNonEmptyString(),
  AZURE_OCR_BASE_URL: optionalNonEmptyString().pipe(
    z.string().url('AZURE_OCR_BASE_URL must be a valid URL').optional(),
  ),
  OCR_PROVIDER_TIMEOUT_MS: z.coerce.number().int().min(5000).max(60000).default(25000),
  OCR_DAILY_QUOTA_PER_FRIDGE: z.coerce.number().int().min(1).max(500).default(20),
  OCR_MAX_IMAGES_PER_SCAN: z.coerce.number().int().min(1).max(4).default(4),
  OCR_CATALOG_CACHE_TTL_MS: z.coerce.number().int().min(10000).max(3600000).default(300000),
});

export type RawEnvConfig = z.infer<typeof envSchema>;

export interface AppConfig extends Omit<RawEnvConfig, 'CORS_ORIGIN'> {
  CORS_ORIGINS: string[];
}

/**
 * Parses and validates raw environment variables, throwing a descriptive error on invalid input.
 */
export function parseEnv(rawEnv: Record<string, string | undefined> = process.env): AppConfig {
  const result = envSchema.safeParse(rawEnv);

  if (!result.success) {
    const formatted = result.error.issues
      .map((issue) => `${issue.path.join('.') || 'env'}: ${issue.message}`)
      .join('; ');
    throw new Error(`Invalid environment configuration: ${formatted}`);
  }

  const { CORS_ORIGIN, ...rest } = result.data;
  const origins = CORS_ORIGIN.split(',')
    .map((origin) => origin.trim())
    .filter((origin) => origin.length > 0);

  if (origins.length === 0) {
    throw new Error(
      'Invalid environment configuration: CORS_ORIGIN must include at least one origin',
    );
  }

  if (rest.NODE_ENV === 'production' && origins.includes('*')) {
    throw new Error(
      'Invalid environment configuration: CORS_ORIGIN cannot include "*" when NODE_ENV=production',
    );
  }

  return {
    ...rest,
    CORS_ORIGINS: origins,
  };
}

/**
 * Loads `.env` (if present) and returns validated application configuration.
 */
export function loadConfig(): AppConfig {
  dotenv.config();
  return parseEnv(process.env);
}
