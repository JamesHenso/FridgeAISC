import type { Request, Response } from 'express';
import type { UpdateSettingsInput } from '../models/fridge.model.js';
import type { SettingsService } from '../services/settings.service.js';
import { buildSuccessResponse } from '../utils/apiResponse.js';
import { AppError } from '../utils/appError.js';

export interface SettingsController {
  getSettings: (req: Request, res: Response) => Promise<void>;
  updateSettings: (req: Request, res: Response) => Promise<void>;
}

function requireAuth(req: Request): { userId: string; accessToken: string } {
  if (!req.auth) {
    throw AppError.unauthorized('Yêu cầu xác thực');
  }
  return req.auth;
}

export function createSettingsController(settingsService: SettingsService): SettingsController {
  return {
    async getSettings(req, res) {
      const { accessToken } = requireAuth(req);
      const settings = await settingsService.getSettings(accessToken);
      res.status(200).json(buildSuccessResponse(settings));
    },

    async updateSettings(req, res) {
      const { userId, accessToken } = requireAuth(req);
      const input = req.body as UpdateSettingsInput;
      const updated = await settingsService.updateSettings(accessToken, userId, input);
      res.status(200).json(buildSuccessResponse(updated));
    },
  };
}
