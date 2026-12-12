import request from 'supertest';
import { describe, expect, it, vi } from 'vitest';
import { createApp } from '../../src/app.js';
import { parseEnv } from '../../src/config/env.js';
import { createLogger } from '../../src/config/logger.js';
import type { AuthTokenVerifier } from '../../src/models/auth.model.js';
import type { FridgeRepository, FridgeRole } from '../../src/models/fridge.model.js';
import type {
  OcrExtractionResult,
  OcrInputImage,
  OcrProvider,
} from '../../src/models/ocr.model.js';
import type {
  CompleteScanUpdateInput,
  ConfirmScanResult,
  CreateScanPersistenceInput,
  ListScansOptions,
  ReceiptStorageClient,
  ScanItemInsertInput,
  ScanItemRecord,
  ScanRecord,
  ScanRepository,
  ScanReviewResult,
  UpdateScanItemPersistencePatch,
} from '../../src/models/scan.model.js';
import { SupabaseCatalogRepository } from '../../src/repositories/supabaseCatalog.repository.js';
import { FridgeService } from '../../src/services/fridge.service.js';
import { IngredientService } from '../../src/services/ingredient.service.js';
import { HealthService } from '../../src/services/health.service.js';
import { type OcrProcessTelemetry, ScanService } from '../../src/services/scan.service.js';
import { AppError, ERROR_CODES } from '../../src/utils/appError.js';

const OWNER_USER_ID = 'a781fc23-6db9-481e-b75b-64136d391cff';
const EDITOR_USER_ID = 'b892fd34-7ec0-492f-a86c-75247e402d00';
const VIEWER_USER_ID = 'c903ae45-8fd1-4a30-b97d-86358f513e11';
const NON_MEMBER_USER_ID = 'd014bf56-90e2-4b41-ca8e-974690624f22';

const FRIDGE_ID = '88ea1fa1-d04d-472b-9138-0600b2ffcae2';
const OTHER_FRIDGE_ID = 'fd107223-230c-4161-88c1-a3202ac0b2e6';
const SCAN_ID = '8ec086a0-d4ac-4802-99a1-02ed3d2b51bb';
const SCAN_2_ID = '9fd197b1-e5bd-4913-88b2-13fe4e3c62cc';
const SCAN_3_ID = 'aae208c2-f6ce-4a24-99c3-24af5f4d73dd';
const ITEM_DUMMY_ID = '3f9a1c10-5c1f-4d1c-8c1e-001122334455';

const PORK_ID = '82de1a34-cd5f-497a-b5c8-95570fe5a6f6';
const TOMATO_ID = 'acbb1910-8d94-4a28-aab4-5a5af1b4cc20';
const MILK_ID = '30c416c2-19de-45ac-9a3e-682a78dfdf9a';
const GARLIC_ID = '77777777-1111-4111-8111-111111111111';

const OWNER_TOKEN = 'owner-valid-jwt';
const EDITOR_TOKEN = 'editor-valid-jwt';
const VIEWER_TOKEN = 'viewer-valid-jwt';
const NON_MEMBER_TOKEN = 'non-member-valid-jwt';

const TOKEN_TO_USER: Readonly<
  Record<string, { id: string; email: string; role: FridgeRole | null }>
> = {
  [OWNER_TOKEN]: { id: OWNER_USER_ID, email: 'owner@example.com', role: 'OWNER' },
  [EDITOR_TOKEN]: { id: EDITOR_USER_ID, email: 'editor@example.com', role: 'EDITOR' },
  [VIEWER_TOKEN]: { id: VIEWER_USER_ID, email: 'viewer@example.com', role: 'VIEWER' },
  [NON_MEMBER_TOKEN]: { id: NON_MEMBER_USER_ID, email: 'stranger@example.com', role: null },
};

const CATALOG_INGREDIENTS = [
  { id: PORK_ID, name: 'Thịt ba chỉ', base_unit: 'g', category: 'Thịt heo' },
  { id: TOMATO_ID, name: 'Cà chua', base_unit: 'g', category: 'Rau củ' },
  {
    id: '11111111-1111-4111-8111-111111111111',
    name: 'Cà chua bi',
    base_unit: 'g',
    category: 'Rau củ',
  },
  { id: MILK_ID, name: 'Sữa tươi không đường', base_unit: 'ml', category: 'Sữa & phô mai' },
  { id: GARLIC_ID, name: 'Tỏi', base_unit: 'g', category: 'Rau củ' },
];

const CATALOG_ALIASES = [
  { ingredient_id: PORK_ID, alias_name: 'Thịt ba rọi heo', confidence: 0.95 },
];

const CATALOG_UNIT_CONVERSIONS = [
  { ingredient_id: null, from_unit: 'g', to_base_unit: 'g', factor: 1, conversion_status: 'EXACT' },
  {
    ingredient_id: null,
    from_unit: 'kg',
    to_base_unit: 'g',
    factor: 1000,
    conversion_status: 'EXACT',
  },
  {
    ingredient_id: null,
    from_unit: 'ml',
    to_base_unit: 'ml',
    factor: 1,
    conversion_status: 'EXACT',
  },
  {
    ingredient_id: null,
    from_unit: 'lít',
    to_base_unit: 'ml',
    factor: 1000,
    conversion_status: 'EXACT',
  },
  {
    ingredient_id: GARLIC_ID,
    from_unit: 'củ',
    to_base_unit: 'g',
    factor: 30,
    conversion_status: 'ESTIMATED',
  },
];

const CATALOG_RECIPE_INGREDIENTS = [
  ...Array.from({ length: 33 }, () => ({ ingredient_id: TOMATO_ID })),
  ...Array.from({ length: 9 }, () => ({ ingredient_id: PORK_ID })),
  ...Array.from({ length: 15 }, () => ({ ingredient_id: GARLIC_ID })),
  ...Array.from({ length: 4 }, () => ({ ingredient_id: MILK_ID })),
  { ingredient_id: '11111111-1111-4111-8111-111111111111' },
];

