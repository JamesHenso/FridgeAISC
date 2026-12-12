import type { FridgeRole } from '../models/fridge.model.js';
import type {
  BaseUnit,
  ConversionStatus,
  OcrAuditFlag,
  OcrSkipReason,
  OcrSourceType,
  ScanItemMatchStatus,
  ScanItemReviewStatus,
} from '../models/ocr.model.js';
import type {
  CompleteScanUpdateInput,
  ConfirmScanResult,
  CreateScanPersistenceInput,
  ListScansOptions,
  ListScansResult,
  ScanExpirySource,
  ScanItemInsertInput,
  ScanItemRecord,
  ScanRecord,
  ScanRepository,
  ScanReviewResult,
  ScanReviewSummary,
  ScanStatus,
  UpdateScanItemPersistencePatch,
} from '../models/scan.model.js';
import { AppError } from '../utils/appError.js';
import { type SupabaseHttpConfig, supabaseFetchJson } from './supabaseClient.js';

const SCAN_SELECT = [
  'id',
  'fridge_id',
  'source_type',
  'status',
  'bill_storage_path',
  'bill_storage_paths',
  'merchant',
  'purchased_at',
  'receipt_subtotal_vnd',
  'receipt_discount_vnd',
  'receipt_line_total_vnd',
  'receipt_total_vnd',
  'ocr_version',
  'error_message',
  'confirmed_at',
  'created_at',
].join(',');

const SCAN_ITEM_SELECT = [
  'id',
  'line_number',
  'ingredient_id',
  'ingredient:ingredients(name,image_url)',
  'raw_name',
  'name',
  'qty_display',
  'unit_display',
  'qty_base',
  'base_unit',
  'conversion_status',
  'expiry_date',
  'expiry_source',
  'purchased_at',
  'unit_price_vnd',
  'price_vnd',
  'source_type',
  'match_status',
  'review_status',
  'skip_reason',
  'audit_flags',
  'confidence_score',
].join(',');

const BASE64URL_PATTERN = /^[A-Za-z0-9_-]+$/;
const SAFE_CURSOR_TIMESTAMP_PATTERN = /^[0-9Tt:.\-+Zz ]+$/;
const SAFE_CURSOR_ID_PATTERN = /^[A-Za-z0-9_-]+$/;

interface FridgeMemberRoleRow {
  role: FridgeRole;
}

interface ScanIdRow {
  id: string;
}

interface ScanRow {
  id: string;
  fridge_id: string;
  source_type: OcrSourceType;
  status: ScanStatus;
  bill_storage_path: string | null;
  bill_storage_paths?: readonly string[] | null;
  merchant: string | null;
  purchased_at: string | null;
  receipt_subtotal_vnd: number | string | null;
  receipt_discount_vnd: number | string | null;
  receipt_line_total_vnd: number | string | null;
  receipt_total_vnd: number | string | null;
  ocr_version: string | null;
  error_message: string | null;
  confirmed_at: string | null;
  created_at: string;
}

interface ScanItemRow {
  id: string;
  line_number: number | string;
  ingredient_id: string | null;
  ingredient?: { name: string; image_url?: string | null } | null;
  raw_name: string;
  name: string;
  qty_display: number | string | null;
  unit_display: string | null;
  qty_base: number | string | null;
  base_unit: BaseUnit | null;
  conversion_status: ConversionStatus;
  expiry_date: string | null;
  expiry_source: ScanExpirySource;
  purchased_at: string | null;
  unit_price_vnd: number | string | null;
  price_vnd: number | string | null;
  source_type: OcrSourceType;
  match_status: ScanItemMatchStatus;
  review_status: ScanItemReviewStatus;
  skip_reason?: OcrSkipReason | null;
  audit_flags?: readonly OcrAuditFlag[] | null;
  confidence_score: number | string | null;
}

interface ScanCursorPayload {
  created_at: string;
  id: string;
}

function toNullableNumber(value: number | string | null | undefined): number | null {
  if (value === null || value === undefined || value === '') {
    return null;
  }
  const numeric = typeof value === 'number' ? value : Number(value);
  return Number.isFinite(numeric) ? numeric : null;
}

function normalizeStoragePaths(
  paths: readonly string[] | null | undefined,
  legacyPath: string | null | undefined,
): string[] {
  if (Array.isArray(paths) && paths.length > 0) {
    return [...paths];
  }
  if (typeof legacyPath === 'string' && legacyPath.length > 0) {
    return [legacyPath];
  }
  return [];
}

