import { describe, expect, it } from 'vitest';
import { parseEnv } from '../../../src/config/env.js';

describe('parseEnv', () => {
  it('returns safe defaults when optional variables are omitted', () => {
    const config = parseEnv({});

    expect(config.NODE_ENV).toBe('development');
    expect(config.HOST).toBe('0.0.0.0');
    expect(config.PORT).toBe(3000);
    expect(config.API_PREFIX).toBe('/api/v1');
    expect(config.LOG_LEVEL).toBe('info');
    expect(config.CORS_ORIGINS).toEqual(['http://localhost:3000']);
    expect(config.JSON_BODY_LIMIT).toBe('100kb');
    expect(config.SHUTDOWN_TIMEOUT_MS).toBe(10000);
    expect(config.APP_NAME).toBe('fridgewise-backend');
    expect(config.APP_VERSION).toBe('0.1.0');
  });

  it('parses comma-separated CORS_ORIGIN values and trims whitespace', () => {
    const config = parseEnv({
      NODE_ENV: 'production',
      PORT: '8080',
      CORS_ORIGIN: 'https://app.fridgewise.dev, https://admin.fridgewise.dev',
      API_PREFIX: '/api/v2',
    });

    expect(config.NODE_ENV).toBe('production');
    expect(config.PORT).toBe(8080);
    expect(config.API_PREFIX).toBe('/api/v2');
    expect(config.CORS_ORIGINS).toEqual([
      'https://app.fridgewise.dev',
      'https://admin.fridgewise.dev',
    ]);
  });

  it('rejects wildcard CORS_ORIGIN in production', () => {
    expect(() =>
      parseEnv({
        NODE_ENV: 'production',
        CORS_ORIGIN: '*',
      }),
    ).toThrow(/CORS_ORIGIN/i);
  });

  it('throws a descriptive error when PORT is invalid', () => {
    expect(() => parseEnv({ PORT: 'not-a-number' })).toThrow(/Invalid environment configuration/i);
    expect(() => parseEnv({ PORT: '70000' })).toThrow(/Invalid environment configuration/i);
  });

  it('throws when API_PREFIX does not start with a slash', () => {
    expect(() => parseEnv({ API_PREFIX: 'api/v1' })).toThrow(/API_PREFIX/);
  });

  it('parses Supabase and database environment variables and normalizes blank values', () => {
    const empty = parseEnv({
      SUPABASE_URL: '   ',
      SUPABASE_ANON_KEY: '',
      SUPABASE_API_KEY: '  ',
      DATABASE_URL: '',
    });

    expect(empty.SUPABASE_URL).toBeUndefined();
    expect(empty.SUPABASE_ANON_KEY).toBeUndefined();
    expect(empty.SUPABASE_API_KEY).toBeUndefined();
    expect(empty.DATABASE_URL).toBeUndefined();

    const configured = parseEnv({
      SUPABASE_URL: 'https://demo.supabase.co',
      SUPABASE_ANON_KEY: 'anon-key',
      SUPABASE_API_KEY: 'api-key',
      DATABASE_URL: 'postgresql://postgres:postgres@localhost:5432/fridgewise',
    });

    expect(configured.SUPABASE_URL).toBe('https://demo.supabase.co');
    expect(configured.SUPABASE_ANON_KEY).toBe('anon-key');
    expect(configured.SUPABASE_API_KEY).toBe('api-key');
    expect(configured.DATABASE_URL).toBe(
      'postgresql://postgres:postgres@localhost:5432/fridgewise',
    );
  });

  it('rejects an invalid SUPABASE_URL', () => {
    expect(() => parseEnv({ SUPABASE_URL: 'not-a-url' })).toThrow(/SUPABASE_URL/i);
  });

  it('applies OCR/Azure defaults when omitted', () => {
    const config = parseEnv({});

    expect(config.AZURE_OCR_BASE_URL).toBeUndefined();
    expect(config.OCR_PROVIDER_TIMEOUT_MS).toBe(25000);
    expect(config.OCR_DAILY_QUOTA_PER_FRIDGE).toBe(20);
    expect(config.OCR_MAX_IMAGES_PER_SCAN).toBe(4);
    expect(config.OCR_CATALOG_CACHE_TTL_MS).toBe(300000);
  });

  it('validates AZURE_OCR_BASE_URL and enforces numeric bounds for OCR_* env vars', () => {
    const emptyDisabled = parseEnv({
      AZURE_OCR_BASE_URL: '  ',
    });
    expect(emptyDisabled.AZURE_OCR_BASE_URL).toBeUndefined();

    const custom = parseEnv({
      AZURE_OCR_BASE_URL: '  http://127.0.0.1:8000  ',
      OCR_PROVIDER_TIMEOUT_MS: '5000',
      OCR_DAILY_QUOTA_PER_FRIDGE: '500',
      OCR_MAX_IMAGES_PER_SCAN: '1',
      OCR_CATALOG_CACHE_TTL_MS: '10000',
    });
    expect(custom.AZURE_OCR_BASE_URL).toBe('http://127.0.0.1:8000');
    expect(custom.OCR_PROVIDER_TIMEOUT_MS).toBe(5000);
    expect(custom.OCR_DAILY_QUOTA_PER_FRIDGE).toBe(500);
    expect(custom.OCR_MAX_IMAGES_PER_SCAN).toBe(1);
    expect(custom.OCR_CATALOG_CACHE_TTL_MS).toBe(10000);

    expect(() => parseEnv({ AZURE_OCR_BASE_URL: 'not-a-url' })).toThrow(/AZURE_OCR_BASE_URL/);
    expect(() => parseEnv({ OCR_PROVIDER_TIMEOUT_MS: '4999' })).toThrow(/OCR_PROVIDER_TIMEOUT_MS/);
    expect(() => parseEnv({ OCR_PROVIDER_TIMEOUT_MS: '60001' })).toThrow(/OCR_PROVIDER_TIMEOUT_MS/);
    expect(() => parseEnv({ OCR_DAILY_QUOTA_PER_FRIDGE: '0' })).toThrow(
      /OCR_DAILY_QUOTA_PER_FRIDGE/,
    );
    expect(() => parseEnv({ OCR_DAILY_QUOTA_PER_FRIDGE: '501' })).toThrow(
      /OCR_DAILY_QUOTA_PER_FRIDGE/,
    );
    expect(() => parseEnv({ OCR_MAX_IMAGES_PER_SCAN: '0' })).toThrow(/OCR_MAX_IMAGES_PER_SCAN/);
    expect(() => parseEnv({ OCR_MAX_IMAGES_PER_SCAN: '5' })).toThrow(/OCR_MAX_IMAGES_PER_SCAN/);
    expect(() => parseEnv({ OCR_CATALOG_CACHE_TTL_MS: '9999' })).toThrow(
      /OCR_CATALOG_CACHE_TTL_MS/,
    );
    expect(() =>
      parseEnv({
        OCR_CATALOG_CACHE_TTL_MS: '3600001',
      }),
    ).toThrow(/OCR_CATALOG_CACHE_TTL_MS/);
  });
});
