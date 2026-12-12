import type { Request, Response } from 'express';
import { INVITE_CODE_TTL_DEFAULT_DAYS, type FridgeService } from '../services/fridge.service.js';
import { buildSuccessResponse } from '../utils/apiResponse.js';
import { AppError } from '../utils/appError.js';

export interface FridgeController {
  listMyFridges: (req: Request, res: Response) => Promise<void>;
  createFridge: (req: Request, res: Response) => Promise<void>;
  ensureDefaultFridge: (req: Request, res: Response) => Promise<void>;
  renameFridge: (req: Request, res: Response) => Promise<void>;
  joinFridge: (req: Request, res: Response) => Promise<void>;
  getInviteCode: (req: Request, res: Response) => Promise<void>;
  rotateInviteCode: (req: Request, res: Response) => Promise<void>;
}

function requireAuth(req: Request): { userId: string; accessToken: string } {
  if (!req.auth) {
    throw AppError.unauthorized('Yêu cầu xác thực');
  }
  return req.auth;
}

export function createFridgeController(fridgeService: FridgeService): FridgeController {
  return {
    async listMyFridges(req, res) {
      const { accessToken, userId } = requireAuth(req);
      const fridges = await fridgeService.listMyFridges(accessToken, userId);
      res.status(200).json(buildSuccessResponse(fridges));
    },

    async createFridge(req, res) {
      const { accessToken, userId } = requireAuth(req);
      const idempotencyKey = req.header('idempotency-key')?.trim() ?? '';
      if (idempotencyKey.length === 0 || idempotencyKey.length > 128) {
        throw AppError.badRequest('Header Idempotency-Key bắt buộc (1–128 ký tự)', {
          location: 'header',
          path: 'Idempotency-Key',
        });
      }

      const { name } = req.body as { name: string };
      const created = await fridgeService.createFridge(accessToken, userId, name, idempotencyKey);
      res.status(201).json(buildSuccessResponse(created));
    },

    async ensureDefaultFridge(req, res) {
      const { accessToken } = requireAuth(req);
      const result = await fridgeService.ensureDefaultFridge(accessToken);
      res.status(200).json(buildSuccessResponse(result));
    },

    async renameFridge(req, res) {
      const { accessToken, userId } = requireAuth(req);
      const { fridge_id: fridgeId } = req.params as { fridge_id: string };
      const { name } = req.body as { name: string };
      const updated = await fridgeService.renameFridge(accessToken, userId, fridgeId, name);
      res.status(200).json(buildSuccessResponse(updated));
    },

    async joinFridge(req, res) {
      const { accessToken } = requireAuth(req);
      const { invite_code: inviteCode } = req.body as { invite_code: string };
      const result = await fridgeService.joinFridge(accessToken, inviteCode);
      res.status(200).json(buildSuccessResponse(result));
    },

    async getInviteCode(req, res) {
      const { accessToken, userId } = requireAuth(req);
      const { fridge_id: fridgeId } = req.params as { fridge_id: string };
      const result = await fridgeService.getInviteCode(accessToken, userId, fridgeId);
      res.status(200).json(buildSuccessResponse(result));
    },

    async rotateInviteCode(req, res) {
      const { accessToken, userId } = requireAuth(req);
      const { fridge_id: fridgeId } = req.params as { fridge_id: string };
      const { ttl_days: ttlDays } = (req.body ?? {}) as { ttl_days?: number };
      const result = await fridgeService.rotateInviteCode(
        accessToken,
        userId,
        fridgeId,
        ttlDays ?? INVITE_CODE_TTL_DEFAULT_DAYS,
      );
      res.status(200).json(buildSuccessResponse(result));
    },
  };
}
