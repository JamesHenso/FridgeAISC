import type { Request, Response } from 'express';
import type { HealthService } from '../services/health.service.js';
import { buildSuccessResponse } from '../utils/apiResponse.js';

export interface HealthController {
  getLiveness: (req: Request, res: Response) => void;
  getReadiness: (req: Request, res: Response) => Promise<void>;
}

/**
 * Creates HTTP controller handlers for liveness and readiness endpoints.
 */
export function createHealthController(healthService: HealthService): HealthController {
  return {
    getLiveness(_req, res) {
      const report = healthService.getLiveness();
      res.status(200).json(buildSuccessResponse(report));
    },

    async getReadiness(_req, res) {
      const report = await healthService.getReadiness();
      const statusCode = report.status === 'down' ? 503 : 200;
      res.status(statusCode).json(buildSuccessResponse(report));
    },
  };
}