function mapScanRow(row: ScanRow): ScanRecord {
  return {
    id: row.id,
    fridge_id: row.fridge_id,
    source_type: row.source_type,
    status: row.status,
    bill_storage_path: row.bill_storage_path ?? null,
    bill_storage_paths: normalizeStoragePaths(row.bill_storage_paths, row.bill_storage_path),
    merchant: row.merchant ?? null,
    purchased_at: row.purchased_at ?? null,
    receipt_subtotal_vnd: toNullableNumber(row.receipt_subtotal_vnd),
    receipt_discount_vnd: toNullableNumber(row.receipt_discount_vnd),
    receipt_line_total_vnd: toNullableNumber(row.receipt_line_total_vnd),
    receipt_total_vnd: toNullableNumber(row.receipt_total_vnd),
    ocr_version: row.ocr_version ?? null,
    error_message: row.error_message ?? null,
    confirmed_at: row.confirmed_at ?? null,
    created_at: row.created_at,
  };
}

function mapScanItemRow(row: ScanItemRow): ScanItemRecord {
  return {
    id: row.id,
    line_number: toNullableNumber(row.line_number) ?? 1,
    ingredient_id: row.ingredient_id ?? null,
    ingredient_name: row.ingredient?.name ?? null,
    image_url: row.ingredient?.image_url ?? null,
    raw_name: row.raw_name,
    name: row.name,
    qty_display: toNullableNumber(row.qty_display),
    unit_display: row.unit_display ?? null,
    qty_base: toNullableNumber(row.qty_base),
    base_unit: row.base_unit ?? null,
    conversion_status: row.conversion_status,
    expiry_date: row.expiry_date ?? null,
    expiry_source: row.expiry_source,
    purchased_at: row.purchased_at ?? null,
    unit_price_vnd: toNullableNumber(row.unit_price_vnd),
    price_vnd: toNullableNumber(row.price_vnd),
    source_type: row.source_type,
    match_status: row.match_status,
    review_status: row.review_status,
    skip_reason: row.skip_reason ?? null,
    audit_flags: Array.isArray(row.audit_flags) ? [...row.audit_flags] : [],
    confidence_score: toNullableNumber(row.confidence_score),
  };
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

function encodeScanCursor(createdAt: string, id: string): string {
  const payload: ScanCursorPayload = { created_at: createdAt, id };
  return Buffer.from(JSON.stringify(payload), 'utf8').toString('base64url');
}

function decodeScanCursor(cursor: string): ScanCursorPayload {
  if (!cursor || !BASE64URL_PATTERN.test(cursor)) {
    throw AppError.badRequest('Con trỏ phân trang không hợp lệ', { reason: 'INVALID_CURSOR' });
  }

  let parsed: unknown;
  try {
    const json = Buffer.from(cursor, 'base64url').toString('utf8');
    parsed = JSON.parse(json);
  } catch {
    throw AppError.badRequest('Con trỏ phân trang không hợp lệ', { reason: 'INVALID_CURSOR' });
  }

  if (typeof parsed !== 'object' || parsed === null) {
    throw AppError.badRequest('Con trỏ phân trang không hợp lệ', { reason: 'INVALID_CURSOR' });
  }

  const candidate = parsed as Partial<ScanCursorPayload>;
  if (
    typeof candidate.created_at !== 'string' ||
    typeof candidate.id !== 'string' ||
    !SAFE_CURSOR_TIMESTAMP_PATTERN.test(candidate.created_at) ||
    Number.isNaN(Date.parse(candidate.created_at)) ||
    !SAFE_CURSOR_ID_PATTERN.test(candidate.id)
  ) {
    throw AppError.badRequest('Con trỏ phân trang không hợp lệ', { reason: 'INVALID_CURSOR' });
  }

  return {
    created_at: candidate.created_at,
    id: candidate.id,
  };
}

/**
 * PostgREST + RPC persistence repository for OCR scans and scan_items using caller JWT forwarding.
 */
export class SupabaseScanRepository implements ScanRepository {
  constructor(private readonly config: SupabaseHttpConfig) {}

  async getUserFridgeRole(
    accessToken: string,
    fridgeId: string,
    userId: string,
  ): Promise<FridgeRole | null> {
    const encF = encodeURIComponent(fridgeId);
    const encU = encodeURIComponent(userId);
    const rows = await supabaseFetchJson<FridgeMemberRoleRow[]>(
      this.config,
      `/rest/v1/fridge_members?fridge_id=eq.${encF}&user_id=eq.${encU}&select=role`,
      { method: 'GET', accessToken },
    );

    return rows?.[0]?.role ?? null;
  }

  async createScan(accessToken: string, input: CreateScanPersistenceInput): Promise<ScanRecord> {
    const rows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?select=${SCAN_SELECT}`,
      {
        method: 'POST',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: {
          id: input.id,
          fridge_id: input.fridge_id,
          created_by: input.created_by,
          source_type: input.source_type,
          status: 'UPLOADED',
          bill_storage_path: input.bill_storage_path,
          bill_storage_paths: [...input.bill_storage_paths],
        },
      },
    );

    const created = rows?.[0];
    if (!created) {
      throw AppError.serviceUnavailable('Không thể tạo bản ghi quét mới');
    }

    return mapScanRow(created);
  }

  async getScanById(accessToken: string, scanId: string): Promise<ScanRecord | null> {
    const enc = encodeURIComponent(scanId);
    const rows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?id=eq.${enc}&select=${SCAN_SELECT}&limit=1`,
      { method: 'GET', accessToken },
    );

    return rows?.[0] ? mapScanRow(rows[0]) : null;
  }

  async listScansByFridge(
    accessToken: string,
    fridgeId: string,
    options: ListScansOptions,
  ): Promise<ListScansResult> {
    const limit =
      typeof options.limit === 'number' && Number.isFinite(options.limit)
        ? Math.min(100, Math.max(1, Math.trunc(options.limit)))
        : 20;

    const params: string[] = [
      `fridge_id=eq.${encodeURIComponent(fridgeId)}`,
      `select=${SCAN_SELECT}`,
    ];

    if (options.status) {
      params.push(`status=eq.${encodeURIComponent(options.status)}`);
    }

    if (options.cursor !== undefined) {
      const cursor = decodeScanCursor(options.cursor);
      const encCreatedAt = encodeURIComponent(cursor.created_at);
      const encId = encodeURIComponent(cursor.id);
      params.push(
        `or=(created_at.lt.${encCreatedAt},and(created_at.eq.${encCreatedAt},id.lt.${encId}))`,
      );
    }

    params.push('order=created_at.desc,id.desc');
    params.push(`limit=${limit + 1}`);

    const rows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?${params.join('&')}`,
      { method: 'GET', accessToken },
    );

    const hasMore = rows.length > limit;
    const pageRows = hasMore ? rows.slice(0, limit) : rows;
    const items = pageRows.map(mapScanRow);
    const lastItem = items[items.length - 1];
    const nextCursor =
      hasMore && lastItem ? encodeScanCursor(lastItem.created_at, lastItem.id) : null;

    return { items, nextCursor };
  }

  async countRecentProcessedScans(
    accessToken: string,
    fridgeId: string,
    sinceIso: string,
  ): Promise<number> {
    const encFridge = encodeURIComponent(fridgeId);
    const encSince = encodeURIComponent(sinceIso);
    const rows = await supabaseFetchJson<ScanIdRow[]>(
      this.config,
      `/rest/v1/scans?select=id&fridge_id=eq.${encFridge}&status=in.(PROCESSING,NEEDS_REVIEW,CONFIRMED,FAILED)&created_at=gte.${encSince}`,
      {
        method: 'GET',
        accessToken,
        headers: { Range: '0-500' },
      },
    );

    return rows.length;
  }

  async claimScanForProcessing(accessToken: string, scanId: string): Promise<ScanRecord | null> {
    const enc = encodeURIComponent(scanId);
    // Allow reclaiming scans stuck in PROCESSING (e.g., server crash/restart) after 3 minutes.
    const staleCutoff = new Date(Date.now() - 3 * 60 * 1000).toISOString();
    const orFilter = encodeURIComponent(
      `(status.in.(UPLOADED,FAILED),and(status.eq.PROCESSING,updated_at.lt.${staleCutoff}))`,
    );
    const rows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?id=eq.${enc}&or=${orFilter}&select=${SCAN_SELECT}`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: {
          status: 'PROCESSING',
          error_message: null,
        },
      },
    );

    return rows?.[0] ? mapScanRow(rows[0]) : null;
  }

  async replaceScanItemsAndComplete(
    accessToken: string,
    scanId: string,
    update: CompleteScanUpdateInput,
    items: readonly ScanItemInsertInput[],
  ): Promise<ScanReviewResult> {
    const enc = encodeURIComponent(scanId);

    await supabaseFetchJson<void>(this.config, `/rest/v1/scan_items?scan_id=eq.${enc}`, {
      method: 'DELETE',
      accessToken,
    });

    let mappedItems: ScanItemRecord[] = [];
    if (items.length > 0) {
      const insertPayload = items.map((item) => ({
        scan_id: scanId,
        ...item,
      }));
      const insertedRows = await supabaseFetchJson<ScanItemRow[]>(
        this.config,
        `/rest/v1/scan_items?select=${SCAN_ITEM_SELECT}`,
        {
          method: 'POST',
          accessToken,
          headers: { Prefer: 'return=representation' },
          body: insertPayload,
        },
      );

      mappedItems = (insertedRows ?? [])
        .map(mapScanItemRow)
        .sort((a, b) => a.line_number - b.line_number);
    }

    const updatedScanRows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?id=eq.${enc}&status=eq.PROCESSING&select=${SCAN_SELECT}`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: {
          status: 'NEEDS_REVIEW',
          error_message: null,
          ...update,
        },
      },
    );

    const updatedScanRow = updatedScanRows?.[0];
    if (!updatedScanRow) {
      throw AppError.conflict('Không thể cập nhật trạng thái quét', {
        reason: 'SCAN_INVALID_STATUS',
      });
    }

    const scan = mapScanRow(updatedScanRow);
    return {
      ...scan,
      reconciliation_delta_vnd: computeReconciliationDeltaVnd(scan),
      summary: computeReviewSummary(mappedItems),
      items: mappedItems,
    };
  }

  async markScanFailed(
    accessToken: string,
    scanId: string,
    errorMessage: string,
  ): Promise<ScanRecord> {
    const enc = encodeURIComponent(scanId);
    const rows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?id=eq.${enc}&status=neq.CONFIRMED&select=${SCAN_SELECT}`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: {
          status: 'FAILED',
          error_message: errorMessage,
        },
      },
    );

    const updated = rows?.[0];
    if (!updated) {
      throw AppError.conflict('Không thể cập nhật trạng thái quét sang thất bại', {
        reason: 'SCAN_INVALID_STATUS',
      });
    }

    return mapScanRow(updated);
  }

  async cancelScan(accessToken: string, scanId: string): Promise<ScanRecord> {
    const enc = encodeURIComponent(scanId);
    const rows = await supabaseFetchJson<ScanRow[]>(
      this.config,
      `/rest/v1/scans?id=eq.${enc}&status=in.(UPLOADED,NEEDS_REVIEW,FAILED)&select=${SCAN_SELECT}`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: {
          status: 'CANCELLED',
        },
      },
    );

    const updated = rows?.[0];
    if (!updated) {
      throw AppError.conflict('Không thể hủy bản quét ở trạng thái hiện tại', {
        reason: 'SCAN_INVALID_STATUS',
      });
    }

    return mapScanRow(updated);
  }

  async getScanItems(accessToken: string, scanId: string): Promise<ScanItemRecord[]> {
    const enc = encodeURIComponent(scanId);
    const rows = await supabaseFetchJson<ScanItemRow[]>(
      this.config,
      `/rest/v1/scan_items?scan_id=eq.${enc}&select=${SCAN_ITEM_SELECT}&order=line_number.asc`,
      { method: 'GET', accessToken },
    );

    return (rows ?? []).map(mapScanItemRow);
  }

  async updateScanItem(
    accessToken: string,
    scanId: string,
    itemId: string,
    patch: UpdateScanItemPersistencePatch,
  ): Promise<ScanItemRecord> {
    const encItem = encodeURIComponent(itemId);
    const encScan = encodeURIComponent(scanId);
    const rows = await supabaseFetchJson<ScanItemRow[]>(
      this.config,
      `/rest/v1/scan_items?id=eq.${encItem}&scan_id=eq.${encScan}&select=${SCAN_ITEM_SELECT}`,
      {
        method: 'PATCH',
        accessToken,
        headers: { Prefer: 'return=representation' },
        body: patch,
      },
    );

    const updated = rows?.[0];
    if (!updated) {
      throw AppError.notFound('Không tìm thấy dòng mặt hàng', {
        reason: 'SCAN_ITEM_NOT_FOUND',
      });
    }

    return mapScanItemRow(updated);
  }

  async recalculateScanLineTotal(
    accessToken: string,
    scanId: string,
    lineTotalVnd: number | null,
  ): Promise<void> {
    const encScan = encodeURIComponent(scanId);
    await supabaseFetchJson<void>(this.config, `/rest/v1/scans?id=eq.${encScan}`, {
      method: 'PATCH',
      accessToken,
      body: {
        receipt_line_total_vnd: lineTotalVnd,
      },
    });
  }

  async confirmScan(
    accessToken: string,
    scanId: string,
    idempotencyKey: string,
  ): Promise<ConfirmScanResult> {
    const result = await supabaseFetchJson<ConfirmScanResult>(
      this.config,
      '/rest/v1/rpc/confirm_scan',
      {
        method: 'POST',
        accessToken,
        body: {
          p_scan_id: scanId,
          p_idempotency_key: idempotencyKey,
        },
      },
    );

    return {
      scan_id: result.scan_id,
      status: result.status,
      created_count: toNullableNumber(result.created_count) ?? 0,
      created_food_ids: Array.isArray(result.created_food_ids) ? result.created_food_ids : [],
    };
  }
}
