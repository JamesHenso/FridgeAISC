import { Router } from 'express';
import type { HealthController } from '../controllers/health.controller.js';
import { asyncHandler } from '../utils/asyncHandler.js';

/**
 * Registers health and readiness routes under the versioned API router.
 */
export function createHealthRouter(controller: HealthController): Router {
  const router = Router();

  router.get('/', asyncHandler(controller.getReadiness));
  router.get('/live', controller.getLiveness);

  return router;
}
