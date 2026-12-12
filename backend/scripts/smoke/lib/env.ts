import path from 'node:path';
import { fileURLToPath } from 'node:url';
import dotenv from 'dotenv';

const __dirname = path.dirname(fileURLToPath(import.meta.url));

/** backend/ root (scripts/smoke/lib -> backend) and the repo root above it. */
export const BACKEND_ROOT = path.resolve(__dirname, '..', '..', '..');
export const REPO_ROOT = path.resolve(BACKEND_ROOT, '..');

export interface SmokeConfig {
  supabaseUrl: string;
  supabaseAnonKey: string;
  email: string;
  password: string;
  /** Full API base including the versioned prefix (default http://localhost:3000/api/v1). */
  apiBaseUrl: string;
  /** Optional exact expectations for the seed dataset. */
  expectRecipes?: number;
  expectCategories?: number;
}

const REQUIRED_VARS = [
  'SUPABASE_URL',
  'SUPABASE_ANON_KEY',
  'SMOKE_EMAIL',
  'SMOKE_PASSWORD',
] as const;

/**
 * Loads backend/.env and validates the smoke configuration. On missing required
 * variables this prints ONLY the variable names (never values) and exits with 2.
 */
export function loadSmokeConfig(): SmokeConfig {
  dotenv.config({ path: path.join(BACKEND_ROOT, '.env'), quiet: true });

  const missing = REQUIRED_VARS.filter((name) => !process.env[name]);
  if (missing.length > 0) {
    console.error(`Missing required env vars (names only): ${missing.join(', ')}`);
    console.error(`Add them to ${path.join(BACKEND_ROOT, '.env')} and re-run.`);
    process.exit(2);
  }

  return {
    supabaseUrl: process.env['SUPABASE_URL']!,
    supabaseAnonKey: process.env['SUPABASE_ANON_KEY']!,
    email: process.env['SMOKE_EMAIL']!,
    password: process.env['SMOKE_PASSWORD']!,
    apiBaseUrl: process.env['SMOKE_API_URL'] ?? 'http://localhost:3000/api/v1',
    expectRecipes: parseOptionalInt(process.env['SMOKE_EXPECT_RECIPES']),
    expectCategories: parseOptionalInt(process.env['SMOKE_EXPECT_CATEGORIES']),
  };
}

function parseOptionalInt(raw: string | undefined): number | undefined {
  if (raw === undefined || raw.trim() === '') return undefined;
  const value = Number.parseInt(raw, 10);
  return Number.isFinite(value) ? value : undefined;
}

/** Masks an email for logs, e.g. t***@gmail.com. */
export function maskEmail(email: string): string {
  const [local = '', domain = ''] = email.split('@');
  const head = local.slice(0, 1);
  return domain ? `${head}***@${domain}` : `${head}***`;
}
