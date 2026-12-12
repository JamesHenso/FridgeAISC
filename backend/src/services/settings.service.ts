import type {
  FridgeRepository,
  SettingsRepository,
  UpdateSettingsInput,
  UserSettings,
} from '../models/fridge.model.js';
import { AppError } from '../utils/appError.js';

export class SettingsService {
  constructor(
    private readonly settingsRepository: SettingsRepository,
    private readonly fridgeRepository: FridgeRepository,
  ) {}

  async getSettings(accessToken: string): Promise<UserSettings> {
    return this.settingsRepository.getSettings(accessToken);
  }

  async updateSettings(
    accessToken: string,
    userId: string,
    input: UpdateSettingsInput,
  ): Promise<UserSettings> {
    if (input.active_fridge_id !== undefined && input.active_fridge_id !== null) {
      const fridges = await this.fridgeRepository.listMyFridges(accessToken, userId);
      const isMember = fridges.some((fridge) => fridge.id === input.active_fridge_id);
      if (!isMember) {
        throw AppError.forbidden('Bạn không có quyền truy cập tủ lạnh này');
      }
    }

    return this.settingsRepository.updateSettings(accessToken, userId, input);
  }
}
