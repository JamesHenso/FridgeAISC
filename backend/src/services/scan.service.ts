import type { FridgeRole } from '../models/fridge.model.js';
import type {
  AuditedScanItem,
  BaseUnit,
  ConversionStatus,
  OcrAuditFlag,
  OcrExtractionResult,
  OcrInputImage,
  OcrProvider,
  OcrSkipReason,
  OcrSourceType,
  ScanItemMatchStatus,
  ScanItemReviewStatus,
} from '../models/ocr.model.js';
import type {
  CatalogRepository,
  CatalogSnapshot,
  CompleteScanUpdateInput,
  ConfirmScanResult,
  CreateScanInput,
  ListScansOptions,
  ListScansResult,
  ReceiptStorageClient,
  ScanExpirySource,
  ScanItemInsertInput,
  ScanItemRecord,
  ScanRecord,
  ScanRepository,
  ScanReviewResult,
  ScanReviewSummary,
  ScanStatus,
  UpdateScanItemInput,
  UpdateScanItemPersistencePatch,
} from '../models/scan.model.js';
import { AppError } from '../utils/appError.js';
import { OcrAuditService, normalizeUnitName } from './ocrAudit.service.js';
import { OcrCatalogMatcherService } from './ocrCatalogMatcher.service.js';

export const DEFAULT_OCR_DAILY_QUOTA_PER_FRIDGE = 20;
export const DEFAULT_OCR_MAX_IMAGES_PER_SCAN = 4;

const HOURS_24_MS = 24 * 60 * 60 * 1000;
const ISO_DATE_ONLY_PATTERN = /^(\d{4})-(\d{2})-(\d{2})$/;
const ISO_DATETIME_PATTERN =
  /^(\d{4}-\d{2}-\d{2})[T\s](\d{2}:\d{2}(?::\d{2}(?:\.\d+)?)?)(Z|[+-]\d{2}:?\d{2})?$/i;
const TIMEOUT_MESSAGE_PATTERN = /timeout|timed out|aborted/i;

export interface OcrProcessTelemetry {
  readonly scanId: string;
  readonly fridgeId: string;
  readonly providerId: string;
  readonly modelId: string;
  readonly pagesProcessed: number;
  readonly latencyMs: number;
  readonly promptTokens: number | null;
  readonly thoughtsTokens: number | null;
  readonly outputTokens: number | null;
  readonly itemCount: number;
  readonly reconciliationDeltaVnd: number | null;
}

export interface ScanServiceDependencies {
  readonly scanRepository: ScanRepository;
  readonly catalogRepository: CatalogRepository;
  readonly receiptStorageClient: ReceiptStorageClient;
  readonly ocrProvider?: OcrProvider;
}

export interface ScanServiceOptions {
  readonly dailyQuotaPerFridge?: number;
  readonly maxImagesPerScan?: number;
  readonly now?: () => number;
  readonly onOcrProcessed?: (telemetry: OcrProcessTelemetry) => void;
}

function escapeRegExp(value: string): string {
  return value.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

function isTimeoutError(err: unknown, seen = new Set<unknown>()): boolean {
  if (!err || typeof err !== 'object') {
    return typeof err === 'string' && TIMEOUT_MESSAGE_PATTERN.test(err);
  }
  if (seen.has(err)) {
    return false;
  }
  seen.add(err);

  const record = err as {
    name?: unknown;
    message?: unknown;
    code?: unknown;
    cause?: unknown;
  };

  if (record.name === 'AbortError' || record.name === 'TimeoutError') {
    return true;
  }
  if (record.code === 'ETIMEDOUT') {
    return true;
  }
  if (typeof record.message === 'string' && TIMEOUT_MESSAGE_PATTERN.test(record.message)) {
    return true;
  }
  if (record.cause !== undefined) {
    return isTimeoutError(record.cause, seen);
  }
  return false;
}

function extractAppErrorReason(err: AppError): string | null {
  if (typeof err.details === 'object' && err.details !== null && 'reason' in err.details) {
    const reason = (err.details as { reason?: unknown }).reason;
    if (typeof reason === 'string' && reason.trim().length > 0) {
      return reason.trim();
    }
  }
  return null;
}

function toNonNegativeIntOrNull(value: number | null | undefined): number | null {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return null;
  }
  return Math.max(0, Math.round(value));
}

