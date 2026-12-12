import type { Server } from 'node:http';
import { createApp } from './app.js';
import { type AppConfig, loadConfig } from './config/env.js';
import { createLogger } from './config/logger.js';
import type { OcrProvider } from './models/ocr.model.js';
import { AzureOcrProvider } from './repositories/ocr/index.js';
import { SupabaseAuthVerifier } from './repositories/supabaseAuth.verifier.js';
import { SupabaseCatalogRepository } from './repositories/supabaseCatalog.repository.js';
import { SupabaseFridgeRepository } from './repositories/supabaseFridge.repository.js';
import { SupabaseScanRepository } from './repositories/supabaseScan.repository.js';
import { SupabaseSettingsRepository } from './repositories/supabaseSettings.repository.js';
import { SupabaseStorageClient } from './repositories/supabaseStorage.client.js';
import { FridgeService } from './services/fridge.service.js';
import { HealthService } from './services/health.service.js';
import { IngredientService } from './services/ingredient.service.js';
import { ScanService } from './services/scan.service.js';
import { SettingsService } from './services/settings.service.js';

function buildOcrProvider(config: AppConfig): OcrProvider | undefined {
  const baseUrl = config.AZURE_OCR_BASE_URL;
  if (!baseUrl) {
    return undefined;
  }

  return new AzureOcrProvider({
    baseUrl,
    timeoutMs: config.OCR_PROVIDER_TIMEOUT_MS,
  });
}

function createShutdownHandler(
  server: Server,
  timeoutMs: number,
  logger: ReturnType<typeof createLogger>,
): (signal: string, exitCode?: number) => void {
  let shuttingDown = false;

  return (signal: string, exitCode = 0) => {
    if (shuttingDown) {
      return;
    }
    shuttingDown = true;
    logger.info({ signal }, 'Shutdown initiated, closing HTTP server');

    const forceTimer = setTimeout(() => {
      logger.error({ timeoutMs }, 'Graceful shutdown timed out, forcing exit');
      process.exit(1);
    }, timeoutMs);
    forceTimer.unref();

    server.close((err) => {
      clearTimeout(forceTimer);
      if (err) {
        logger.error({ err }, 'Error while closing HTTP server');
        process.exit(1);
      }
      logger.info('HTTP server closed cleanly');
      process.exit(exitCode);
    });

    server.closeIdleConnections?.();
  };
}

function bootstrap(): void {
  const config = loadConfig();
  const logger = createLogger(config);

  const healthService = new HealthService({
    serviceName: config.APP_NAME,
    version: config.APP_VERSION,
    environment: config.NODE_ENV,
    onProviderError: (providerName, error) => {
      logger.error({ providerName, err: error }, 'Health check provider failed');
    },
  });

  const supabaseConfig =
    config.SUPABASE_URL && config.SUPABASE_ANON_KEY
      ? {
          supabaseUrl: config.SUPABASE_URL,
          supabaseAnonKey: config.SUPABASE_ANON_KEY,
        }
      : undefined;

  const authVerifier = supabaseConfig ? new SupabaseAuthVerifier(supabaseConfig) : undefined;
  const fridgeRepository = supabaseConfig
    ? new SupabaseFridgeRepository(supabaseConfig)
    : undefined;
  const settingsRepository = supabaseConfig
    ? new SupabaseSettingsRepository(supabaseConfig)
    : undefined;
  const catalogRepository = supabaseConfig
    ? new SupabaseCatalogRepository(supabaseConfig, {
        ttlMs: config.OCR_CATALOG_CACHE_TTL_MS,
      })
    : undefined;
  const receiptStorageClient = supabaseConfig
    ? new SupabaseStorageClient(supabaseConfig)
    : undefined;
  const scanRepository = supabaseConfig ? new SupabaseScanRepository(supabaseConfig) : undefined;

  const fridgeService = fridgeRepository ? new FridgeService(fridgeRepository) : undefined;
  const settingsService =
    settingsRepository && fridgeRepository
      ? new SettingsService(settingsRepository, fridgeRepository)
      : undefined;
  const ingredientService = catalogRepository
    ? new IngredientService(catalogRepository)
    : undefined;

  const ocrProvider = buildOcrProvider(config);

  if (!supabaseConfig) {
    logger.warn(
      'SUPABASE_URL or SUPABASE_ANON_KEY is not configured; fridge, settings, scan, and ingredient routes are disabled',
    );
  } else if (!ocrProvider) {
    logger.warn(
      'AZURE_OCR_BASE_URL is not configured; OCR processing will return 503 SERVICE_UNAVAILABLE',
    );
  }

  const scanService =
    scanRepository && catalogRepository && receiptStorageClient
      ? new ScanService(
          {
            scanRepository,
            catalogRepository,
            receiptStorageClient,
            ocrProvider,
          },
          {
            dailyQuotaPerFridge: config.OCR_DAILY_QUOTA_PER_FRIDGE,
            maxImagesPerScan: config.OCR_MAX_IMAGES_PER_SCAN,
            onOcrProcessed: (telemetry) => {
              // Strictly non-PII operational telemetry only
              logger.info(
                {
                  scanId: telemetry.scanId,
                  fridgeId: telemetry.fridgeId,
                  providerId: telemetry.providerId,
                  modelId: telemetry.modelId,
                  pagesProcessed: telemetry.pagesProcessed,
                  latencyMs: telemetry.latencyMs,
                  promptTokens: telemetry.promptTokens,
                  thoughtsTokens: telemetry.thoughtsTokens,
                  outputTokens: telemetry.outputTokens,
                  itemCount: telemetry.itemCount,
                  reconciliationDeltaVnd: telemetry.reconciliationDeltaVnd,
                },
                'OCR scan processed',
              );
            },
          },
        )
      : undefined;

  const app = createApp({
    config,
    logger,
    healthService,
    authVerifier,
    fridgeService,
    settingsService,
    scanService,
    ingredientService,
  });

  const server = app.listen(config.PORT, config.HOST, () => {
    logger.info(
      {
        host: config.HOST,
        port: config.PORT,
        env: config.NODE_ENV,
        apiPrefix: config.API_PREFIX,
      },
      'FridgeWise backend server listening',
    );
  });

  const shutdown = createShutdownHandler(server, config.SHUTDOWN_TIMEOUT_MS, logger);

  server.on('error', (err) => {
    logger.fatal({ err }, 'HTTP server error during startup or runtime');
    process.exit(1);
  });

  process.on('SIGINT', () => shutdown('SIGINT', 0));
  process.on('SIGTERM', () => shutdown('SIGTERM', 0));

  process.on('unhandledRejection', (reason) => {
    logger.error({ err: reason }, 'Unhandled promise rejection');
  });

  process.on('uncaughtException', (err) => {
    logger.fatal({ err }, 'Uncaught exception, shutting down');
    shutdown('uncaughtException', 1);
  });
}

bootstrap();