function createCatalogFetchMock(): typeof fetch {
  return vi.fn(async (input) => {
    const url = String(input);
    let body: unknown = [];
    if (url.includes('/rest/v1/ingredients')) {
      body = CATALOG_INGREDIENTS;
    } else if (url.includes('/rest/v1/ingredient_aliases')) {
      body = CATALOG_ALIASES;
    } else if (url.includes('/rest/v1/unit_conversions')) {
      body = CATALOG_UNIT_CONVERSIONS;
    } else if (url.includes('/rest/v1/recipe_ingredients')) {
      body = CATALOG_RECIPE_INGREDIENTS;
    }
    return new Response(JSON.stringify(body), {
      status: 200,
      headers: { 'Content-Type': 'application/json' },
    });
  }) as typeof fetch;
}

function makeJpegImage(filename = 'page_01.jpg'): OcrInputImage {
  return {
    filename,
    mimeType: 'image/jpeg',
    data: new Uint8Array([0xff, 0xd8, 0xff, 0xe0]),
  };
}

function makeWinMartMultiPageExtraction(
  overrides: Partial<OcrExtractionResult> = {},
): OcrExtractionResult {
  return {
    providerId: 'azure',
    modelId: 'prebuilt-receipt',
    sourceType: 'RECEIPT',
    merchant: 'WinMart+',
    purchasedAt: '2026-11-22',
    receiptSubtotalVnd: 106000,
    // WinMart footer repeats the 14,000 VND member discount already netted from line 1
    receiptDiscountVnd: 14000,
    receiptTotalVnd: 92000,
    lines: [
      {
        // Line 1: Auto-matched + pack conversion + WinMart discount -> AUTO-APPROVED
        rawName: 'THIT BA ROI HEO MEATDELI 400G',
        normalizedName: 'Thịt ba rọi heo',
        lineType: 'FOOD',
        purchaseQty: 1,
        purchaseUnit: 'khay',
        packQty: 400,
        packUnit: 'g',
        unitPriceVnd: 70000,
        lineDiscountVnd: 14000,
        lineTotalVnd: 56000,
        expiryDate: null,
        manufacturedAt: null,
        ocrConfidence: 0.96,
      },
      {
        // Line 2: Weighed item with 1000x decimal shift (350 kg instead of 0.350 kg) -> DECIMAL_SHIFT_CORRECTED -> PENDING
        rawName: 'CA CHUA DALAT',
        normalizedName: 'Cà chua',
        lineType: 'FOOD',
        purchaseQty: 350,
        purchaseUnit: 'kg',
        packQty: null,
        packUnit: null,
        unitPriceVnd: 40000,
        lineDiscountVnd: 0,
        lineTotalVnd: 14000,
        expiryDate: null,
        manufacturedAt: null,
        ocrConfidence: 0.92,
      },
      {
        // Line 3: Missing quantity + unmatched ingredient -> PENDING
        rawName: 'DAC SAN NONG SAN X',
        normalizedName: 'Đặc sản nông sản X',
        lineType: 'FOOD',
        purchaseQty: null,
        purchaseUnit: 'củ',
        packQty: null,
        packUnit: null,
        unitPriceVnd: null,
        lineDiscountVnd: 0,
        lineTotalVnd: 20000,
        expiryDate: null,
        manufacturedAt: null,
        ocrConfidence: 0.78,
      },
      {
        // Line 4: Non-food bag line -> SKIPPED (BAG_OR_FEE)
        rawName: 'TUI XOP SIEU THI',
        normalizedName: 'Túi xốp siêu thị',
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
        ocrConfidence: 0.99,
      },
    ],
    usage: {
      latencyMs: 650,
      promptTokens: 1200,
      thoughtsTokens: 0,
      outputTokens: 320,
      totalTokens: 1520,
      pagesProcessed: 2,
      estimatedCostUsd: 0.0018,
    },
    warnings: [],
    ...overrides,
  };
}

function makeScanRecord(overrides: Partial<ScanRecord> = {}): ScanRecord {
  const id = overrides.id ?? SCAN_ID;
  const fridgeId = overrides.fridge_id ?? FRIDGE_ID;
  const defaultPath = `${fridgeId}/${id}/page_01.jpg`;
  return {
    id,
    fridge_id: fridgeId,
    source_type: 'RECEIPT',
    status: 'UPLOADED',
    bill_storage_path: defaultPath,
    bill_storage_paths: [defaultPath],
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
    id: ITEM_DUMMY_ID,
    line_number: 1,
    ingredient_id: PORK_ID,
    ingredient_name: 'Thịt ba chỉ',
    raw_name: 'THIT BA CHI',
    name: 'Thịt ba chỉ',
    qty_display: 1,
    unit_display: 'kg',
    qty_base: 1000,
    base_unit: 'g',
    conversion_status: 'EXACT',
    expiry_date: null,
    expiry_source: 'NONE',
    purchased_at: '2026-11-22T00:00:00Z',
    unit_price_vnd: 150000,
    price_vnd: 150000,
    source_type: 'RECEIPT',
    match_status: 'AUTO_MATCHED',
    review_status: 'APPROVED',
    skip_reason: null,
    audit_flags: [],
    confidence_score: 0.95,
    ...overrides,
  };
}

function computeDelta(scan: ScanRecord): number | null {
  const lineTotal = scan.receipt_line_total_vnd;
  const targetTotal = scan.receipt_total_vnd ?? scan.receipt_subtotal_vnd;
  if (lineTotal === null || targetTotal === null) {
    return null;
  }
  return lineTotal - (scan.receipt_discount_vnd ?? 0) - targetTotal;
}

