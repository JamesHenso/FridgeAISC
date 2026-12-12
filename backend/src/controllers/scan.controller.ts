import type { Request, Response } from 'express';
import type {
  CreateScanInput,
  ListScansOptions,
  UpdateScanItemInput,
} from '../models/scan.model.js';
import type { ScanService } from '../services/scan.service.js';
import { buildSuccessResponse } from '../utils/apiResponse.js';
import { AppError } from '../utils/appError.js';

export interface ScanController {
  createScan: (req: Request, res: Response) => Promise<void>;
  listScanHistory: (req: Request, res: Response) => Promise<void>;
  processScan: (req: Request, res: Response) => Promise<void>;
  getScan: (req: Request, res: Response) => Promise<void>;
  updateScanItem: (req: Request, res: Response) => Promise<void>;
  confirmScan: (req: Request, res: Response) => Promise<void>;
  cancelScan: (req: Request, res: Response) => Promise<void>;
}

function requireAuthContext(req: Request): { userId: string; accessToken: string } {
  if (!req.auth?.userId || !req.auth.accessToken) {
    throw AppError.unauthorized('Yêu cầu xác thực');
  }
  return req.auth;
}

/**
 * Creates HTTP controller handlers for OCR scan lifecycle and review endpoints.
 */
export function createScanController(scanService: ScanService): ScanController {
  return {
    async createScan(req, res) {
      const { userId, accessToken } = requireAuthContext(req);
      const { fridge_id: fridgeId } = req.params as { fridge_id: string };
      const input = req.body as CreateScanInput;
      const created = await scanService.createScan(accessToken, userId, fridgeId, input);
      res.status(201).json(buildSuccessResponse(created));
    },

    async listScanHistory(req, res) {
      const { userId, accessToken } = requireAuthContext(req);
      const { fridge_id: fridgeId } = req.params as { fridge_id: string };
      const { status, cursor, limit } = req.query as unknown as ListScansOptions;
      const result = await scanService.listScanHistory(accessToken, userId, fridgeId, {
        status,
        cursor,
        limit,
      });
      res.status(200).json(buildSuccessResponse(result.items, { next_cursor: result.nextCursor }));
    },

    async processScan(req, res) {
      const { userId, accessToken } = requireAuthContext(req);
      const { scan_id: scanId } = req.params as { scan_id: string };
      const result = await scanService.processScan(accessToken, userId, scanId);
      res.status(200).json(buildSuccessResponse(result));
    },

    async getScan(req, res) {
      const { accessToken } = requireAuthContext(req);
      const { scan_id: scanId } = req.params as { scan_id: string };
      const result = await scanService.getScan(accessToken, scanId);
      res.status(200).json(buildSuccessResponse(result));
    },

    async updateScanItem(req, res) {
      const { userId, accessToken } = requireAuthContext(req);
      const { scan_id: scanId, item_id: itemId } = req.params as {
        scan_id: string;
        item_id: string;
      };
      const patch = req.body as UpdateScanItemInput;
      const updated = await scanService.updateScanItem(accessToken, userId, scanId, itemId, patch);
      res.status(200).json(buildSuccessResponse(updated));
    },

    async confirmScan(req, res) {
      const { accessToken } = requireAuthContext(req);
      const { scan_id: scanId } = req.params as { scan_id: string };
      const idempotencyKey = req.header('idempotency-key')?.trim() ?? '';
      if (idempotencyKey.length === 0 || idempotencyKey.length > 128) {
        throw AppError.badRequest('Header Idempotency-Key bắt buộc (1–128 ký tự)', {
          location: 'header',
          path: 'Idempotency-Key',
        });
      }

      const result = await scanService.confirmScan(accessToken, scanId, idempotencyKey);
      res.status(200).json(buildSuccessResponse(result));
    },

    async cancelScan(req, res) {
      const { userId, accessToken } = requireAuthContext(req);
      const { scan_id: scanId } = req.params as { scan_id: string };
      const cancelled = await scanService.cancelScan(accessToken, userId, scanId);
      res.status(200).json(buildSuccessResponse(cancelled));
    },
  };
}
