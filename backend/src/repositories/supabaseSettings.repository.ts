import type {
  SettingsRepository,
  UpdateSettingsInput,
  UserSettings,
} from '../models/fridge.model.js';
import { AppError } from '../utils/appError.js';
import { type SupabaseHttpConfig, supabaseFetchJson } from './supabaseClient.js';

const SETTINGS_SELECT =
  'user_id,expiry_reminder_enabled,reminder_lead_days,quiet_hours_start,quiet_hours_end,timezone,active_fridge_id';

export class SupabaseSettingsRepository implements SettingsRepository {
  constructor(private readonly config: SupabaseHttpConfig) {}

  async getSettings(accessToken: string): Promise<UserSettings> {
    const rows = await supabaseFetchJson<UserSettings[]>(
      this.config,
      `/rest/v1/user_settings?select=${SETTINGS_SELECT}&limit=1`,
      { method: 'GET', accessToken },
    );

    const settings = rows[0];
    if (!settings) {
      throw AppError.notFound('Không tìm thấy cấu hình người dùng');
    }

    return settings;
  }

  async updateSettings(
    accessToken: string,
    userId: string,
    input: UpdateSettingsInput,
  ): Promise<UserSettings> {
    const encodedUserId = encodeURIComponent(userId);
    const rows = await supabaseFetchJson<UserSettings[]>(
      this.config,
      `/rest/v1/user_settings?user_id=eq.${encodedUserId}&select=${SETTINGS_SELECT}`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: input,
      },
    );

    const updated = rows[0];
    if (!updated) {
      throw AppError.notFound('Không tìm thấy cấu hình người dùng để cập nhật');
    }

    return updated;
  }
}
