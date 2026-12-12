import { describe, expect, it, vi } from 'vitest';
import type { FridgeRole } from '../../../src/models/fridge.model.js';
import type {
  CatalogAlias,
  CatalogIngredient,
  OcrExtractionResult,
  OcrInputImage,
  OcrProvider,
  UnitConversionRule,
} from '../../../src/models/ocr.model.js';
import type {
  CatalogRepository,
  CatalogSnapshot,
  CompleteScanUpdateInput,
  ConfirmScanResult,
  CreateScanPersistenceInput,
  ReceiptStorageClient,
  ScanItemInsertInput,
  ScanItemRecord,
  ScanRecord,
  ScanRepository,
  ScanReviewResult,
  UpdateScanItemPersistencePatch,
} from '../../../src/models/scan.model.js';
import {
  type OcrProcessTelemetry,
  ScanService,
  type ScanServiceDependencies,
  type ScanServiceOptions,
} from '../../../src/services/scan.service.js';
import { AppError, ERROR_CODES } from '../../../src/utils/appError.js';

const FRIDGE_ID = '88ea1fa1-d04d-472b-9138-0600b2ffcae2';
const USER_ID = 'a781fc23-6db9-481e-b75b-64136d391cff';
const SCAN_ID = '8ec086a0-d4ac-4802-99a1-02ed3d2b51bb';
const ITEM_1_ID = '3f9a1c10-5c1f-4d1c-8c1e-001122334455';
const ITEM_2_ID = '4a1b2c3d-5c1f-4d1c-8c1e-001122334466';
const ITEM_3_ID = '5b2c3d4e-5c1f-4d1c-8c1e-001122334477';
const PORK_ID = '82de1a34-cd5f-497a-b5c8-95570fe5a6f6';
const MILK_ID = '30c416c2-19de-45ac-9a3e-682a78dfdf9a';
const GARLIC_ID = '77777777-1111-4111-8111-111111111111';
const ACCESS_TOKEN = 'user-jwt-secret-token';

const INGREDIENTS: CatalogIngredient[] = [
  { id: PORK_ID, name: 'Thịt ba chỉ', baseUnit: 'g', category: 'Thịt heo', recipeCount: 9 },
  {
    id: MILK_ID,
    name: 'Sữa tươi không đường',
    baseUnit: 'ml',
    category: 'Sữa & phô mai',
    recipeCount: 4,
  },
  { id: GARLIC_ID, name: 'Tỏi', baseUnit: 'g', category: 'Rau củ', recipeCount: 15 },
];

const ALIASES: CatalogAlias[] = [
  { ingredientId: PORK_ID, aliasName: 'Thịt ba rọi heo', confidence: 0.95 },
];

const UNIT_RULES: UnitConversionRule[] = [
  { ingredientId: null, fromUnit: 'g', toBaseUnit: 'g', factor: 1, conversionStatus: 'EXACT' },
  { ingredientId: null, fromUnit: 'kg', toBaseUnit: 'g', factor: 1000, conversionStatus: 'EXACT' },
  { ingredientId: null, fromUnit: 'ml', toBaseUnit: 'ml', factor: 1, conversionStatus: 'EXACT' },
  {
    ingredientId: null,
    fromUnit: 'lít',
    toBaseUnit: 'ml',
    factor: 1000,
    conversionStatus: 'EXACT',
  },
  {
    ingredientId: GARLIC_ID,
    fromUnit: 'củ',
    toBaseUnit: 'g',
    factor: 30,
    conversionStatus: 'ESTIMATED',
  },
];

function makeCatalogSnapshot(): CatalogSnapshot {
  return {
    ingredients: INGREDIENTS,
    aliases: ALIASES,
    unitRules: UNIT_RULES,
    loadedAtMs: 1_700_000_000_000,
  };
}

function makeScanRecord(overrides: Partial<ScanRecord> = {}): ScanRecord {
  return {
    id: SCAN_ID,
    fridge_id: FRIDGE_ID,
    source_type: 'RECEIPT',
    status: 'UPLOADED',
    bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
    bill_storage_paths: [`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`],
    merchant: null,
    purchased_at: null,
    receipt_subtotal_vnd: null,
    receipt_discount_vnd: null,
    receipt_line_total_vnd: null,
    receipt_total_vnd: null,
    ocr_version: null,
    error_message: null,
    confirmed_at: null,
    created_at: '2026-11-25T15:00:00Z',
    ...overrides,
  };
}

function makeScanItemRecord(overrides: Partial<ScanItemRecord> = {}): ScanItemRecord {
  return {
    id: ITEM_1_ID,
    line_number: 1,
    ingredient_id: PORK_ID,
    ingredient_name: 'Thịt ba chỉ',
    raw_name: 'THIT BA CHI HEO',
    name: 'Thịt ba chỉ',
    qty_display: 0.356,
    unit_display: 'kg',
    qty_base: 356,
    base_unit: 'g',
    conversion_status: 'EXACT',
    expiry_date: null,
    expiry_source: 'NONE',
    purchased_at: '2026-11-20T00:00:00Z',
    unit_price_vnd: 159000,
    price_vnd: 56604,
    source_type: 'RECEIPT',
    match_status: 'AUTO_MATCHED',
    review_status: 'APPROVED',
    skip_reason: null,
    audit_flags: [],
    confidence_score: 0.95,
    ...overrides,
  };
}

function makeImage(filename = 'page_01.jpg'): OcrInputImage {
  return {
    filename,
    mimeType: 'image/jpeg',
    data: new Uint8Array([0xff, 0xd8, 0xff, 0xe0]),
  };
}

