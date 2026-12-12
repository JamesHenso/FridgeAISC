import { type RequestHandler, Router } from 'express';
import type { FridgeController } from '../controllers/fridge.controller.js';
import type { HealthController } from '../controllers/health.controller.js';
import type { IngredientController } from '../controllers/ingredient.controller.js';
import type { ScanController } from '../controllers/scan.controller.js';
import type { SettingsController } from '../controllers/settings.controller.js';
import { createFridgeRouter } from './fridge.routes.js';
import { createHealthRouter } from './health.routes.js';
import { createIngredientRouter } from './ingredient.routes.js';
import { createFridgeScanRouter, createScanRouter } from './scan.routes.js';
import { createSettingsRouter } from './settings.routes.js';

export interface ApiRouterDependencies {
  healthController: HealthController;
  requireAuth?: RequestHandler;
  fridgeController?: FridgeController;
  settingsController?: SettingsController;
  scanController?: ScanController;
  ingredientController?: IngredientController;
}

/**
 * Composes all versioned API feature routers.
 */
export function createApiRouter(deps: ApiRouterDependencies): Router {
  const router = Router();

  router.use('/health', createHealthRouter(deps.healthController));

  if (deps.requireAuth && (deps.fridgeController || deps.scanController)) {
    const fridgesRouter = Router();
    const passThroughAuth: RequestHandler = (_req, _res, next) => next();

    fridgesRouter.use(deps.requireAuth);

    if (deps.fridgeController) {
      fridgesRouter.use(createFridgeRouter(deps.fridgeController, passThroughAuth));
    }

    if (deps.scanController) {
      fridgesRouter.use(createFridgeScanRouter(deps.scanController, passThroughAuth));
    }

    router.use('/fridges', fridgesRouter);
  }

  if (deps.requireAuth && deps.scanController) {
    router.use('/scans', createScanRouter(deps.scanController, deps.requireAuth));
  }

  if (deps.requireAuth && deps.ingredientController) {
    router.use('/ingredients', createIngredientRouter(deps.ingredientController, deps.requireAuth));
  }

  if (deps.requireAuth && deps.settingsController) {
    router.use('/settings', createSettingsRouter(deps.settingsController, deps.requireAuth));
  }

  return router;
}