function buildScanTestApp(
  options: {
    initialScans?: ScanRecord[];
    initialItemsByScanId?: Record<string, ScanItemRecord[]>;
    recentProcessedCount?: number;
    ocrProvider?: OcrProvider | null;
    claimScanOverride?: (scanId: string) => Promise<ScanRecord | null>;
    dailyQuotaPerFridge?: number;
    onOcrProcessed?: (telemetry: OcrProcessTelemetry) => void;
  } = {},
) {
  const scans = new Map<string, ScanRecord>();
  const itemsByScan = new Map<string, ScanItemRecord[]>();
  const idempotencyStore = new Map<string, ConfirmScanResult>();
  let itemSeq = 1;

  for (const scan of options.initialScans ?? []) {
    scans.set(scan.id, scan);
  }
  for (const [scanId, items] of Object.entries(options.initialItemsByScanId ?? {})) {
    itemsByScan.set(scanId, [...items]);
  }

  const verifyAccessToken = vi.fn(async (token: string) => {
    const user = TOKEN_TO_USER[token];
    if (!user) {
      throw AppError.unauthorized('Invalid JWT');
    }
    return { id: user.id, email: user.email, accessToken: token };
  });

  const authVerifier: AuthTokenVerifier = {
    verifyAccessToken,
  };

  const fridgeRepository: FridgeRepository = {
    async listMyFridges(token) {
      const entry = TOKEN_TO_USER[token];
      if (!entry?.role) {
        return [];
      }
      return [{ id: FRIDGE_ID, name: 'Tủ bếp chính', role: entry.role }];
    },
    async createFridge(_token, name) {
      return { fridge_id: FRIDGE_ID, name, role: 'OWNER' };
    },
    async ensureDefaultFridge() {
      return { created: false, fridge_id: FRIDGE_ID };
    },
    async renameFridge(_token, fridgeId, name) {
      return { id: fridgeId, name, role: 'OWNER' };
    },
    async joinFridgeByInviteCode() {
      return { status: 'INVALID_OR_EXPIRED' };
    },
    async getInviteCode(_token, fridgeId) {
      return {
        fridge_id: fridgeId,
        invite_code: null,
        expires_at: null,
        rotated_at: null,
        is_expired: false,
      };
    },
    async rotateInviteCode(_token, fridgeId, _ttlDays) {
      return {
        fridge_id: fridgeId,
        invite_code: 'ABCD2345',
        expires_at: '2026-12-09T00:00:00.000Z',
        rotated_at: '2026-12-02T00:00:00.000Z',
      };
    },
  };

  const scanRepository: ScanRepository = {
    async getUserFridgeRole(_token, fridgeId, userId) {
      if (fridgeId !== FRIDGE_ID) {
        return null;
      }
      const entry = Object.values(TOKEN_TO_USER).find((u) => u.id === userId);
      return entry?.role ?? null;
    },

    async createScan(_token, input: CreateScanPersistenceInput) {
      const created = makeScanRecord({
        id: input.id,
        fridge_id: input.fridge_id,
        source_type: input.source_type,
        status: 'UPLOADED',
        bill_storage_path: input.bill_storage_path,
        bill_storage_paths: [...input.bill_storage_paths],
      });
      scans.set(created.id, created);
      itemsByScan.set(created.id, []);
      return created;
    },

    async getScanById(token, scanId) {
      const entry = TOKEN_TO_USER[token];
      const scan = scans.get(scanId);
      if (!scan || !entry || entry.role === null || scan.fridge_id !== FRIDGE_ID) {
        return null;
      }
      return scan;
    },

    async listScansByFridge(_token, fridgeId, listOptions: ListScansOptions) {
      const limit = listOptions.limit ?? 20;
      let filtered = [...scans.values()].filter((scan) => scan.fridge_id === fridgeId);
      if (listOptions.status) {
        filtered = filtered.filter((scan) => scan.status === listOptions.status);
      }
      filtered.sort((a, b) => {
        if (b.created_at !== a.created_at) {
          return b.created_at.localeCompare(a.created_at);
        }
        return b.id.localeCompare(a.id);
      });

      let startIndex = 0;
      if (listOptions.cursor) {
        const decoded = JSON.parse(
          Buffer.from(listOptions.cursor, 'base64url').toString('utf8'),
        ) as { created_at: string; id: string };
        startIndex = filtered.findIndex(
          (scan) =>
            scan.created_at < decoded.created_at ||
            (scan.created_at === decoded.created_at && scan.id < decoded.id),
        );
        if (startIndex === -1) {
          return { items: [], nextCursor: null };
        }
      }

      const slice = filtered.slice(startIndex, startIndex + limit + 1);
      const hasMore = slice.length > limit;
      const pageItems = hasMore ? slice.slice(0, limit) : slice;
      const lastItem = pageItems[pageItems.length - 1];
      const nextCursor =
        hasMore && lastItem
          ? Buffer.from(
              JSON.stringify({ created_at: lastItem.created_at, id: lastItem.id }),
              'utf8',
            ).toString('base64url')
          : null;

      return { items: pageItems, nextCursor };
    },

    async countRecentProcessedScans(_token, fridgeId, sinceIso) {
      if (options.recentProcessedCount !== undefined) {
        return options.recentProcessedCount;
      }
      const sinceMs = Date.parse(sinceIso);
      const countedStatuses = new Set(['PROCESSING', 'NEEDS_REVIEW', 'CONFIRMED', 'FAILED']);
      return [...scans.values()].filter(
        (scan) =>
          scan.fridge_id === fridgeId &&
          countedStatuses.has(scan.status) &&
          Date.parse(scan.created_at) >= sinceMs,
      ).length;
    },

    async claimScanForProcessing(_token, scanId) {
      if (options.claimScanOverride) {
        return options.claimScanOverride(scanId);
      }
      const existing = scans.get(scanId);
      if (!existing || (existing.status !== 'UPLOADED' && existing.status !== 'FAILED')) {
        return null;
      }
      const claimed: ScanRecord = { ...existing, status: 'PROCESSING', error_message: null };
      scans.set(scanId, claimed);
      return claimed;
    },

    async replaceScanItemsAndComplete(
      _token,
      scanId,
      update: CompleteScanUpdateInput,
      items: readonly ScanItemInsertInput[],
    ): Promise<ScanReviewResult> {
      const existing = scans.get(scanId);
      if (!existing || existing.status !== 'PROCESSING') {
        throw AppError.conflict('Invalid scan state', { reason: 'SCAN_INVALID_STATUS' });
      }
      const completed: ScanRecord = {
        ...existing,
        status: 'NEEDS_REVIEW',
        error_message: null,
        ...update,
      };
      scans.set(scanId, completed);

      const createdItems: ScanItemRecord[] = items.map((item) => ({
        id: `00000000-0000-4000-8000-${String(itemSeq++).padStart(12, '0')}`,
        line_number: item.line_number,
        ingredient_id: item.ingredient_id,
        ingredient_name:
          CATALOG_INGREDIENTS.find((ing) => ing.id === item.ingredient_id)?.name ?? null,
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

      itemsByScan.set(scanId, createdItems);

      return {
        ...completed,
        reconciliation_delta_vnd: computeDelta(completed),
        summary: {
          total_items: createdItems.length,
          pending_count: createdItems.filter((i) => i.review_status === 'PENDING').length,
          approved_count: createdItems.filter((i) => i.review_status === 'APPROVED').length,
          skipped_count: createdItems.filter((i) => i.review_status === 'SKIPPED').length,
        },
        items: createdItems,
      };
    },

    async markScanFailed(_token, scanId, errorMessage) {
      const existing = scans.get(scanId);
      if (!existing || existing.status === 'CONFIRMED') {
        throw AppError.conflict('Cannot mark scan failed', { reason: 'SCAN_INVALID_STATUS' });
      }
      const failed: ScanRecord = { ...existing, status: 'FAILED', error_message: errorMessage };
      scans.set(scanId, failed);
      return failed;
    },

    async cancelScan(_token, scanId) {
      const existing = scans.get(scanId);
      if (
        !existing ||
        (existing.status !== 'UPLOADED' &&
          existing.status !== 'NEEDS_REVIEW' &&
          existing.status !== 'FAILED')
      ) {
        throw AppError.conflict('Cannot cancel scan', { reason: 'SCAN_INVALID_STATUS' });
      }
      const cancelled: ScanRecord = { ...existing, status: 'CANCELLED' };
      scans.set(scanId, cancelled);
      return cancelled;
    },

    async getScanItems(_token, scanId) {
      return [...(itemsByScan.get(scanId) ?? [])];
    },

    async updateScanItem(
      _token,
      scanId,
      itemId,
      patch: UpdateScanItemPersistencePatch,
    ): Promise<ScanItemRecord> {
      const list = itemsByScan.get(scanId) ?? [];
      const index = list.findIndex((i) => i.id === itemId);
      if (index === -1) {
        throw AppError.notFound('Không tìm thấy dòng mặt hàng', { reason: 'SCAN_ITEM_NOT_FOUND' });
      }
      const existing = list[index]!;
      const nextIngredientId =
        patch.ingredient_id !== undefined ? patch.ingredient_id : existing.ingredient_id;
      const updated: ScanItemRecord = {
        ...existing,
        ...patch,
        ingredient_id: nextIngredientId,
        ingredient_name:
          nextIngredientId !== null
            ? (CATALOG_INGREDIENTS.find((ing) => ing.id === nextIngredientId)?.name ?? null)
            : null,
        audit_flags: patch.audit_flags ? [...patch.audit_flags] : [...existing.audit_flags],
      };
      list[index] = updated;
      itemsByScan.set(scanId, list);
      return updated;
    },

    async recalculateScanLineTotal(_token, scanId, lineTotalVnd) {
      const existing = scans.get(scanId);
      if (existing) {
        scans.set(scanId, { ...existing, receipt_line_total_vnd: lineTotalVnd });
      }
    },

    async confirmScan(token, scanId, idempotencyKey) {
      const entry = TOKEN_TO_USER[token];
      const existing = scans.get(scanId);
      if (!existing || !entry || entry.role === null) {
        throw AppError.notFound('Không tìm thấy bản quét', { reason: 'SCAN_NOT_FOUND' });
      }
      if (entry.role !== 'OWNER' && entry.role !== 'EDITOR') {
        throw AppError.forbidden('Bạn không có quyền thực hiện thao tác này');
      }

      const replayKey = `${scanId}::${idempotencyKey}`;
      const replayed = idempotencyStore.get(replayKey);
      if (replayed) {
        return replayed;
      }

      if (existing.status === 'CONFIRMED') {
        throw AppError.conflict('Bản quét đã được xác nhận trước đó', {
          reason: 'SCAN_ALREADY_CONFIRMED',
        });
      }
      if (existing.status !== 'NEEDS_REVIEW') {
        throw AppError.conflict('Trạng thái bản quét không hợp lệ', {
          reason: 'SCAN_INVALID_STATUS',
        });
      }

      const items = itemsByScan.get(scanId) ?? [];
      if (items.some((item) => item.review_status === 'PENDING')) {
        throw AppError.conflict('Vẫn còn món đang chờ kiểm tra trước khi xác nhận', {
          reason: 'SCAN_HAS_PENDING_ITEMS',
        });
      }

      const approvedItems = items.filter((item) => item.review_status === 'APPROVED');
      const createdFoodIds = approvedItems.map((_, idx) => `food-${idx + 1}`);
      const confirmed: ScanRecord = {
        ...existing,
        status: 'CONFIRMED',
        confirmed_at: '2026-11-25T16:00:00Z',
      };
      scans.set(scanId, confirmed);

      const result: ConfirmScanResult = {
        scan_id: scanId,
        status: 'CONFIRMED',
        created_count: createdFoodIds.length,
        created_food_ids: createdFoodIds,
      };
      idempotencyStore.set(replayKey, result);
      return result;
    },
  };

  const catalogRepository = new SupabaseCatalogRepository(
    { supabaseUrl: 'https://test.supabase.co', supabaseAnonKey: 'anon-test' },
    { fetchImpl: createCatalogFetchMock() },
  );

  const receiptStorageClient: ReceiptStorageClient = {
    downloadReceiptImage: vi.fn(async (_token, storagePath) =>
      makeJpegImage(storagePath.split('/').pop() ?? 'page_01.jpg'),
    ),
  };

  const defaultProvider: OcrProvider = {
    id: 'azure',
    modelId: 'prebuilt-receipt',
    extract: vi.fn(async () => makeWinMartMultiPageExtraction()),
  };

  const ocrProvider =
    options.ocrProvider === null ? undefined : (options.ocrProvider ?? defaultProvider);

  const scanService = new ScanService(
    {
      scanRepository,
      catalogRepository,
      receiptStorageClient,
      ocrProvider,
    },
    {
      dailyQuotaPerFridge: options.dailyQuotaPerFridge ?? 20,
      maxImagesPerScan: 4,
      now: () => Date.parse('2026-11-25T16:00:00Z'),
      onOcrProcessed: options.onOcrProcessed,
    },
  );

  const fridgeService = new FridgeService(fridgeRepository);
  const ingredientService = new IngredientService(catalogRepository);

  const config = parseEnv({
    NODE_ENV: 'test',
    LOG_LEVEL: 'silent',
    API_PREFIX: '/api/v1',
  });
  const logger = createLogger(config);
  const healthService = new HealthService({
    serviceName: config.APP_NAME,
    version: config.APP_VERSION,
    environment: config.NODE_ENV,
  });

  const app = createApp({
    config,
    logger,
    healthService,
    authVerifier,
    fridgeService,
    scanService,
    ingredientService,
  });

  return {
    app,
    verifyAccessToken,
    scanRepository,
    receiptStorageClient,
    ocrProvider,
    scans,
    itemsByScan,
  };
}

describe('OCR Scans & Ingredients HTTP Integration', () => {
  it('returns 401 UNAUTHORIZED when Bearer token is missing or invalid across all /fridges/:id/scans, /scans/:id/*, and /ingredients routes', async () => {
    const { app } = buildScanTestApp({
      initialScans: [makeScanRecord()],
      initialItemsByScanId: { [SCAN_ID]: [makeScanItemRecord()] },
    });

    const requests = [
      () => request(app).post(`/api/v1/fridges/${FRIDGE_ID}/scans`).send({}),
      () => request(app).get(`/api/v1/fridges/${FRIDGE_ID}/scans`),
      () => request(app).post(`/api/v1/scans/${SCAN_ID}/process`),
      () => request(app).get(`/api/v1/scans/${SCAN_ID}`),
      () =>
        request(app)
          .patch(`/api/v1/scans/${SCAN_ID}/items/${ITEM_DUMMY_ID}`)
          .send({ name: 'Test' }),
      () => request(app).post(`/api/v1/scans/${SCAN_ID}/confirm`).set('Idempotency-Key', 'idem-1'),
      () => request(app).post(`/api/v1/scans/${SCAN_ID}/cancel`),
      () => request(app).get('/api/v1/ingredients?q=ca+chua'),
    ];

    for (const makeReq of requests) {
      const missingRes = await makeReq();
      expect(missingRes.status).toBe(401);
      expect(missingRes.body.error.code).toBe(ERROR_CODES.UNAUTHORIZED);
      expect(missingRes.headers['x-request-id']).toBeTruthy();

      const invalidRes = await makeReq().set('Authorization', 'Bearer bad-jwt');
      expect(invalidRes.status).toBe(401);
      expect(invalidRes.body.error.code).toBe(ERROR_CODES.UNAUTHORIZED);
    }
  });

  it('POST /api/v1/fridges/:id/scans returns 201 Created for valid OWNER/EDITOR request, and returns 400 VALIDATION_ERROR for >4 paths or path traversal / wrong prefix (reason: INVALID_STORAGE_PATH)', async () => {
    const { app } = buildScanTestApp();

    const ownerCreated = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({
        id: SCAN_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [
          `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_02.png`,
        ],
      });

    expect(ownerCreated.status).toBe(201);
    expect(ownerCreated.body).toMatchObject({
      success: true,
      data: {
        id: SCAN_ID,
        fridge_id: FRIDGE_ID,
        source_type: 'RECEIPT',
        status: 'UPLOADED',
        bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
        bill_storage_paths: [
          `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          `${FRIDGE_ID}/${SCAN_ID}/page_02.png`,
        ],
      },
    });

    const editorCreated = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${EDITOR_TOKEN}`)
      .send({
        id: SCAN_2_ID,
        source_type: 'EXPIRY_LABEL',
        bill_storage_paths: [`${FRIDGE_ID}/${SCAN_2_ID}/label.webp`],
      });
    expect(editorCreated.status).toBe(201);

    const tooManyPaths = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({
        id: SCAN_3_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [
          `${FRIDGE_ID}/${SCAN_3_ID}/p1.jpg`,
          `${FRIDGE_ID}/${SCAN_3_ID}/p2.jpg`,
          `${FRIDGE_ID}/${SCAN_3_ID}/p3.jpg`,
          `${FRIDGE_ID}/${SCAN_3_ID}/p4.jpg`,
          `${FRIDGE_ID}/${SCAN_3_ID}/p5.jpg`,
        ],
      });
    expect(tooManyPaths.status).toBe(400);
    expect(tooManyPaths.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);

    const traversal = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({
        id: SCAN_3_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [`${FRIDGE_ID}/${SCAN_3_ID}/../secret/p1.jpg`],
      });
    expect(traversal.status).toBe(400);
    expect(traversal.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(traversal.body.error.details).toMatchObject({ reason: 'INVALID_STORAGE_PATH' });

    const wrongPrefix = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({
        id: SCAN_3_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [`${OTHER_FRIDGE_ID}/${SCAN_3_ID}/p1.jpg`],
      });
    expect(wrongPrefix.status).toBe(400);
    expect(wrongPrefix.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(wrongPrefix.body.error.details).toMatchObject({ reason: 'INVALID_STORAGE_PATH' });
  });

  it('full flow: POST /process (multi-page / WinMart discount / decimal shift) -> GET /scans/:id (3 tiers & summary & delta) -> PATCH /items/:itemId (recomputes qty_base & receipt_line_total_vnd, clears skip_reason=null on SKIPPED restore, rejects APPROVED missing qty/unit with 400) -> POST /confirm (missing Idempotency-Key returns 400; valid returns 200 ConfirmScanResult)', async () => {
    const telemetryEvents: OcrProcessTelemetry[] = [];
    const { app, receiptStorageClient } = buildScanTestApp({
      initialScans: [
        makeScanRecord({
          bill_storage_path: `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
          bill_storage_paths: [
            `${FRIDGE_ID}/${SCAN_ID}/page_01.jpg`,
            `${FRIDGE_ID}/${SCAN_ID}/page_02.jpg`,
          ],
        }),
      ],
      onOcrProcessed: (telemetry) => telemetryEvents.push(telemetry),
    });

    const processRes = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);

    expect(processRes.status).toBe(200);
    expect(receiptStorageClient.downloadReceiptImage).toHaveBeenCalledTimes(2);
    expect(processRes.body.data).toMatchObject({
      id: SCAN_ID,
      status: 'NEEDS_REVIEW',
      merchant: 'WinMart+',
      purchased_at: '2026-11-22T00:00:00Z',
      receipt_discount_vnd: 0, // WinMart guard avoids double-counting footer discount
      receipt_line_total_vnd: 92000,
      receipt_total_vnd: 92000,
      reconciliation_delta_vnd: 0,
      summary: {
        total_items: 4,
        approved_count: 1,
        pending_count: 2,
        skipped_count: 1,
      },
    });
    expect(telemetryEvents).toHaveLength(1);
    expect(telemetryEvents[0]).toMatchObject({
      scanId: SCAN_ID,
      fridgeId: FRIDGE_ID,
      pagesProcessed: 2,
      itemCount: 4,
      reconciliationDeltaVnd: 0,
    });

    const getRes = await request(app)
      .get(`/api/v1/scans/${SCAN_ID}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(getRes.status).toBe(200);
    expect(getRes.body.data.summary).toEqual({
      total_items: 4,
      approved_count: 1,
      pending_count: 2,
      skipped_count: 1,
    });
    expect(getRes.body.data.reconciliation_delta_vnd).toBe(0);

    const items = getRes.body.data.items as ScanItemRecord[];
    expect(items.map((i) => i.line_number)).toEqual([1, 2, 3, 4]);
    const line1 = items[0]!;
    const line2 = items[1]!;
    const line3 = items[2]!;
    const line4 = items[3]!;

    expect(line1.review_status).toBe('APPROVED');
    expect(line1.qty_base).toBe(400);
    expect(line1.base_unit).toBe('g');

    expect(line2.review_status).toBe('PENDING');
    expect(line2.qty_display).toBe(0.35);
    expect(line2.qty_base).toBe(350);
    expect(line2.audit_flags).toContain('DECIMAL_SHIFT_CORRECTED');

    expect(line3.review_status).toBe('PENDING');
    expect(line3.qty_display).toBeNull();
    expect(line3.audit_flags).toEqual(
      expect.arrayContaining(['MISSING_QTY', 'UNMATCHED_INGREDIENT']),
    );

    expect(line4.review_status).toBe('SKIPPED');
    expect(line4.skip_reason).toBe('BAG_OR_FEE');

    // Reject approving item that is missing qty_display
    const invalidApproveRes = await request(app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${line3.id}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({ review_status: 'APPROVED' });
    expect(invalidApproveRes.status).toBe(400);
    expect(invalidApproveRes.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(invalidApproveRes.body.error.details).toMatchObject({
      reason: 'INVALID_SCAN_ITEM_QUANTITY',
    });

    // Patch line 3 with garlic ingredient + 3 củ + 25,000 VND + APPROVED -> recomputes qty_base=90 & scan line total=97000
    const patchLine3Res = await request(app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${line3.id}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({
        ingredient_id: GARLIC_ID,
        qty_display: 3,
        price_vnd: 25000,
        review_status: 'APPROVED',
      });
    expect(patchLine3Res.status).toBe(200);
    expect(patchLine3Res.body.data).toMatchObject({
      id: line3.id,
      ingredient_id: GARLIC_ID,
      qty_display: 3,
      unit_display: 'củ',
      qty_base: 90,
      base_unit: 'g',
      conversion_status: 'ESTIMATED',
      match_status: 'USER_MATCHED',
      review_status: 'APPROVED',
      skip_reason: null,
      audit_flags: [],
      price_vnd: 25000,
    });

    // Restore SKIPPED line 4 to PENDING -> clears skip_reason=null
    const restoreLine4Res = await request(app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${line4.id}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({ review_status: 'PENDING' });
    expect(restoreLine4Res.status).toBe(200);
    expect(restoreLine4Res.body.data.review_status).toBe('PENDING');
    expect(restoreLine4Res.body.data.skip_reason).toBeNull();

    // Check updated receipt_line_total_vnd & delta on GET /scans/:id
    const afterPatchGetRes = await request(app)
      .get(`/api/v1/scans/${SCAN_ID}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(afterPatchGetRes.status).toBe(200);
    expect(afterPatchGetRes.body.data.receipt_line_total_vnd).toBe(97000);
    expect(afterPatchGetRes.body.data.reconciliation_delta_vnd).toBe(5000);

    // Resolve remaining PENDING items (approve line 2, re-skip line 4)
    const approveLine2Res = await request(app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${line2.id}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({ review_status: 'APPROVED' });
    expect(approveLine2Res.status).toBe(200);

    const reSkipLine4Res = await request(app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${line4.id}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({ review_status: 'SKIPPED', skip_reason: 'BAG_OR_FEE' });
    expect(reSkipLine4Res.status).toBe(200);

    // Missing Idempotency-Key -> 400
    const missingIdemRes = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/confirm`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(missingIdemRes.status).toBe(400);
    expect(missingIdemRes.body.error.code).toBe(ERROR_CODES.VALIDATION_ERROR);
    expect(missingIdemRes.body.error.details).toMatchObject({
      location: 'header',
      path: 'Idempotency-Key',
    });

    // Valid confirm -> 200 ConfirmScanResult
    const confirmRes = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/confirm`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .set('Idempotency-Key', 'confirm-flow-key-1');
    expect(confirmRes.status).toBe(200);
    expect(confirmRes.body).toEqual({
      success: true,
      data: {
        scan_id: SCAN_ID,
        status: 'CONFIRMED',
        created_count: 3,
        created_food_ids: ['food-1', 'food-2', 'food-3'],
      },
    });
  });

  it('POST /process retry from FAILED replaces previous scan_items and transitions to NEEDS_REVIEW', async () => {
    const { app } = buildScanTestApp({
      initialScans: [makeScanRecord({ status: 'FAILED', error_message: 'OCR_PROVIDER_TIMEOUT' })],
      initialItemsByScanId: {
        [SCAN_ID]: [
          makeScanItemRecord({
            id: ITEM_DUMMY_ID,
            raw_name: 'STALE ITEM FROM PRIOR RUN',
            name: 'Stale item',
          }),
        ],
      },
    });

    const retryRes = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${EDITOR_TOKEN}`);

    expect(retryRes.status).toBe(200);
    expect(retryRes.body.data.status).toBe('NEEDS_REVIEW');
    expect(retryRes.body.data.error_message).toBeNull();
    expect(retryRes.body.data.items).toHaveLength(4);
    expect(
      (retryRes.body.data.items as ScanItemRecord[]).some(
        (item) => item.id === ITEM_DUMMY_ID || item.raw_name === 'STALE ITEM FROM PRIOR RUN',
      ),
    ).toBe(false);
  });

  it('409 CONFLICT on concurrent POST /process (SCAN_ALREADY_PROCESSING), POST /confirm with PENDING items (SCAN_HAS_PENDING_ITEMS), PATCH on CONFIRMED scan (SCAN_ALREADY_CONFIRMED), and POST /cancel on CONFIRMED scan', async () => {
    // 1. Concurrent POST /process (both direct PROCESSING state and race where claim returns null)
    const processingApp = buildScanTestApp({
      initialScans: [makeScanRecord({ id: SCAN_ID, status: 'PROCESSING' })],
    });
    const alreadyProcessingRes = await request(processingApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(alreadyProcessingRes.status).toBe(409);
    expect(alreadyProcessingRes.body.error.code).toBe(ERROR_CODES.CONFLICT);
    expect(alreadyProcessingRes.body.error.details).toMatchObject({
      reason: 'SCAN_ALREADY_PROCESSING',
    });

    const raceApp = buildScanTestApp({
      initialScans: [makeScanRecord({ id: SCAN_ID, status: 'UPLOADED' })],
      claimScanOverride: async (scanId) => {
        const current = raceApp.scans.get(scanId);
        if (current) {
          raceApp.scans.set(scanId, { ...current, status: 'PROCESSING' });
        }
        return null;
      },
    });
    const concurrentRaceRes = await request(raceApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(concurrentRaceRes.status).toBe(409);
    expect(concurrentRaceRes.body.error.details).toMatchObject({
      reason: 'SCAN_ALREADY_PROCESSING',
    });

    // 2. POST /confirm with PENDING items
    const pendingApp = buildScanTestApp({
      initialScans: [makeScanRecord({ id: SCAN_ID, status: 'NEEDS_REVIEW' })],
      initialItemsByScanId: {
        [SCAN_ID]: [makeScanItemRecord({ id: ITEM_DUMMY_ID, review_status: 'PENDING' })],
      },
    });
    const confirmPendingRes = await request(pendingApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/confirm`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .set('Idempotency-Key', 'idem-pending');
    expect(confirmPendingRes.status).toBe(409);
    expect(confirmPendingRes.body.error.code).toBe(ERROR_CODES.CONFLICT);
    expect(confirmPendingRes.body.error.details).toMatchObject({
      reason: 'SCAN_HAS_PENDING_ITEMS',
    });

    // 3 & 4. PATCH and POST /cancel on CONFIRMED scan
    const confirmedApp = buildScanTestApp({
      initialScans: [
        makeScanRecord({
          id: SCAN_ID,
          status: 'CONFIRMED',
          confirmed_at: '2026-11-25T15:30:00Z',
        }),
      ],
      initialItemsByScanId: {
        [SCAN_ID]: [makeScanItemRecord({ id: ITEM_DUMMY_ID, review_status: 'APPROVED' })],
      },
    });

    const patchConfirmedRes = await request(confirmedApp.app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${ITEM_DUMMY_ID}`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({ name: 'Không được phép sửa' });
    expect(patchConfirmedRes.status).toBe(409);
    expect(patchConfirmedRes.body.error.code).toBe(ERROR_CODES.CONFLICT);
    expect(patchConfirmedRes.body.error.details).toMatchObject({
      reason: 'SCAN_ALREADY_CONFIRMED',
    });

    const cancelConfirmedRes = await request(confirmedApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/cancel`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(cancelConfirmedRes.status).toBe(409);
    expect(cancelConfirmedRes.body.error.code).toBe(ERROR_CODES.CONFLICT);
    expect(cancelConfirmedRes.body.error.details).toMatchObject({
      reason: 'SCAN_ALREADY_CONFIRMED',
    });
  });

  it('POST /cancel transitions NEEDS_REVIEW -> CANCELLED (200)', async () => {
    const { app } = buildScanTestApp({
      initialScans: [makeScanRecord({ status: 'NEEDS_REVIEW' })],
    });

    const res = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/cancel`)
      .set('Authorization', `Bearer ${EDITOR_TOKEN}`);

    expect(res.status).toBe(200);
    expect(res.body).toMatchObject({
      success: true,
      data: {
        id: SCAN_ID,
        status: 'CANCELLED',
      },
    });
  });

  it('429 RATE_LIMITED (SCAN_DAILY_QUOTA_EXCEEDED) when daily quota is exceeded; 503 SERVICE_UNAVAILABLE (OCR_PROVIDER_UNAVAILABLE / OCR_PROVIDER_TIMEOUT) when OCR provider fails or is missing', async () => {
    const quotaApp = buildScanTestApp({
      initialScans: [makeScanRecord()],
      recentProcessedCount: 20,
    });
    const quotaRes = await request(quotaApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(quotaRes.status).toBe(429);
    expect(quotaRes.body.error.code).toBe(ERROR_CODES.RATE_LIMITED);
    expect(quotaRes.body.error.details).toMatchObject({ reason: 'SCAN_DAILY_QUOTA_EXCEEDED' });

    const missingProviderApp = buildScanTestApp({
      initialScans: [makeScanRecord()],
      ocrProvider: null,
    });
    const missingProviderRes = await request(missingProviderApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(missingProviderRes.status).toBe(503);
    expect(missingProviderRes.body.error.code).toBe(ERROR_CODES.SERVICE_UNAVAILABLE);
    expect(missingProviderRes.body.error.details).toMatchObject({
      reason: 'OCR_PROVIDER_UNAVAILABLE',
    });

    const failingProviderApp = buildScanTestApp({
      initialScans: [makeScanRecord()],
      ocrProvider: {
        id: 'azure',
        modelId: 'prebuilt-receipt',
        extract: vi.fn(async () => {
          throw new Error('Azure OCR error (503): Service Unavailable');
        }),
      },
    });
    const failingRes = await request(failingProviderApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(failingRes.status).toBe(503);
    expect(failingRes.body.error.code).toBe(ERROR_CODES.SERVICE_UNAVAILABLE);
    expect(failingRes.body.error.details).toMatchObject({ reason: 'OCR_PROVIDER_UNAVAILABLE' });

    const timeoutProviderApp = buildScanTestApp({
      initialScans: [makeScanRecord()],
      ocrProvider: {
        id: 'azure',
        modelId: 'prebuilt-receipt',
        extract: vi.fn(async () => {
          const err = new Error('The operation was aborted due to timeout');
          err.name = 'AbortError';
          throw err;
        }),
      },
    });
    const timeoutRes = await request(timeoutProviderApp.app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(timeoutRes.status).toBe(503);
    expect(timeoutRes.body.error.code).toBe(ERROR_CODES.SERVICE_UNAVAILABLE);
    expect(timeoutRes.body.error.details).toMatchObject({ reason: 'OCR_PROVIDER_TIMEOUT' });
  });

  it('403 FORBIDDEN when VIEWER attempts POST /scans, POST /process, PATCH /items/:itemId, or POST /cancel, while VIEWER succeeds on GET /scans/:id & GET /fridges/:id/scans', async () => {
    const { app } = buildScanTestApp({
      initialScans: [makeScanRecord({ status: 'NEEDS_REVIEW' })],
      initialItemsByScanId: {
        [SCAN_ID]: [makeScanItemRecord({ id: ITEM_DUMMY_ID })],
      },
    });

    const createRes = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${VIEWER_TOKEN}`)
      .send({
        id: SCAN_2_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [`${FRIDGE_ID}/${SCAN_2_ID}/page_01.jpg`],
      });
    expect(createRes.status).toBe(403);
    expect(createRes.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const processRes = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/process`)
      .set('Authorization', `Bearer ${VIEWER_TOKEN}`);
    expect(processRes.status).toBe(403);
    expect(processRes.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const patchRes = await request(app)
      .patch(`/api/v1/scans/${SCAN_ID}/items/${ITEM_DUMMY_ID}`)
      .set('Authorization', `Bearer ${VIEWER_TOKEN}`)
      .send({ name: 'Blocked edit' });
    expect(patchRes.status).toBe(403);
    expect(patchRes.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const cancelRes = await request(app)
      .post(`/api/v1/scans/${SCAN_ID}/cancel`)
      .set('Authorization', `Bearer ${VIEWER_TOKEN}`);
    expect(cancelRes.status).toBe(403);
    expect(cancelRes.body.error.code).toBe(ERROR_CODES.FORBIDDEN);

    const getScanRes = await request(app)
      .get(`/api/v1/scans/${SCAN_ID}`)
      .set('Authorization', `Bearer ${VIEWER_TOKEN}`);
    expect(getScanRes.status).toBe(200);
    expect(getScanRes.body.data.id).toBe(SCAN_ID);

    const listHistoryRes = await request(app)
      .get(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${VIEWER_TOKEN}`);
    expect(listHistoryRes.status).toBe(200);
    expect(listHistoryRes.body.data).toHaveLength(1);
    expect(listHistoryRes.body.meta).toEqual({ next_cursor: null });
  });

  it('GET /api/v1/fridges/:id/scans supports status filter and cursor pagination (meta.next_cursor)', async () => {
    const { app } = buildScanTestApp({
      initialScans: [
        makeScanRecord({
          id: SCAN_ID,
          status: 'NEEDS_REVIEW',
          created_at: '2026-11-25T15:00:00Z',
        }),
        makeScanRecord({
          id: SCAN_2_ID,
          status: 'CONFIRMED',
          created_at: '2026-11-25T16:00:00Z',
        }),
        makeScanRecord({
          id: SCAN_3_ID,
          status: 'NEEDS_REVIEW',
          created_at: '2026-11-25T17:00:00Z',
        }),
      ],
    });

    const page1 = await request(app)
      .get(`/api/v1/fridges/${FRIDGE_ID}/scans?status=NEEDS_REVIEW&limit=1`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);

    expect(page1.status).toBe(200);
    expect(page1.body.data).toHaveLength(1);
    expect(page1.body.data[0].id).toBe(SCAN_3_ID);
    expect(typeof page1.body.meta.next_cursor).toBe('string');

    const page2 = await request(app)
      .get(
        `/api/v1/fridges/${FRIDGE_ID}/scans?status=NEEDS_REVIEW&limit=1&cursor=${encodeURIComponent(page1.body.meta.next_cursor)}`,
      )
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);

    expect(page2.status).toBe(200);
    expect(page2.body.data).toHaveLength(1);
    expect(page2.body.data[0].id).toBe(SCAN_ID);
    expect(page2.body.meta.next_cursor).toBeNull();
  });

  it('GET /api/v1/ingredients?q=ca+chua returns Vietnamese search results in { success: true, data: [...] } with x-request-id header', async () => {
    const { app } = buildScanTestApp();

    const res = await request(app)
      .get('/api/v1/ingredients?q=ca+chua&limit=5')
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .set('x-request-id', 'req-ingredients-01');

    expect(res.status).toBe(200);
    expect(res.headers['x-request-id']).toBe('req-ingredients-01');
    expect(res.body.success).toBe(true);
    expect(Array.isArray(res.body.data)).toBe(true);
    expect(res.body.data.length).toBeGreaterThanOrEqual(2);
    expect(res.body.data[0]).toEqual({
      id: TOMATO_ID,
      name: 'Cà chua',
      category: 'Rau củ',
      base_unit: 'g',
      recipe_count: 33,
    });
  });

  it('invokes authVerifier.verifyAccessToken exactly once per request across /fridges and /fridges/:id/scans when both fridgeService and scanService are mounted', async () => {
    const { app, verifyAccessToken } = buildScanTestApp({
      initialScans: [makeScanRecord({ id: SCAN_ID })],
    });

    const unauthFridges = await request(app).get('/api/v1/fridges');
    expect(unauthFridges.status).toBe(401);
    const unauthCreateScan = await request(app).post(`/api/v1/fridges/${FRIDGE_ID}/scans`).send({});
    expect(unauthCreateScan.status).toBe(401);
    const unauthListScans = await request(app).get(`/api/v1/fridges/${FRIDGE_ID}/scans`);
    expect(unauthListScans.status).toBe(401);
    expect(verifyAccessToken).not.toHaveBeenCalled();

    verifyAccessToken.mockClear();
    const listFridgesRes = await request(app)
      .get('/api/v1/fridges')
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(listFridgesRes.status).toBe(200);
    expect(verifyAccessToken).toHaveBeenCalledTimes(1);

    verifyAccessToken.mockClear();
    const createScanRes = await request(app)
      .post(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`)
      .send({
        id: SCAN_2_ID,
        source_type: 'RECEIPT',
        bill_storage_paths: [`${FRIDGE_ID}/${SCAN_2_ID}/page_01.jpg`],
      });
    expect(createScanRes.status).toBe(201);
    expect(verifyAccessToken).toHaveBeenCalledTimes(1);

    verifyAccessToken.mockClear();
    const listScansRes = await request(app)
      .get(`/api/v1/fridges/${FRIDGE_ID}/scans`)
      .set('Authorization', `Bearer ${OWNER_TOKEN}`);
    expect(listScansRes.status).toBe(200);
    expect(verifyAccessToken).toHaveBeenCalledTimes(1);
  });
});
