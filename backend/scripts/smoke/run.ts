/**
 * FW-Q3-03 feature-integration smoke runner.
 *
 *   npm run smoke                      -> run every scenario
 *   npm run smoke -- --only=health,ingredients
 *   npm run smoke -- --log=docs/evidence/f04c/SMOKE_PROFILE.md
 *
 * Read-only against the shared test account: the only write is a settings PATCH
 * that re-sends the current value (no-op round trip). Never logs secrets.
 */
import path from 'node:path';
import { loadSmokeConfig, maskEmail, REPO_ROOT } from './lib/env.js';
import { createApi } from './lib/http.js';
import { Recorder } from './lib/recorder.js';
import { signIn } from './lib/supabase.js';
import type { SmokeContext, SmokeScenario } from './lib/types.js';
import authScenario from './scenarios/auth.js';
import fridgesSettingsScenario from './scenarios/fridges-settings.js';
import healthScenario from './scenarios/health.js';
import ingredientsScenario from './scenarios/ingredients.js';
import profileScenario from './scenarios/profile.js';
import recipeDetailScenario from './scenarios/recipe-detail.js';
import recipesDatasetScenario from './scenarios/recipes-dataset.js';
import scansScenario from './scenarios/scans.js';

const SCENARIOS: SmokeScenario[] = [
  healthScenario,
  authScenario,
  fridgesSettingsScenario,
  ingredientsScenario,
  profileScenario,
  recipeDetailScenario,
  recipesDatasetScenario,
  scansScenario,
];

const onlyArg = process.argv.find((arg) => arg.startsWith('--only='));
const only = onlyArg
  ? new Set(
      onlyArg
        .slice('--only='.length)
        .split(',')
        .map((name) => name.trim())
        .filter(Boolean),
    )
  : null;

const selected = only ? SCENARIOS.filter((scenario) => only.has(scenario.name)) : SCENARIOS;
if (only && selected.length === 0) {
  console.error(
    `--only did not match any scenario. Available: ${SCENARIOS.map((s) => s.name).join(', ')}`,
  );
  process.exit(2);
}

const runId = Math.random().toString(36).slice(2, 10);
const config = loadSmokeConfig();
const api = createApi(config.apiBaseUrl, runId);
const rec = new Recorder();

interface SettingsData {
  active_fridge_id: string | null;
}
interface FridgeSummary {
  id: string;
  role: string;
}

process.stdout.write(
  `smoke run ${runId} against ${new URL(config.apiBaseUrl).host} as ${maskEmail(config.email)}\n`,
);

const session = await signIn(
  { supabaseUrl: config.supabaseUrl, supabaseAnonKey: config.supabaseAnonKey },
  config.email,
  config.password,
);

const settingsRes = await api<unknown>('GET', '/settings', { token: session.accessToken });
const activeFridgeId =
  settingsRes.status === 200
    ? ((settingsRes.json as { data?: SettingsData }).data?.active_fridge_id ?? null)
    : null;

const fridgesRes = await api<unknown>('GET', '/fridges', { token: session.accessToken });
const ownerFridgeId =
  fridgesRes.status === 200
    ? (((fridgesRes.json as { data?: FridgeSummary[] }).data ?? []).find((f) => f.role === 'OWNER')
        ?.id ?? null)
    : null;

const ctx: SmokeContext = {
  config,
  supa: { supabaseUrl: config.supabaseUrl, supabaseAnonKey: config.supabaseAnonKey },
  session,
  api,
  rec,
  activeFridgeId,
  ownerFridgeId,
};

for (const scenario of selected) {
  try {
    await scenario.run(ctx);
  } catch (error) {
    // Scenario-level crash (e.g. missing active fridge) -> record one FAIL row.
    await rec.step(scenario.name, scenario.feature, 'smoke', 'scenario crashed', async () => {
      throw error;
    });
  }
}

rec.printConsoleTable();
const logArg = process.argv.find((arg) => arg.startsWith('--log='));
const logPath = logArg
  ? path.resolve(REPO_ROOT, logArg.slice('--log='.length))
  : path.join(REPO_ROOT, 'docs', 'evidence', 'q3-03', 'SMOKE_LOG.md');
rec.writeMarkdownLog(logPath, {
  runId,
  apiBaseUrl: config.apiBaseUrl,
  maskedEmail: maskEmail(config.email),
});
process.stdout.write(`log written: ${logPath}\n`);

process.exit(rec.failCount > 0 ? 1 : 0);
