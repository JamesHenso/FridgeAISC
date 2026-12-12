import cors from 'cors';
import express, { type Express } from 'express';
import helmet from 'helmet';
import type { Logger } from 'pino';
import type { AppConfig } from './config/env.js';
import { createFridgeController } from './controllers/fridge.controller.js';
import { createHealthController } from './controllers/health.controller.js';
import { createIngredientController } from './controllers/ingredient.controller.js';
import { createScanController } from './controllers/scan.controller.js';
import { createSettingsController } from './controllers/settings.controller.js';
import { createAuthMiddleware } from './middlewares/auth.middleware.js';
import { errorHandlerMiddleware } from './middlewares/errorHandler.middleware.js';
import { createHttpLoggerMiddleware } from './middlewares/httpLogger.middleware.js';
import { notFoundMiddleware } from './middlewares/notFound.middleware.js';
import { requestIdMiddleware } from './middlewares/requestId.middleware.js';
import type { AuthTokenVerifier } from './models/auth.model.js';
import { createApiRouter } from './routes/index.js';
import type { FridgeService } from './services/fridge.service.js';
import type { HealthService } from './services/health.service.js';
import type { IngredientService } from './services/ingredient.service.js';
import type { ScanService } from './services/scan.service.js';
import type { SettingsService } from './services/settings.service.js';

export interface CreateAppDependencies {
  config: AppConfig;
  logger: Logger;
  healthService: HealthService;
  authVerifier?: AuthTokenVerifier;
  fridgeService?: FridgeService;
  settingsService?: SettingsService;
  scanService?: ScanService;
  ingredientService?: IngredientService;
}

/**
 * Express application factory (composition root without calling `listen()`).
 */
export function createApp({
  config,
  logger,
  healthService,
  authVerifier,
  fridgeService,
  settingsService,
  scanService,
  ingredientService,
}: CreateAppDependencies): Express {
  const app = express();
  const hasWildcardCors = config.CORS_ORIGINS.includes('*');

  app.disable('x-powered-by');
  app.use(requestIdMiddleware);
  app.use(createHttpLoggerMiddleware(logger));
  app.use(helmet());
  app.use(
    cors({
      origin: hasWildcardCors ? '*' : config.CORS_ORIGINS,
      credentials: !hasWildcardCors,
    }),
  );
  app.use(express.json({ limit: config.JSON_BODY_LIMIT }));

  const healthController = createHealthController(healthService);
  const requireAuth = authVerifier ? createAuthMiddleware(authVerifier) : undefined;
  const fridgeController = fridgeService ? createFridgeController(fridgeService) : undefined;
  const settingsController = settingsService
    ? createSettingsController(settingsService)
    : undefined;
  const scanController = scanService ? createScanController(scanService) : undefined;
  const ingredientController = ingredientService
    ? createIngredientController(ingredientService)
    : undefined;

  // Infrastructure liveness probe outside API version prefix
  app.get('/health', healthController.getLiveness);

  // Versioned API routes
  app.use(
    config.API_PREFIX,
    createApiRouter({
      healthController,
      requireAuth,
      fridgeController,
      settingsController,
      scanController,
      ingredientController,
    }),
  );

  app.use(notFoundMiddleware);
  app.use(
    errorHandlerMiddleware({
      logger,
      includeStack: config.NODE_ENV === 'development',
    }),
  );

  return app;
}