function normalizeIsoDateOnly(value: string | null | undefined): string | null {
  if (!value) {
    return null;
  }
  const trimmed = value.trim();
  const match = ISO_DATE_ONLY_PATTERN.exec(trimmed);
  if (!match) {
    return null;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const dt = new Date(Date.UTC(year, month - 1, day));
  if (dt.getUTCFullYear() !== year || dt.getUTCMonth() !== month - 1 || dt.getUTCDate() !== day) {
    return null;
  }
  return trimmed;
}

function normalizePurchasedAtIso(value: string | null | undefined): string | null {
  if (!value) {
    return null;
  }
  const trimmed = value.trim();
  if (!trimmed) {
    return null;
  }
  const dateOnly = normalizeIsoDateOnly(trimmed);
  if (dateOnly) {
    return `${dateOnly}T00:00:00Z`;
  }
  const dtMatch = ISO_DATETIME_PATTERN.exec(trimmed);
  if (!dtMatch) {
    return null;
  }
  const datePart = normalizeIsoDateOnly(dtMatch[1]);
  if (!datePart) {
    return null;
  }
  const normalized = `${datePart}T${dtMatch[2]}${dtMatch[3] ?? 'Z'}`;
  return Number.isNaN(Date.parse(normalized)) ? null : normalized;
}

function computeReviewSummary(items: readonly ScanItemRecord[]): ScanReviewSummary {
  let pendingCount = 0;
  let approvedCount = 0;
  let skippedCount = 0;

  for (const item of items) {
    if (item.review_status === 'PENDING') {
      pendingCount++;
    } else if (item.review_status === 'APPROVED') {
      approvedCount++;
    } else if (item.review_status === 'SKIPPED') {
      skippedCount++;
    }
  }

  return {
    total_items: items.length,
    pending_count: pendingCount,
    approved_count: approvedCount,
    skipped_count: skippedCount,
  };
}

function computeReconciliationDeltaVnd(scan: ScanRecord): number | null {
  const lineTotal = scan.receipt_line_total_vnd;
  const targetTotal = scan.receipt_total_vnd ?? scan.receipt_subtotal_vnd;
  if (lineTotal === null || targetTotal === null) {
    return null;
  }
  return lineTotal - (scan.receipt_discount_vnd ?? 0) - targetTotal;
}

function toScanConflictError(status: ScanStatus): AppError {
  if (status === 'CONFIRMED') {
    return AppError.conflict('Bản quét đã được xác nhận trước đó', {
      reason: 'SCAN_ALREADY_CONFIRMED',
    });
  }
  if (status === 'PROCESSING') {
    return AppError.conflict('Bản quét đang được xử lý', {
      reason: 'SCAN_ALREADY_PROCESSING',
    });
  }
  return AppError.conflict('Trạng thái bản quét không hợp lệ cho thao tác này', {
    reason: 'SCAN_INVALID_STATUS',
  });
}

function mapAuditedItemToInsertInput(
  item: AuditedScanItem,
  sourceType: OcrSourceType,
  inheritedPurchasedAt: string | null,
): ScanItemInsertInput {
  const trimmedName = item.name.trim();
  const trimmedRaw = item.rawName.trim();
  const rawName = trimmedRaw || trimmedName || 'Món chưa rõ tên';
  const name = trimmedName || rawName;

  const qtyDisplay =
    item.qtyDisplay !== null && Number.isFinite(item.qtyDisplay) && item.qtyDisplay > 0
      ? item.qtyDisplay
      : null;
  const unitDisplay = normalizeUnitName(item.unitDisplay);

  const hasValidBase =
    item.conversionStatus !== 'UNKNOWN' &&
    item.qtyBase !== null &&
    Number.isFinite(item.qtyBase) &&
    item.qtyBase > 0 &&
    item.baseUnit !== null;

  const qtyBase: number | null = hasValidBase ? item.qtyBase : null;
  const baseUnit: BaseUnit | null = hasValidBase ? item.baseUnit : null;
  const conversionStatus: ConversionStatus = hasValidBase ? item.conversionStatus : 'UNKNOWN';

  const expiryDate = normalizeIsoDateOnly(item.expiryDate);
  const expirySource: ScanExpirySource =
    expiryDate === null && item.expirySource === 'LABEL' ? 'NONE' : item.expirySource;

  let reviewStatus = item.reviewStatus;
  if (reviewStatus === 'APPROVED' && (qtyDisplay === null || unitDisplay === null)) {
    reviewStatus = 'PENDING';
  }
  const skipReason: OcrSkipReason | null =
    reviewStatus === 'SKIPPED' ? (item.skipReason ?? 'USER_SKIPPED') : null;

  const confidenceScore =
    item.confidenceScore !== null && Number.isFinite(item.confidenceScore)
      ? Math.min(1, Math.max(0, item.confidenceScore))
      : null;

  return {
    line_number: item.lineNumber,
    ingredient_id: item.ingredientId,
    raw_name: rawName,
    name,
    qty_display: qtyDisplay,
    unit_display: unitDisplay,
    qty_base: qtyBase,
    base_unit: baseUnit,
    conversion_status: conversionStatus,
    expiry_date: expiryDate,
    expiry_source: expirySource,
    purchased_at: inheritedPurchasedAt,
    unit_price_vnd: toNonNegativeIntOrNull(item.unitPriceVnd),
    price_vnd: toNonNegativeIntOrNull(item.priceVnd),
    source_type: sourceType,
    match_status: item.matchStatus,
    review_status: reviewStatus,
    skip_reason: skipReason,
    audit_flags: [...new Set(item.auditFlags)],
    confidence_score: confidenceScore,
  };
}

function resolveUpdatedAuditFlags(params: {
  currentFlags: readonly OcrAuditFlag[];
  nextQtyDisplay: number | null;
  nextUnitDisplay: string | null;
  nextIngredientId: string | null;
  nextReviewStatus: ScanItemReviewStatus;
  qtyChanged: boolean;
  priceChanged: boolean;
  unitPriceChanged: boolean;
}): OcrAuditFlag[] {
  const {
    currentFlags,
    nextQtyDisplay,
    nextUnitDisplay,
    nextIngredientId,
    nextReviewStatus,
    qtyChanged,
    priceChanged,
    unitPriceChanged,
  } = params;

  const mathOrDecimalEdited = qtyChanged || priceChanged || unitPriceChanged;

  return currentFlags.filter((flag) => {
    switch (flag) {
      case 'MISSING_QTY':
        return nextQtyDisplay === null || nextQtyDisplay <= 0;
      case 'MISSING_UNIT':
        return nextUnitDisplay === null;
      case 'UNMATCHED_INGREDIENT':
        return nextIngredientId === null;
      case 'MATH_MISMATCH':
      case 'DECIMAL_SHIFT_SUSPECT':
      case 'DECIMAL_SHIFT_CORRECTED':
        return nextReviewStatus === 'PENDING' && !mathOrDecimalEdited;
      case 'OVERLAP_SUSPECT':
      case 'RECEIPT_TOTAL_MISMATCH':
        return nextReviewStatus === 'PENDING';
      default:
        return true;
    }
  });
}

function sameAuditFlags(a: readonly OcrAuditFlag[], b: readonly OcrAuditFlag[]): boolean {
  if (a.length !== b.length) {
    return false;
  }
  return a.every((flag, index) => flag === b[index]);
}

function isWriterRole(role: FridgeRole | null): boolean {
  return role === 'OWNER' || role === 'EDITOR';
}

/**
 * Application service orchestrating receipt/label scan creation, quota enforcement,
 * OCR extraction, deterministic auditing, item edits, confirmation, cancellation, and history.
 */
export class ScanService {
  private readonly dailyQuotaPerFridge: number;
  private readonly maxImagesPerScan: number;
  private readonly now: () => number;
  private readonly onOcrProcessed?: (telemetry: OcrProcessTelemetry) => void;
  private cachedAuditEngine: {
    readonly snapshot: CatalogSnapshot;
    readonly auditService: OcrAuditService;
  } | null = null;

  constructor(
    private readonly deps: ScanServiceDependencies,
    options: ScanServiceOptions = {},
  ) {
    this.dailyQuotaPerFridge = options.dailyQuotaPerFridge ?? DEFAULT_OCR_DAILY_QUOTA_PER_FRIDGE;
    this.maxImagesPerScan = options.maxImagesPerScan ?? DEFAULT_OCR_MAX_IMAGES_PER_SCAN;
    this.now = options.now ?? (() => Date.now());
    this.onOcrProcessed = options.onOcrProcessed;
  }

  async createScan(
    accessToken: string,
    userId: string,
    fridgeId: string,
    input: CreateScanInput,
  ): Promise<ScanRecord> {
    await this.requireWriterRole(accessToken, fridgeId, userId);

    const scanId = input.id.trim();
    if (!scanId) {
      throw AppError.badRequest('Mã bản quét không hợp lệ', { field: 'id' });
    }

    this.validateStoragePaths(fridgeId, scanId, input.bill_storage_paths);
    const paths = [...input.bill_storage_paths];

    return this.deps.scanRepository.createScan(accessToken, {
      id: scanId,
      fridge_id: fridgeId,
      created_by: userId,
      source_type: input.source_type,
      bill_storage_path: paths[0]!,
      bill_storage_paths: paths,
    });
  }

  async processScan(
    accessToken: string,
    userId: string,
    scanId: string,
  ): Promise<ScanReviewResult> {
    const scan = await this.requireScan(accessToken, scanId);
    await this.requireWriterRole(accessToken, scan.fridge_id, userId);

    if (scan.status !== 'UPLOADED' && scan.status !== 'FAILED') {
      throw toScanConflictError(scan.status);
    }

    this.validateStoragePaths(scan.fridge_id, scan.id, scan.bill_storage_paths);

    const sinceIso = new Date(this.now() - HOURS_24_MS).toISOString();
    const recentCount = await this.deps.scanRepository.countRecentProcessedScans(
      accessToken,
      scan.fridge_id,
      sinceIso,
    );
    if (recentCount >= this.dailyQuotaPerFridge) {
      throw AppError.rateLimited(
        `Tủ lạnh đã đạt giới hạn ${this.dailyQuotaPerFridge} lượt quét trong 24 giờ`,
        { reason: 'SCAN_DAILY_QUOTA_EXCEEDED' },
      );
    }

    const ocrProvider = this.deps.ocrProvider;
    if (!ocrProvider) {
      throw AppError.serviceUnavailable('Dịch vụ OCR hiện chưa được cấu hình', {
        reason: 'OCR_PROVIDER_UNAVAILABLE',
      });
    }

    const claimed = await this.deps.scanRepository.claimScanForProcessing(accessToken, scanId);
    if (!claimed) {
      const latest = await this.deps.scanRepository.getScanById(accessToken, scanId);
      if (!latest) {
        throw AppError.notFound('Không tìm thấy bản quét', { reason: 'SCAN_NOT_FOUND' });
      }
      throw toScanConflictError(latest.status);
    }

    const images = await this.downloadImagesOrFail(accessToken, scanId, claimed.bill_storage_paths);
    const extraction = await this.extractOcrOrFail(accessToken, scanId, ocrProvider, {
      sourceType: claimed.source_type,
      images,
    });

    if (extraction.lines.length === 0) {
      const failedScan = await this.deps.scanRepository.markScanFailed(
        accessToken,
        scanId,
        'NO_ITEMS_DETECTED',
      );
      this.emitOcrTelemetry(claimed, extraction, 0, null);
      return {
        ...failedScan,
        reconciliation_delta_vnd: computeReconciliationDeltaVnd(failedScan),
        summary: computeReviewSummary([]),
        items: [],
      };
    }

    try {
      const auditService = await this.getAuditService(accessToken);
      const audited = auditService.audit(extraction);
      const normalizedPurchasedAt = normalizePurchasedAtIso(audited.purchasedAt);

      const updateInput: CompleteScanUpdateInput = {
        merchant: audited.merchant?.trim() || null,
        purchased_at: normalizedPurchasedAt,
        receipt_subtotal_vnd: toNonNegativeIntOrNull(audited.receiptSubtotalVnd),
        receipt_discount_vnd: toNonNegativeIntOrNull(audited.receiptDiscountVnd),
        receipt_line_total_vnd: toNonNegativeIntOrNull(audited.receiptLineTotalVnd),
        receipt_total_vnd: toNonNegativeIntOrNull(audited.receiptTotalVnd),
        ocr_version: `${extraction.providerId}:${extraction.modelId}`,
      };

      const itemInserts = audited.items.map((item) =>
        mapAuditedItemToInsertInput(item, claimed.source_type, normalizedPurchasedAt),
      );

      const reviewResult = await this.deps.scanRepository.replaceScanItemsAndComplete(
        accessToken,
        scanId,
        updateInput,
        itemInserts,
      );

      this.emitOcrTelemetry(
        claimed,
        extraction,
        reviewResult.items.length,
        reviewResult.reconciliation_delta_vnd,
      );

      return reviewResult;
    } catch (err) {
      if (!(err instanceof AppError && err.statusCode === 409)) {
        const failMsg =
          err instanceof AppError
            ? (extractAppErrorReason(err) ?? err.code)
            : 'OCR_PERSISTENCE_FAILED';
        await this.safeMarkScanFailed(accessToken, scanId, failMsg);
      }
      throw err;
    }
  }

  async getScan(accessToken: string, scanId: string): Promise<ScanReviewResult> {
    const scan = await this.requireScan(accessToken, scanId);
    const items = await this.deps.scanRepository.getScanItems(accessToken, scanId);
    const sortedItems = [...items].sort((a, b) => a.line_number - b.line_number);

    return {
      ...scan,
      reconciliation_delta_vnd: computeReconciliationDeltaVnd(scan),
      summary: computeReviewSummary(sortedItems),
      items: sortedItems,
    };
  }

  async updateScanItem(
    accessToken: string,
    userId: string,
    scanId: string,
    itemId: string,
    patch: UpdateScanItemInput,
  ): Promise<ScanItemRecord> {
    const scan = await this.requireScan(accessToken, scanId);
    await this.requireWriterRole(accessToken, scan.fridge_id, userId);

    if (scan.status !== 'NEEDS_REVIEW') {
      throw toScanConflictError(scan.status);
    }

    const items = await this.deps.scanRepository.getScanItems(accessToken, scanId);
    const current = items.find((item) => item.id === itemId);
    if (!current) {
      throw AppError.notFound('Không tìm thấy dòng mặt hàng', { reason: 'SCAN_ITEM_NOT_FOUND' });
    }

    const persistencePatch = await this.buildUpdateItemPatch(accessToken, current, patch);
    const updated = await this.deps.scanRepository.updateScanItem(
      accessToken,
      scanId,
      itemId,
      persistencePatch,
    );

    const mergedItems = items.map((item) => (item.id === itemId ? updated : item));
    const hasAnyPrice = mergedItems.some((item) => item.price_vnd !== null);
    const nextLineTotalVnd = hasAnyPrice
      ? mergedItems.reduce((sum, item) => sum + (item.price_vnd ?? 0), 0)
      : null;

    await this.deps.scanRepository.recalculateScanLineTotal(accessToken, scanId, nextLineTotalVnd);
    return updated;
  }

  async confirmScan(
    accessToken: string,
    scanId: string,
    idempotencyKey: string,
  ): Promise<ConfirmScanResult> {
    const cleanKey = idempotencyKey.trim();
    if (cleanKey.length === 0 || cleanKey.length > 128) {
      throw AppError.badRequest('Header Idempotency-Key phải có độ dài từ 1 đến 128 ký tự', {
        field: 'Idempotency-Key',
        reason: cleanKey.length === 0 ? 'IDEMPOTENCY_KEY_REQUIRED' : 'INVALID_IDEMPOTENCY_KEY',
      });
    }

    return this.deps.scanRepository.confirmScan(accessToken, scanId, cleanKey);
  }

  async cancelScan(accessToken: string, userId: string, scanId: string): Promise<ScanRecord> {
    const scan = await this.requireScan(accessToken, scanId);
    await this.requireWriterRole(accessToken, scan.fridge_id, userId);

    if (scan.status !== 'UPLOADED' && scan.status !== 'NEEDS_REVIEW' && scan.status !== 'FAILED') {
      throw toScanConflictError(scan.status);
    }

    return this.deps.scanRepository.cancelScan(accessToken, scanId);
  }

  async listScanHistory(
    accessToken: string,
    userId: string,
    fridgeId: string,
    options: ListScansOptions = {},
  ): Promise<ListScansResult> {
    const role = await this.deps.scanRepository.getUserFridgeRole(accessToken, fridgeId, userId);
    if (!role) {
      throw AppError.forbidden('Bạn không có quyền xem lịch sử quét của tủ lạnh này');
    }

    return this.deps.scanRepository.listScansByFridge(accessToken, fridgeId, options);
  }

  private async requireScan(accessToken: string, scanId: string): Promise<ScanRecord> {
    const scan = await this.deps.scanRepository.getScanById(accessToken, scanId);
    if (!scan) {
      throw AppError.notFound('Không tìm thấy bản quét', { reason: 'SCAN_NOT_FOUND' });
    }
    return scan;
  }

  private async requireWriterRole(
    accessToken: string,
    fridgeId: string,
    userId: string,
  ): Promise<void> {
    const role = await this.deps.scanRepository.getUserFridgeRole(accessToken, fridgeId, userId);
    if (!isWriterRole(role)) {
      throw AppError.forbidden('Chỉ chủ tủ (OWNER) hoặc người chỉnh sửa (EDITOR) mới có quyền này');
    }
  }

  private validateStoragePaths(fridgeId: string, scanId: string, paths: readonly string[]): void {
    if (
      !fridgeId ||
      !scanId ||
      fridgeId.includes('/') ||
      scanId.includes('/') ||
      fridgeId.includes('..') ||
      scanId.includes('..') ||
      fridgeId.includes('\\') ||
      scanId.includes('\\') ||
      !Array.isArray(paths) ||
      paths.length === 0 ||
      paths.length > this.maxImagesPerScan
    ) {
      throw AppError.badRequest('Đường dẫn ảnh hóa đơn không hợp lệ', {
        reason: 'INVALID_STORAGE_PATH',
      });
    }

    const expectedPattern = new RegExp(
      `^${escapeRegExp(fridgeId)}/${escapeRegExp(scanId)}/[A-Za-z0-9._-]+\\.(?:jpg|jpeg|png|webp)$`,
      'i',
    );
    const seen = new Set<string>();

    for (const path of paths) {
      if (
        typeof path !== 'string' ||
        path.includes('..') ||
        path.includes('\\') ||
        !expectedPattern.test(path) ||
        seen.has(path)
      ) {
        throw AppError.badRequest('Đường dẫn ảnh hóa đơn không hợp lệ', {
          reason: 'INVALID_STORAGE_PATH',
        });
      }
      seen.add(path);
    }
  }

  private async getAuditService(accessToken: string): Promise<OcrAuditService> {
    const snapshot = await this.deps.catalogRepository.getCatalog(accessToken);
    if (this.cachedAuditEngine?.snapshot === snapshot) {
      return this.cachedAuditEngine.auditService;
    }
    const matcher = new OcrCatalogMatcherService(snapshot.ingredients, snapshot.aliases);
    const auditService = new OcrAuditService(matcher, snapshot.unitRules);
    this.cachedAuditEngine = { snapshot, auditService };
    return auditService;
  }

  private async downloadImagesOrFail(
    accessToken: string,
    scanId: string,
    paths: readonly string[],
  ): Promise<OcrInputImage[]> {
    try {
      return await Promise.all(
        paths.map((path) => this.deps.receiptStorageClient.downloadReceiptImage(accessToken, path)),
      );
    } catch (err) {
      if (err instanceof AppError) {
        await this.safeMarkScanFailed(accessToken, scanId, extractAppErrorReason(err) ?? err.code);
        throw err;
      }
      await this.safeMarkScanFailed(accessToken, scanId, 'STORAGE_DOWNLOAD_FAILED');
      throw AppError.serviceUnavailable('Không thể tải ảnh hóa đơn từ Supabase Storage');
    }
  }

  private async extractOcrOrFail(
    accessToken: string,
    scanId: string,
    ocrProvider: OcrProvider,
    request: { sourceType: OcrSourceType; images: readonly OcrInputImage[] },
  ): Promise<OcrExtractionResult> {
    try {
      return await ocrProvider.extract(request);
    } catch (err) {
      const reason = isTimeoutError(err) ? 'OCR_PROVIDER_TIMEOUT' : 'OCR_PROVIDER_UNAVAILABLE';
      await this.safeMarkScanFailed(accessToken, scanId, reason);
      throw AppError.serviceUnavailable(
        reason === 'OCR_PROVIDER_TIMEOUT'
          ? 'Quá thời gian chờ xử lý OCR'
          : 'Dịch vụ OCR tạm thời không khả dụng',
        { reason },
      );
    }
  }

  private async safeMarkScanFailed(
    accessToken: string,
    scanId: string,
    errorMessage: string,
  ): Promise<void> {
    try {
      await this.deps.scanRepository.markScanFailed(accessToken, scanId, errorMessage);
    } catch {
      // Preserve the primary storage/OCR failure if status rollback also fails.
    }
  }

  private emitOcrTelemetry(
    scan: ScanRecord,
    extraction: OcrExtractionResult,
    itemCount: number,
    reconciliationDeltaVnd: number | null,
  ): void {
    if (!this.onOcrProcessed) {
      return;
    }
    const telemetry: OcrProcessTelemetry = {
      scanId: scan.id,
      fridgeId: scan.fridge_id,
      providerId: extraction.providerId,
      modelId: extraction.modelId,
      pagesProcessed: extraction.usage.pagesProcessed,
      latencyMs: extraction.usage.latencyMs,
      promptTokens: extraction.usage.promptTokens,
      thoughtsTokens: extraction.usage.thoughtsTokens,
      outputTokens: extraction.usage.outputTokens,
      itemCount,
      reconciliationDeltaVnd,
    };
    try {
      this.onOcrProcessed(telemetry);
    } catch {
      // Telemetry callbacks must never abort scan processing.
    }
  }

  private async buildUpdateItemPatch(
    accessToken: string,
    current: ScanItemRecord,
    patch: UpdateScanItemInput,
  ): Promise<UpdateScanItemPersistencePatch> {
    const out: {
      ingredient_id?: string | null;
      name?: string;
      qty_display?: number | null;
      unit_display?: string | null;
      qty_base?: number | null;
      base_unit?: BaseUnit | null;
      conversion_status?: ConversionStatus;
      expiry_date?: string | null;
      expiry_source?: ScanExpirySource;
      purchased_at?: string | null;
      unit_price_vnd?: number | null;
      price_vnd?: number | null;
      match_status?: ScanItemMatchStatus;
      review_status?: ScanItemReviewStatus;
      skip_reason?: OcrSkipReason | null;
      audit_flags?: readonly OcrAuditFlag[];
    } = {};

    if (patch.name !== undefined) {
      const trimmedName = patch.name.trim();
      if (!trimmedName) {
        throw AppError.badRequest('Tên món không được để trống', { field: 'name' });
      }
      out.name = trimmedName;
    }

    let nextIngredientId = current.ingredient_id;
    if (patch.ingredient_id !== undefined) {
      const normalizedId = patch.ingredient_id === null ? null : patch.ingredient_id.trim() || null;
      nextIngredientId = normalizedId;
      out.ingredient_id = normalizedId;
    }
    const ingredientChanged =
      patch.ingredient_id !== undefined && nextIngredientId !== current.ingredient_id;
    if (ingredientChanged) {
      out.match_status = nextIngredientId !== null ? 'USER_MATCHED' : 'UNMATCHED';
    }

    let nextQtyDisplay = current.qty_display;
    if (patch.qty_display !== undefined) {
      if (patch.qty_display !== null) {
        if (!Number.isFinite(patch.qty_display) || patch.qty_display <= 0) {
          throw AppError.badRequest('Số lượng phải lớn hơn 0', {
            reason: 'INVALID_SCAN_ITEM_QUANTITY',
          });
        }
        nextQtyDisplay = patch.qty_display;
      } else {
        nextQtyDisplay = null;
      }
      out.qty_display = nextQtyDisplay;
    }
    const qtyChanged = patch.qty_display !== undefined && nextQtyDisplay !== current.qty_display;

    let nextUnitDisplay = current.unit_display;
    if (patch.unit_display !== undefined) {
      nextUnitDisplay = normalizeUnitName(patch.unit_display);
      out.unit_display = nextUnitDisplay;
    }
    const unitChanged =
      patch.unit_display !== undefined && nextUnitDisplay !== current.unit_display;

    if (qtyChanged || unitChanged || ingredientChanged) {
      const auditService = await this.getAuditService(accessToken);
      const resolved = auditService.resolveBaseQuantity({
        ingredientId: nextIngredientId,
        qtyDisplay: nextQtyDisplay,
        unitDisplay: nextUnitDisplay,
        packQty: null,
        packUnit: null,
      });
      out.qty_base = resolved.qtyBase;
      out.base_unit = resolved.baseUnit;
      out.conversion_status = resolved.conversionStatus;
    }

    if (patch.expiry_date !== undefined) {
      if (patch.expiry_date === null || patch.expiry_date.trim() === '') {
        out.expiry_date = null;
      } else {
        const normalizedDate = normalizeIsoDateOnly(patch.expiry_date);
        if (!normalizedDate) {
          throw AppError.badRequest('Ngày hết hạn không hợp lệ (YYYY-MM-DD)', {
            field: 'expiry_date',
          });
        }
        out.expiry_date = normalizedDate;
      }
    }

    const effectiveExpiryDate =
      out.expiry_date !== undefined ? out.expiry_date : current.expiry_date;

    if (effectiveExpiryDate === null) {
      if (patch.expiry_date !== undefined || patch.expiry_source !== undefined) {
        out.expiry_source = 'NONE';
      }
    } else if (patch.expiry_source !== undefined) {
      out.expiry_source = patch.expiry_source;
    } else if (
      out.expiry_date !== undefined &&
      (out.expiry_date !== current.expiry_date || current.expiry_source === 'NONE')
    ) {
      out.expiry_source = 'USER_INPUT';
    }

    if (patch.purchased_at !== undefined) {
      if (patch.purchased_at === null || patch.purchased_at.trim() === '') {
        out.purchased_at = null;
      } else {
        const normalizedPurchased = normalizePurchasedAtIso(patch.purchased_at);
        if (!normalizedPurchased) {
          throw AppError.badRequest('Ngày mua không hợp lệ', { field: 'purchased_at' });
        }
        out.purchased_at = normalizedPurchased;
      }
    }

    let unitPriceChanged = false;
    if (patch.unit_price_vnd !== undefined) {
      if (
        patch.unit_price_vnd !== null &&
        (!Number.isFinite(patch.unit_price_vnd) || patch.unit_price_vnd < 0)
      ) {
        throw AppError.badRequest('Đơn giá không hợp lệ', { field: 'unit_price_vnd' });
      }
      out.unit_price_vnd = toNonNegativeIntOrNull(patch.unit_price_vnd);
      unitPriceChanged = out.unit_price_vnd !== current.unit_price_vnd;
    }

    let priceChanged = false;
    if (patch.price_vnd !== undefined) {
      if (patch.price_vnd !== null && (!Number.isFinite(patch.price_vnd) || patch.price_vnd < 0)) {
        throw AppError.badRequest('Thành tiền không hợp lệ', { field: 'price_vnd' });
      }
      out.price_vnd = toNonNegativeIntOrNull(patch.price_vnd);
      priceChanged = out.price_vnd !== current.price_vnd;
    }

    const nextReviewStatus = patch.review_status ?? current.review_status;
    if (
      nextReviewStatus === 'APPROVED' &&
      (nextQtyDisplay === null || nextQtyDisplay <= 0 || !nextUnitDisplay)
    ) {
      throw AppError.badRequest('Món được duyệt phải có số lượng > 0 và đơn vị hợp lệ', {
        reason: 'INVALID_SCAN_ITEM_QUANTITY',
      });
    }

    if (patch.review_status !== undefined) {
      out.review_status = patch.review_status;
    }

    if (nextReviewStatus === 'PENDING' || nextReviewStatus === 'APPROVED') {
      if (
        patch.review_status !== undefined ||
        current.review_status === 'SKIPPED' ||
        current.skip_reason !== null ||
        patch.skip_reason !== undefined
      ) {
        out.skip_reason = null;
      }
    } else if (patch.skip_reason !== undefined) {
      out.skip_reason = patch.skip_reason;
    } else if (current.skip_reason === null) {
      out.skip_reason = 'USER_SKIPPED';
    }

    const nextAuditFlags = resolveUpdatedAuditFlags({
      currentFlags: current.audit_flags,
      nextQtyDisplay,
      nextUnitDisplay,
      nextIngredientId,
      nextReviewStatus,
      qtyChanged,
      priceChanged,
      unitPriceChanged,
    });
    if (!sameAuditFlags(current.audit_flags, nextAuditFlags)) {
      out.audit_flags = nextAuditFlags;
    }

    return out;
  }
}