function makeExtraction(overrides: Partial<OcrExtractionResult> = {}): OcrExtractionResult {
  return {
    providerId: 'azure',
    modelId: 'prebuilt-receipt',
    sourceType: 'RECEIPT',
    merchant: 'Bách hóa XANH',
    purchasedAt: '2026-11-20',
    receiptSubtotalVnd: 169604,
    receiptDiscountVnd: 0,
    receiptTotalVnd: 169604,
    lines: [
      {
        rawName: 'THIT BA CHI HEO (NK)',
        normalizedName: 'Thịt ba chỉ',
        lineType: 'FOOD',
        purchaseQty: 0.356,
        purchaseUnit: 'kg',
        packQty: null,
        packUnit: null,
        unitPriceVnd: 159000,
        lineDiscountVnd: 0,
        lineTotalVnd: 56604,
        expiryDate: null,
        manufacturedAt: null,
        ocrConfidence: 0.96,
      },
      {
        rawName: 'MON LA CHUA KHOP',
        normalizedName: 'Món lạ chưa khớp',
        lineType: 'FOOD',
        purchaseQty: 1,
        purchaseUnit: 'gói',
        packQty: null,
        packUnit: null,
        unitPriceVnd: 111000,
        lineDiscountVnd: 0,
        lineTotalVnd: 111000,
        expiryDate: null,
        manufacturedAt: null,
        ocrConfidence: 0.85,
      },
      {
        rawName: 'TUI TU HUY SINH HOC',
        normalizedName: 'Túi tự hủy sinh học',
        lineType: 'BAG_OR_FEE',
        purchaseQty: 1,
        purchaseUnit: 'cái',
        packQty: null,
        packUnit: null,
        unitPriceVnd: 2000,
        lineDiscountVnd: 0,
        lineTotalVnd: 2000,
        expiryDate: null,
        manufacturedAt: null,
        ocrConfidence: 0.98,
      },
    ],
    usage: {
      latencyMs: 840,
      promptTokens: 512,
      thoughtsTokens: 0,
      outputTokens: 210,
      totalTokens: 722,
      pagesProcessed: 1,
      estimatedCostUsd: 0.0012,
    },
    warnings: [],
    ...overrides,
  };
}

function createMockHarness(
  overrides: {
    role?: FridgeRole | null;
    scan?: ScanRecord | null;
    items?: ScanItemRecord[];
    recentCount?: number;
    ocrProvider?: OcrProvider | null;
    options?: Partial<ScanServiceOptions>;
  } = {},
) {
  const role = overrides.role === undefined ? 'OWNER' : overrides.role;
  let storedScan: ScanRecord | null =
    overrides.scan === undefined ? makeScanRecord() : overrides.scan;
  const storedItems: ScanItemRecord[] = overrides.items ?? [];

  const scanRepository: ScanRepository = {
    getUserFridgeRole: vi.fn(async () => role),
    createScan: vi.fn(async (_token: string, input: CreateScanPersistenceInput) => {
      const created = makeScanRecord({
        id: input.id,
        fridge_id: input.fridge_id,
        source_type: input.source_type,
        status: 'UPLOADED',
        bill_storage_path: input.bill_storage_path,
        bill_storage_paths: [...input.bill_storage_paths],
      });
      storedScan = created;
      return created;
    }),
    getScanById: vi.fn(async () => storedScan),
    listScansByFridge: vi.fn(async () => ({
      items: storedScan ? [storedScan] : [],
      nextCursor: null,
    })),
    countRecentProcessedScans: vi.fn(async () => overrides.recentCount ?? 0),
    claimScanForProcessing: vi.fn(async () => {
      if (!storedScan || (storedScan.status !== 'UPLOADED' && storedScan.status !== 'FAILED')) {
        return null;
      }
      storedScan = { ...storedScan, status: 'PROCESSING', error_message: null };
      return storedScan;
    }),
    replaceScanItemsAndComplete: vi.fn(
      async (
        _token: string,
        _scanId: string,
        update: CompleteScanUpdateInput,
        items: readonly ScanItemInsertInput[],
      ) => {
        const baseScan = storedScan ?? makeScanRecord({ status: 'PROCESSING' });
        const completedScan: ScanRecord = {
          ...baseScan,
          status: 'NEEDS_REVIEW',
          error_message: null,
          ...update,
        };
        storedScan = completedScan;
        const mappedItems: ScanItemRecord[] = items.map((item, idx) => ({
          id: `item-${idx + 1}`,
          line_number: item.line_number,
          ingredient_id: item.ingredient_id,
          ingredient_name: INGREDIENTS.find((ing) => ing.id === item.ingredient_id)?.name ?? null,
          raw_name: item.raw_name,
          name: item.name,
          qty_display: item.qty_display,
          unit_display: item.unit_display,
          qty_base: item.qty_base,
          base_unit: item.base_unit,
          conversion_status: item.conversion_status,
          expiry_date: item.expiry_date,
          expiry_source: item.expiry_source,
          purchased_at: item.purchased_at,
          unit_price_vnd: item.unit_price_vnd,
          price_vnd: item.price_vnd,
          source_type: item.source_type,
          match_status: item.match_status,
          review_status: item.review_status,
          skip_reason: item.skip_reason,
          audit_flags: [...item.audit_flags],
          confidence_score: item.confidence_score,
        }));
        const targetTotal = completedScan.receipt_total_vnd ?? completedScan.receipt_subtotal_vnd;
        const delta =
          completedScan.receipt_line_total_vnd !== null && targetTotal !== null
            ? completedScan.receipt_line_total_vnd -
              (completedScan.receipt_discount_vnd ?? 0) -
              targetTotal
            : null;
        return {
          ...completedScan,
          reconciliation_delta_vnd: delta,
          summary: {
            total_items: mappedItems.length,
            pending_count: mappedItems.filter((i) => i.review_status === 'PENDING').length,
            approved_count: mappedItems.filter((i) => i.review_status === 'APPROVED').length,
            skipped_count: mappedItems.filter((i) => i.review_status === 'SKIPPED').length,
          },
          items: mappedItems,
        } satisfies ScanReviewResult;
      },
    ),
    markScanFailed: vi.fn(async (_token, _scanId, errorMessage) => {
      const base = storedScan ?? makeScanRecord();
      storedScan = { ...base, status: 'FAILED', error_message: errorMessage };
      return storedScan;
    }),
    cancelScan: vi.fn(async () => {
      const base = storedScan ?? makeScanRecord();
      storedScan = { ...base, status: 'CANCELLED' };
      return storedScan;
    }),
    getScanItems: vi.fn(async () => storedItems),
    updateScanItem: vi.fn(
      async (
        _token: string,
        _scanId: string,
        itemId: string,
        patch: UpdateScanItemPersistencePatch,
      ) => {
        const existing =
          storedItems.find((i) => i.id === itemId) ?? makeScanItemRecord({ id: itemId });
        return {
          ...existing,
          ...patch,
          audit_flags: patch.audit_flags ? [...patch.audit_flags] : [...existing.audit_flags],
        };
      },
    ),
    recalculateScanLineTotal: vi.fn(async () => undefined),
    confirmScan: vi.fn(async (): Promise<ConfirmScanResult> => ({
      scan_id: SCAN_ID,
      status: 'CONFIRMED',
      created_count: 1,
      created_food_ids: ['food-1'],
    })),
  };

  const catalogRepository: CatalogRepository = {
    getCatalog: vi.fn(async () => makeCatalogSnapshot()),
    searchIngredients: vi.fn(async () => []),
  };

  const receiptStorageClient: ReceiptStorageClient = {
    downloadReceiptImage: vi.fn(async (_token, path) =>
      makeImage(path.split('/').pop() ?? 'page_01.jpg'),
    ),
  };

  const defaultProvider: OcrProvider = {
    id: 'azure',
    modelId: 'prebuilt-receipt',
    extract: vi.fn(async () => makeExtraction()),
  };

  const deps: ScanServiceDependencies = {
    scanRepository,
    catalogRepository,
    receiptStorageClient,
    ocrProvider:
      overrides.ocrProvider === null ? undefined : (overrides.ocrProvider ?? defaultProvider),
  };

  const options: ScanServiceOptions = {
    dailyQuotaPerFridge: 20,
    maxImagesPerScan: 4,
    now: () => new Date('2026-11-25T15:00:00.000Z').getTime(),
    ...overrides.options,
  };

  const service = new ScanService(deps, options);

  return {
    service,
    scanRepository,
    catalogRepository,
    receiptStorageClient,
    ocrProvider: deps.ocrProvider,
  };
}

