import type { SmokeConfig } from './env.js';
import type { ApiCall } from './http.js';
import type { Recorder } from './recorder.js';
import type { Session, SupaConfig } from './supabase.js';

export interface SmokeContext {
  config: SmokeConfig;
  supa: SupaConfig;
  session: Session;
  api: ApiCall;
  rec: Recorder;
  /** user_settings.active_fridge_id resolved once at startup (may be null). */
  activeFridgeId: string | null;
  /** First fridge where the account is OWNER, if any (resolved at startup). */
  ownerFridgeId: string | null;
}

export interface SmokeScenario {
  name: string;
  feature: string;
  run: (ctx: SmokeContext) => Promise<void>;
}