describe('ScanService', () => {
  describe('createScan', () => {
    it('creates an UPLOADED scan for OWNER/EDITOR with valid paths and mirrors bill_storage_path', async () => {
      const { service, scanRepository } = createMockHarness({ role: 'EDITOR' });

      const result = await service.createScan(ACCESS_TOKEN, USER_ID, FRIDGE_ID, {
        id: SCAN_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [
          `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_02.JPEG`,
        ],
      });

      expect(result.status).toBe('UPLOADED');
      expect(scanRepository.createScan).toHaveBeenCalledWith(ACCESS_TOKEN, {
        id: SCAN_ID,
        fridge_id: FRIDGE_ID,
        created_by: USER_ID,
        source_type: 'RECEIPT',
        bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
        bill_storage_paths: [
          `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_02.JPEG`,
        ],
      });
    });

    it('rejects path traversal (".."), backslash, duplicate paths, >maxImagesPerScan, or wrong fridge/scan prefix with 400 VALIDATION_ERROR (reason: INVALID_STORAGE_PATH)', async () => {
      const invalidCases: string[][] = [
        [`${FRIDGE_ID}/${SCAN_ID}/../other/page_01.jpg`],
        [`${FRIDGE_ID}/${SCAN_ID}/page..jpg`],
        [`${FRIDGE_ID}\\${SCAN_ID}\\page_01.jpg`],
        [`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`, `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`],
        [],
        [
          `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_02.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_03.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_04.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_05.jpg`,
        ],
        [`other-fridge-id/${SCAN_ID}/page_01.jpg`],
        [`${FRIDGE_ID}/other-scan-id/page_01.jpg`],
        [`${FRIDGE_ID}/${SCAN_ID}/sub/page_01.jpg`],
        [`${FRIDGE_ID}/${SCAN_ID}/page_01.pdf`],
      ];

      for (const paths of invalidCases) {
        const { service, scanRepository } = createMockHarness({ role: 'OWNER' });
        await expect(
          service.createScan(ACCESS_TOKEN, USER_ID, FRIDGE_ID, {
            id: SCAN_ID,
            source_type: 'RECEIPT',
            bill_storage_paths: paths,
          }),
        ).rejects.toMatchObject({
          statusCode: 400,
          code: ERROR_CODES.VALIDATION_ERROR,
          details: { reason: 'INVALID_STORAGE_PATH' },
        });
        expect(scanRepository.createScan).not.toHaveBeenCalled();
      }
    });

    it('blocks VIEWER or non-member with 403 FORBIDDEN before calling repository.createScan', async () => {
      for (const role of ['VIEWER', null] as const) {
        const { service, scanRepository } = createMockHarness({ role });
        await expect(
          service.createScan(ACCESS_TOKEN, USER_ID, FRIDGE_ID, {
            id: SCAN_ID,
            source_type: 'RECEIPT',
            bill_storage_paths: [`${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`],
          }),
        ).rejects.toMatchObject({
          statusCode: 403,
          code: ERROR_CODES.FORBIDDEN,
        });
        expect(scanRepository.createScan).not.toHaveBeenCalled();
      }
    });
  });

  describe('processScan', () => {
    it('validates paths (400 INVALID_STORAGE_PATH) and enforces per-fridge 24h daily quota (20) throwing 429 RATE_LIMITED (reason: SCAN_DAILY_QUOTA_EXCEEDED) BEFORE claiming or calling OCR provider', async () => {
      const invalidPathHarness = createMockHarness({
        scan: makeScanRecord({
          bill_storage_paths: [`other-fridge/${SCAN_ID}/page_01.jpg`],
        }),
      });
      await expect(
        invalidPathHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
        details: { reason: 'INVALID_STORAGE_PATH' },
      });
      expect(invalidPathHarness.scanRepository.claimScanForProcessing).not.toHaveBeenCalled();
      expect(invalidPathHarness.ocrProvider?.extract).not.toHaveBeenCalled();

      const quotaHarness = createMockHarness({ recentCount: 20 });
      await expect(
        quotaHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 429,
        code: ERROR_CODES.RATE_LIMITED,
        details: { reason: 'SCAN_DAILY_QUOTA_EXCEEDED' },
      });
      expect(quotaHarness.scanRepository.countRecentProcessedScans).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        FRIDGE_ID,
        '2026-11-24T15:00:00.000Z',
      );
      expect(quotaHarness.scanRepository.claimScanForProcessing).not.toHaveBeenCalled();
      expect(quotaHarness.ocrProvider?.extract).not.toHaveBeenCalled();
    });

    it('returns 409 CONFLICT (reason: SCAN_ALREADY_PROCESSING) when scan is PROCESSING or claimScanForProcessing returns null while status is PROCESSING', async () => {
      const alreadyProcessing = createMockHarness({
        scan: makeScanRecord({ status: 'PROCESSING' }),
      });
      await expect(
        alreadyProcessing.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 409,
        code: ERROR_CODES.CONFLICT,
        details: { reason: 'SCAN_ALREADY_PROCESSING' },
      });

      // Simulate concurrent race: initial read sees UPLOADED, claim returns null, re-read sees PROCESSING
      const raceHarness = createMockHarness({
        scan: makeScanRecord({ status: 'UPLOADED' }),
      });
      vi.mocked(raceHarness.scanRepository.getScanById)
        .mockResolvedValueOnce(makeScanRecord({ status: 'UPLOADED' }))
        .mockResolvedValueOnce(makeScanRecord({ status: 'PROCESSING' }));
      vi.mocked(raceHarness.scanRepository.claimScanForProcessing).mockResolvedValueOnce(null);

      await expect(
        raceHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 409,
        code: ERROR_CODES.CONFLICT,
        details: { reason: 'SCAN_ALREADY_PROCESSING' },
      });
    });

    it('downloads 1..N images, loads catalog, runs OcrProvider + OcrAuditService, persists 3-tier items via replaceScanItemsAndComplete, invokes onOcrProcessed without PII, and returns NEEDS_REVIEW ScanReviewResult', async () => {
      const capturedTelemetry: OcrProcessTelemetry[] = [];
      const multiPageScan = makeScanRecord({
        bill_storage_paths: [
          `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_02.png`,
        ],
      });
      const { service, scanRepository, catalogRepository, receiptStorageClient, ocrProvider } =
        createMockHarness({
          scan: multiPageScan,
          options: {
            onOcrProcessed: (telemetry) => capturedTelemetry.push(telemetry),
          },
        });
      vi.mocked(ocrProvider!.extract).mockResolvedValueOnce(
        makeExtraction({
          usage: {
            latencyMs: 910,
            promptTokens: 700,
            thoughtsTokens: 12,
            outputTokens: 250,
            totalTokens: 962,
            pagesProcessed: 2,
            estimatedCostUsd: 0.002,
          },
        }),
      );

      const result = await service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID);

      expect(receiptStorageClient.downloadReceiptImage).toHaveBeenCalledTimes(2);
      expect(receiptStorageClient.downloadReceiptImage).toHaveBeenNthCalledWith(
        1,
        ACCESS_TOKEN,
        `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
      );
      expect(receiptStorageClient.downloadReceiptImage).toHaveBeenNthCalledWith(
        2,
        ACCESS_TOKEN,
        `${FRIDGE_ID}/${SCAN_ID}/page_02.png`,
      );
      expect(catalogRepository.getCatalog).toHaveBeenCalledWith(ACCESS_TOKEN);
      expect(ocrProvider!.extract).toHaveBeenCalledTimes(1);
      expect(scanRepository.replaceScanItemsAndComplete).toHaveBeenCalledTimes(1);

      const [, , completeUpdate, insertedItems] = vi.mocked(
        scanRepository.replaceScanItemsAndComplete,
      ).mock.calls[0]!;
      expect(completeUpdate.purchased_at).toBe('2026-11-20T00:00:00Z');
      expect(completeUpdate.ocr_version).toBe('azure:prebuilt-receipt');
      expect(insertedItems).toHaveLength(3);
      expect(insertedItems[0]?.review_status).toBe('APPROVED');
      expect(insertedItems[0]?.purchased_at).toBe('2026-11-20T00:00:00Z');
      expect(insertedItems[1]?.review_status).toBe('PENDING');
      expect(insertedItems[1]?.audit_flags).toContain('UNMATCHED_INGREDIENT');
      expect(insertedItems[2]?.review_status).toBe('SKIPPED');
      expect(insertedItems[2]?.skip_reason).toBe('BAG_OR_FEE');

      expect(result.status).toBe('NEEDS_REVIEW');
      expect(result.summary).toEqual({
        total_items: 3,
        pending_count: 1,
        approved_count: 1,
        skipped_count: 1,
      });
      expect(result.reconciliation_delta_vnd).toBe(0);

      expect(capturedTelemetry).toEqual([
        {
          scanId: SCAN_ID,
          fridgeId: FRIDGE_ID,
          providerId: 'azure',
          modelId: 'prebuilt-receipt',
          pagesProcessed: 2,
          latencyMs: 910,
          promptTokens: 700,
          thoughtsTokens: 12,
          outputTokens: 250,
          itemCount: 3,
          reconciliationDeltaVnd: 0,
        },
      ]);
      const telemetryJson = JSON.stringify(capturedTelemetry[0]);
      expect(telemetryJson).not.toContain('Bách hóa XANH');
      expect(telemetryJson).not.toContain('THIT BA CHI');
      expect(telemetryJson).not.toContain(ACCESS_TOKEN);
    });

    it('marks scan FAILED (NO_ITEMS_DETECTED) and returns 200-equivalent ScanReviewResult with status=FAILED and 0 items when provider returns 0 lines', async () => {
      const { service, scanRepository, ocrProvider } = createMockHarness();
      vi.mocked(ocrProvider!.extract).mockResolvedValueOnce(
        makeExtraction({
          lines: [],
          receiptSubtotalVnd: null,
          receiptTotalVnd: null,
        }),
      );

      const result = await service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID);

      expect(scanRepository.markScanFailed).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        'NO_ITEMS_DETECTED',
      );
      expect(scanRepository.replaceScanItemsAndComplete).not.toHaveBeenCalled();
      expect(result.status).toBe('FAILED');
      expect(result.error_message).toBe('NO_ITEMS_DETECTED');
      expect(result.items).toEqual([]);
      expect(result.summary).toEqual({
        total_items: 0,
        pending_count: 0,
        approved_count: 0,
        skipped_count: 0,
      });
    });

    it('marks scan FAILED and throws 503 SERVICE_UNAVAILABLE (OCR_PROVIDER_TIMEOUT vs OCR_PROVIDER_UNAVAILABLE) when provider fails, rethrows 413/415 Storage errors after marking FAILED, and returns 503 OCR_PROVIDER_UNAVAILABLE when ocrProvider is undefined', async () => {
      // 1. Timeout error (wrapped in cause chain)
      const timeoutErr = new Error('Wrapper failure', {
        cause: Object.assign(new Error('Request aborted'), { name: 'AbortError' }),
      });
      const timeoutHarness = createMockHarness();
      vi.mocked(timeoutHarness.ocrProvider!.extract).mockRejectedValueOnce(timeoutErr);

      await expect(
        timeoutHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 503,
        code: ERROR_CODES.SERVICE_UNAVAILABLE,
        details: { reason: 'OCR_PROVIDER_TIMEOUT' },
      });
      expect(timeoutHarness.scanRepository.markScanFailed).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        'OCR_PROVIDER_TIMEOUT',
      );

      // 2. Non-timeout provider error
      const providerErrHarness = createMockHarness();
      vi.mocked(providerErrHarness.ocrProvider!.extract).mockRejectedValueOnce(
        new Error('Azure OCR error (503): overloaded'),
      );

      await expect(
        providerErrHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 503,
        code: ERROR_CODES.SERVICE_UNAVAILABLE,
        details: { reason: 'OCR_PROVIDER_UNAVAILABLE' },
      });
      expect(providerErrHarness.scanRepository.markScanFailed).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        'OCR_PROVIDER_UNAVAILABLE',
      );

      // 3. Storage 413 error -> marks FAILED and rethrows 413
      const storage413Harness = createMockHarness();
      vi.mocked(storage413Harness.receiptStorageClient.downloadReceiptImage).mockRejectedValueOnce(
        AppError.payloadTooLarge('Too big', { reason: 'IMAGE_TOO_LARGE' }),
      );
      await expect(
        storage413Harness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 413,
        code: ERROR_CODES.PAYLOAD_TOO_LARGE,
        details: { reason: 'IMAGE_TOO_LARGE' },
      });
      expect(storage413Harness.scanRepository.markScanFailed).toHaveBeenCalledTimes(1);

      // 4. Storage 415 error -> marks FAILED and rethrows 415
      const storage415Harness = createMockHarness();
      vi.mocked(storage415Harness.receiptStorageClient.downloadReceiptImage).mockRejectedValueOnce(
        AppError.unsupportedMediaType('Bad image', { reason: 'UNSUPPORTED_IMAGE_FORMAT' }),
      );
      await expect(
        storage415Harness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 415,
        code: ERROR_CODES.UNSUPPORTED_MEDIA_TYPE,
        details: { reason: 'UNSUPPORTED_IMAGE_FORMAT' },
      });
      expect(storage415Harness.scanRepository.markScanFailed).toHaveBeenCalledTimes(1);

      // 5. Undefined ocrProvider -> 503 OCR_PROVIDER_UNAVAILABLE without claiming
      const noProviderHarness = createMockHarness({ ocrProvider: null });
      await expect(
        noProviderHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 503,
        code: ERROR_CODES.SERVICE_UNAVAILABLE,
        details: { reason: 'OCR_PROVIDER_UNAVAILABLE' },
      });
      expect(noProviderHarness.scanRepository.claimScanForProcessing).not.toHaveBeenCalled();
      expect(noProviderHarness.scanRepository.markScanFailed).not.toHaveBeenCalled();
    });
  });

  describe('updateScanItem', () => {
    it('recalculates qty_base & conversion_status when qty_display/unit_display/ingredient_id changes, preserves pack-resolved qty_base when untouched, clears skip_reason, sets match_status, clears resolved audit_flags, rejects invalid APPROVED qty/unit, and updates receipt_line_total_vnd across ALL items', async () => {
      // Case A: qty_display & ingredient_id change -> recomputes via OcrAuditService.resolveBaseQuantity, sets USER_MATCHED, clears resolved flags, updates line total across ALL items (including SKIPPED)
      const itemsA: ScanItemRecord[] = [
        makeScanItemRecord({
          id: ITEM_1_ID,
          ingredient_id: null,
          ingredient_name: null,
          raw_name: 'TOI CO DON',
          name: 'Tỏi cô đơn',
          qty_display: null,
          unit_display: 'củ',
          qty_base: null,
          base_unit: null,
          conversion_status: 'UNKNOWN',
          price_vnd: 20000,
          match_status: 'UNMATCHED',
          review_status: 'PENDING',
          audit_flags: ['MISSING_QTY', 'UNMATCHED_INGREDIENT', 'MATH_MISMATCH'],
        }),
        makeScanItemRecord({
          id: ITEM_2_ID,
          line_number: 2,
          review_status: 'SKIPPED',
          skip_reason: 'BAG_OR_FEE',
          price_vnd: 2000,
        }),
      ];
      const harnessA = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: itemsA,
      });

      const updatedA = await harnessA.service.updateScanItem(
        ACCESS_TOKEN,
        USER_ID,
        SCAN_ID,
        ITEM_1_ID,
        {
          ingredient_id: GARLIC_ID,
          qty_display: 3,
          price_vnd: 25000,
          review_status: 'APPROVED',
        },
      );

      expect(harnessA.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_1_ID,
        expect.objectContaining({
          ingredient_id: GARLIC_ID,
          qty_display: 3,
          qty_base: 90,
          base_unit: 'g',
          conversion_status: 'ESTIMATED',
          match_status: 'USER_MATCHED',
          review_status: 'APPROVED',
          skip_reason: null,
          audit_flags: [],
          price_vnd: 25000,
        }),
      );
      expect(updatedA.qty_base).toBe(90);
      expect(harnessA.scanRepository.recalculateScanLineTotal).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        27000,
      );

      // Case B: Pack-converted item where ONLY name/price_vnd changes -> preserves qty_base/base_unit/conversion_status without calling getCatalog
      const packItem = makeScanItemRecord({
        id: ITEM_1_ID,
        ingredient_id: MILK_ID,
        qty_display: 2,
        unit_display: 'hộp',
        qty_base: 2000,
        base_unit: 'ml',
        conversion_status: 'EXACT',
        price_vnd: 74000,
        match_status: 'AUTO_MATCHED',
        review_status: 'APPROVED',
      });
      const harnessB = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [packItem],
      });
      await harnessB.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
        name: 'Sữa tươi Vinamilk 1L',
        ingredient_id: MILK_ID, // unchanged in snapshot
        qty_display: 2,
        unit_display: 'hộp',
        price_vnd: 70000,
      });

      const patchB = vi.mocked(harnessB.scanRepository.updateScanItem).mock.calls[0]![3];
      expect(patchB.qty_base).toBeUndefined();
      expect(patchB.base_unit).toBeUndefined();
      expect(patchB.conversion_status).toBeUndefined();
      expect(patchB.match_status).toBeUndefined();
      expect(harnessB.catalogRepository.getCatalog).not.toHaveBeenCalled();
      expect(harnessB.scanRepository.recalculateScanLineTotal).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        70000,
      );

      // Case C: Restoring SKIPPED -> PENDING clears skip_reason=null; clearing ingredient_id sets match_status='UNMATCHED'
      const skippedItem = makeScanItemRecord({
        id: ITEM_3_ID,
        ingredient_id: PORK_ID,
        qty_display: 1,
        unit_display: 'kg',
        qty_base: 1000,
        base_unit: 'g',
        conversion_status: 'EXACT',
        price_vnd: null,
        review_status: 'SKIPPED',
        skip_reason: 'NON_FOOD',
      });
      const harnessC = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [skippedItem],
      });
      await harnessC.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_3_ID, {
        ingredient_id: null,
        review_status: 'PENDING',
      });
      expect(harnessC.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_3_ID,
        expect.objectContaining({
          ingredient_id: null,
          match_status: 'UNMATCHED',
          review_status: 'PENDING',
          skip_reason: null,
        }),
      );
      expect(harnessC.scanRepository.recalculateScanLineTotal).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        null,
      );

      // Case D: Rejects APPROVED when qty_display <= 0 or unit_display missing with 400 INVALID_SCAN_ITEM_QUANTITY
      const missingUnitItem = makeScanItemRecord({
        id: ITEM_1_ID,
        qty_display: 1,
        unit_display: null,
        review_status: 'PENDING',
      });
      const harnessD = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [missingUnitItem],
      });
      await expect(
        harnessD.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
          review_status: 'APPROVED',
        }),
      ).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
        details: { reason: 'INVALID_SCAN_ITEM_QUANTITY' },
      });

      await expect(
        harnessD.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
          qty_display: 0,
          unit_display: 'kg',
          review_status: 'APPROVED',
        }),
      ).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
        details: { reason: 'INVALID_SCAN_ITEM_QUANTITY' },
      });

      // Case E: expiry_source auto-updates when expiry_date changes without explicit expiry_source
      const expiryItem = makeScanItemRecord({
        id: ITEM_1_ID,
        expiry_date: null,
        expiry_source: 'NONE',
      });
      const harnessE = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [expiryItem],
      });
      await harnessE.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
        expiry_date: '2026-12-31',
      });
      expect(harnessE.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_1_ID,
        expect.objectContaining({
          expiry_date: '2026-12-31',
          expiry_source: 'USER_INPUT',
        }),
      );

      const labeledExpiryItem = makeScanItemRecord({
        id: ITEM_1_ID,
        expiry_date: '2026-12-31',
        expiry_source: 'LABEL',
      });
      const harnessE2 = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [labeledExpiryItem],
      });
      await harnessE2.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
        expiry_date: null,
      });
      expect(harnessE2.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_1_ID,
        expect.objectContaining({
          expiry_date: null,
          expiry_source: 'NONE',
        }),
      );

      // Full-snapshot PATCH clearing expiry_date while carrying over stale expiry_source='LABEL' must force 'NONE'
      const harnessE3 = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [labeledExpiryItem],
      });
      await harnessE3.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
        expiry_date: null,
        expiry_source: 'LABEL',
      });
      expect(harnessE3.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_1_ID,
        expect.objectContaining({
          expiry_date: null,
          expiry_source: 'NONE',
        }),
      );

      // Updating non-null expiry_date on a 'LABEL' or 'ESTIMATED' item without expiry_source transitions to 'USER_INPUT'
      const harnessE4 = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [labeledExpiryItem],
      });
      await harnessE4.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
        expiry_date: '2027-01-15',
      });
      expect(harnessE4.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_1_ID,
        expect.objectContaining({
          expiry_date: '2027-01-15',
          expiry_source: 'USER_INPUT',
        }),
      );

      const estimatedExpiryItem = makeScanItemRecord({
        id: ITEM_1_ID,
        expiry_date: '2026-12-20',
        expiry_source: 'ESTIMATED',
      });
      const harnessE5 = createMockHarness({
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [estimatedExpiryItem],
      });
      await harnessE5.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
        expiry_date: '2027-02-01',
      });
      expect(harnessE5.scanRepository.updateScanItem).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        SCAN_ID,
        ITEM_1_ID,
        expect.objectContaining({
          expiry_date: '2027-02-01',
          expiry_source: 'USER_INPUT',
        }),
      );

      // Case F: Non-NEEDS_REVIEW scan status blocks updateScanItem with appropriate 409 reason, and VIEWER gets 403
      for (const [status, expectedReason] of [
        ['CONFIRMED', 'SCAN_ALREADY_CONFIRMED'],
        ['PROCESSING', 'SCAN_ALREADY_PROCESSING'],
        ['UPLOADED', 'SCAN_INVALID_STATUS'],
      ] as const) {
        const invalidStatusHarness = createMockHarness({
          scan: makeScanRecord({ status }),
          items: [makeScanItemRecord()],
        });
        await expect(
          invalidStatusHarness.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
            name: 'New name',
          }),
        ).rejects.toMatchObject({
          statusCode: 409,
          code: ERROR_CODES.CONFLICT,
          details: { reason: expectedReason },
        });
      }

      const viewerUpdateHarness = createMockHarness({
        role: 'VIEWER',
        scan: makeScanRecord({ status: 'NEEDS_REVIEW' }),
        items: [makeScanItemRecord()],
      });
      await expect(
        viewerUpdateHarness.service.updateScanItem(ACCESS_TOKEN, USER_ID, SCAN_ID, ITEM_1_ID, {
          name: 'Blocked',
        }),
      ).rejects.toMatchObject({
        statusCode: 403,
        code: ERROR_CODES.FORBIDDEN,
      });
    });

    it('processScan classifies ETIMEDOUT and cyclic cause chains safely and blocks VIEWER with 403', async () => {
      const cyclicErr: { name: string; code: string; cause?: unknown } = {
        name: 'Error',
        code: 'ETIMEDOUT',
      };
      cyclicErr.cause = cyclicErr;
      const etimedoutHarness = createMockHarness();
      vi.mocked(etimedoutHarness.ocrProvider!.extract).mockRejectedValueOnce(cyclicErr);

      await expect(
        etimedoutHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 503,
        code: ERROR_CODES.SERVICE_UNAVAILABLE,
        details: { reason: 'OCR_PROVIDER_TIMEOUT' },
      });

      const nonTimeoutCyclic: { message: string; cause?: unknown } = {
        message: 'upstream 502 bad gateway',
      };
      nonTimeoutCyclic.cause = nonTimeoutCyclic;
      const nonTimeoutHarness = createMockHarness();
      vi.mocked(nonTimeoutHarness.ocrProvider!.extract).mockRejectedValueOnce(nonTimeoutCyclic);

      await expect(
        nonTimeoutHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 503,
        code: ERROR_CODES.SERVICE_UNAVAILABLE,
        details: { reason: 'OCR_PROVIDER_UNAVAILABLE' },
      });

      const viewerProcessHarness = createMockHarness({ role: 'VIEWER' });
      await expect(
        viewerProcessHarness.service.processScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 403,
        code: ERROR_CODES.FORBIDDEN,
      });
      expect(viewerProcessHarness.scanRepository.claimScanForProcessing).not.toHaveBeenCalled();
    });
  });

  describe('confirmScan, cancelScan, getScan, and listScanHistory', () => {
    it('confirmScan validates trimmed Idempotency-Key (1..128 chars) and delegates to repository', async () => {
      const { service, scanRepository } = createMockHarness();

      await expect(service.confirmScan(ACCESS_TOKEN, SCAN_ID, '   ')).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
      });
      await expect(
        service.confirmScan(ACCESS_TOKEN, SCAN_ID, 'x'.repeat(129)),
      ).rejects.toMatchObject({
        statusCode: 400,
        code: ERROR_CODES.VALIDATION_ERROR,
      });
      expect(scanRepository.confirmScan).not.toHaveBeenCalled();

      const confirmed = await service.confirmScan(ACCESS_TOKEN, SCAN_ID, '  idem-key-01  ');
      expect(scanRepository.confirmScan).toHaveBeenCalledWith(ACCESS_TOKEN, SCAN_ID, 'idem-key-01');
      expect(confirmed.status).toBe('CONFIRMED');
    });

    it('cancelScan allows UPLOADED/NEEDS_REVIEW/FAILED for OWNER/EDITOR, blocks VIEWER (403), blocks CONFIRMED (409 SCAN_ALREADY_CONFIRMED) and PROCESSING (409 SCAN_ALREADY_PROCESSING)', async () => {
      for (const status of ['UPLOADED', 'NEEDS_REVIEW', 'FAILED'] as const) {
        const { service, scanRepository } = createMockHarness({
          role: 'EDITOR',
          scan: makeScanRecord({ status }),
        });
        const cancelled = await service.cancelScan(ACCESS_TOKEN, USER_ID, SCAN_ID);
        expect(cancelled.status).toBe('CANCELLED');
        expect(scanRepository.cancelScan).toHaveBeenCalledWith(ACCESS_TOKEN, SCAN_ID);
      }

      const viewerHarness = createMockHarness({
        role: 'VIEWER',
        scan: makeScanRecord({ status: 'UPLOADED' }),
      });
      await expect(
        viewerHarness.service.cancelScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 403,
        code: ERROR_CODES.FORBIDDEN,
      });

      const confirmedHarness = createMockHarness({
        role: 'OWNER',
        scan: makeScanRecord({ status: 'CONFIRMED', confirmed_at: '2026-11-25T15:10:00Z' }),
      });
      await expect(
        confirmedHarness.service.cancelScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 409,
        code: ERROR_CODES.CONFLICT,
        details: { reason: 'SCAN_ALREADY_CONFIRMED' },
      });

      const processingHarness = createMockHarness({
        role: 'OWNER',
        scan: makeScanRecord({ status: 'PROCESSING' }),
      });
      await expect(
        processingHarness.service.cancelScan(ACCESS_TOKEN, USER_ID, SCAN_ID),
      ).rejects.toMatchObject({
        statusCode: 409,
        code: ERROR_CODES.CONFLICT,
        details: { reason: 'SCAN_ALREADY_PROCESSING' },
      });
    });

    it('getScan returns ScanReviewResult with computed reconciliation_delta_vnd & summary (and 404 when missing); listScanHistory allows VIEWER and blocks non-member (403)', async () => {
      const missingHarness = createMockHarness({ scan: null });
      await expect(missingHarness.service.getScan(ACCESS_TOKEN, SCAN_ID)).rejects.toMatchObject({
        statusCode: 404,
        code: ERROR_CODES.NOT_FOUND,
        details: { reason: 'SCAN_NOT_FOUND' },
      });

      const reviewHarness = createMockHarness({
        scan: makeScanRecord({
          status: 'NEEDS_REVIEW',
          receipt_subtotal_vnd: 150000,
          receipt_discount_vnd: 10000,
          receipt_line_total_vnd: 150000,
          receipt_total_vnd: 140000,
        }),
        items: [
          makeScanItemRecord({ id: ITEM_2_ID, line_number: 2, review_status: 'PENDING' }),
          makeScanItemRecord({ id: ITEM_1_ID, line_number: 1, review_status: 'APPROVED' }),
          makeScanItemRecord({
            id: ITEM_3_ID,
            line_number: 3,
            review_status: 'SKIPPED',
            skip_reason: 'NON_FOOD',
          }),
        ],
      });
      const review = await reviewHarness.service.getScan(ACCESS_TOKEN, SCAN_ID);
      expect(review.reconciliation_delta_vnd).toBe(0);
      expect(review.summary).toEqual({
        total_items: 3,
        pending_count: 1,
        approved_count: 1,
        skipped_count: 1,
      });
      expect(review.items.map((i) => i.line_number)).toEqual([1, 2, 3]);

      const viewerHistory = createMockHarness({ role: 'VIEWER' });
      const history = await viewerHistory.service.listScanHistory(
        ACCESS_TOKEN,
        USER_ID,
        FRIDGE_ID,
        { status: 'NEEDS_REVIEW', limit: 20 },
      );
      expect(history.items).toHaveLength(1);
      expect(viewerHistory.scanRepository.listScansByFridge).toHaveBeenCalledWith(
        ACCESS_TOKEN,
        FRIDGE_ID,
        { status: 'NEEDS_REVIEW', limit: 20 },
      );

      const nonMemberHistory = createMockHarness({ role: null });
      await expect(
        nonMemberHistory.service.listScanHistory(ACCESS_TOKEN, USER_ID, FRIDGE_ID, {}),
      ).rejects.toMatchObject({
        statusCode: 403,
        code: ERROR_CODES.FORBIDDEN,
      });
      expect(nonMemberHistory.scanRepository.listScansByFridge).not.toHaveBeenCalled();
    });
  });
});
