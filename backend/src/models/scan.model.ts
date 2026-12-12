import type { FridgeRole } from './fridge.model.js';
import type {
  BaseUnit,
  CatalogAlias,
  CatalogIngredient,
  ConversionStatus,
  OcrAuditFlag,
  OcrInputImage,
  OcrSkipReason,
  OcrSourceType,
  ScanItemMatchStatus,
  ScanItemReviewStatus,
  UnitConversionRule,
} from './ocr.model.js';

export type ScanStatus =
  'UPLOADED' | 'PROCESSING' | 'NEEDS_REVIEW' | 'CONFIRMED' | 'FAILED' | 'CANCELLED';

export type ScanExpirySource = 'LABEL' | 'USER_INPUT' | 'ESTIMATED' | 'NONE';

export interface ScanRecord {
  readonly id: string;
  readonly fridge_id: string;
  readonly source_type: OcrSourceType;
  readonly status: ScanStatus;
  readonly bill_storage_path: string | null;
  readonly bill_storage_paths: readonly string[];
  readonly merchant: string | null;
  readonly purchased_at: string | null;
  readonly receipt_subtotal_vnd: number | null;
  readonly receipt_discount_vnd: number | null;
  readonly receipt_line_total_vnd: number | null;
  readonly receipt_total_vnd: number | null;
  readonly ocr_version: string | null;
  readonly error_message: string | null;
  readonly confirmed_at: string | null;
  readonly created_at: string;
}

export interface ScanItemRecord {
  readonly id: string;
  readonly line_number: number;
  readonly ingredient_id: string | null;
  readonly ingredient_name: string | null;
  readonly image_url?: string | null;
  readonly raw_name: string;
  readonly name: string;
  readonly qty_display: number | null;
  readonly unit_display: string | null;
  readonly qty_base: number | null;
  readonly base_unit: BaseUnit | null;
  readonly conversion_status: ConversionStatus;
  readonly expiry_date: string | null;
  readonly expiry_source: ScanExpirySource;
  readonly purchased_at: string | null;
  readonly unit_price_vnd: number | null;
  readonly price_vnd: number | null;
  readonly source_type: OcrSourceType;
  readonly match_status: ScanItemMatchStatus;
  readonly review_status: ScanItemReviewStatus;
  readonly skip_reason: OcrSkipReason | null;
  readonly audit_flags: readonly OcrAuditFlag[];
  readonly confidence_score: number | null;
}

export interface ScanReviewSummary {
  readonly total_items: number;
  readonly pending_count: number;
  readonly approved_count: number;
  readonly skipped_count: number;
}

export interface ScanReviewResult extends ScanRecord {
  readonly reconciliation_delta_vnd: number | null;
  readonly summary: ScanReviewSummary;
  readonly items: readonly ScanItemRecord[];
}

export interface ConfirmScanResult {
  readonly scan_id: string;
  readonly status: 'CONFIRMED';
  readonly created_count: number;
  readonly created_food_ids: readonly string[];
}

export interface IngredientSearchItem {
  readonly id: string;
  readonly name: string;
  readonly category: string;
  readonly base_unit: BaseUnit;
  readonly recipe_count: number;
}

export interface CatalogSnapshot {
  readonly ingredients: readonly CatalogIngredient[];
  readonly aliases: readonly CatalogAlias[];
  readonly unitRules: readonly UnitConversionRule[];
  readonly loadedAtMs: number;
}

export interface CreateScanInput {
  readonly id: string;
  readonly source_type: OcrSourceType;
  readonly bill_storage_paths: readonly string[];
  readonly bill_storage_path?: string | null;
}

export interface CreateScanPersistenceInput {
  readonly id: string;
  readonly fridge_id: string;
  readonly created_by: string;
  readonly source_type: OcrSourceType;
  readonly bill_storage_path: string;
  readonly bill_storage_paths: readonly string[];
}

export interface ScanItemInsertInput {
  readonly line_number: number;
  readonly ingredient_id: string | null;
  readonly raw_name: string;
  readonly name: string;
  readonly qty_display: number | null;
  readonly unit_display: string | null;
  readonly qty_base: number | null;
  readonly base_unit: BaseUnit | null;
  readonly conversion_status: ConversionStatus;
  readonly expiry_date: string | null;
  readonly expiry_source: ScanExpirySource;
  readonly purchased_at: string | null;
  readonly unit_price_vnd: number | null;
  readonly price_vnd: number | null;
  readonly source_type: OcrSourceType;
  readonly match_status: ScanItemMatchStatus;
  readonly review_status: ScanItemReviewStatus;
  readonly skip_reason: OcrSkipReason | null;
  readonly audit_flags: readonly OcrAuditFlag[];
  readonly confidence_score: number | null;
}

export interface CompleteScanUpdateInput {
  readonly merchant: string | null;
  readonly purchased_at: string | null;
  readonly receipt_subtotal_vnd: number | null;
  readonly receipt_discount_vnd: number | null;
  readonly receipt_line_total_vnd: number | null;
  readonly receipt_total_vnd: number | null;
  readonly ocr_version: string;
}

export interface UpdateScanItemInput {
  readonly ingredient_id?: string | null;
  readonly name?: string;
  readonly qty_display?: number | null;
  readonly unit_display?: string | null;
  readonly expiry_date?: string | null;
  readonly expiry_source?: ScanExpirySource;
  readonly purchased_at?: string | null;
  readonly unit_price_vnd?: number | null;
  readonly price_vnd?: number | null;
  readonly review_status?: ScanItemReviewStatus;
  readonly skip_reason?: OcrSkipReason | null;
}

export interface UpdateScanItemPersistencePatch {
  readonly ingredient_id?: string | null;
  readonly name?: string;
  readonly qty_display?: number | null;
  readonly unit_display?: string | null;
  readonly qty_base?: number | null;
  readonly base_unit?: BaseUnit | null;
  readonly conversion_status?: ConversionStatus;
  readonly expiry_date?: string | null;
  readonly expiry_source?: ScanExpirySource;
  readonly purchased_at?: string | null;
  readonly unit_price_vnd?: number | null;
  readonly price_vnd?: number | null;
  readonly match_status?: ScanItemMatchStatus;
  readonly review_status?: ScanItemReviewStatus;
  readonly skip_reason?: OcrSkipReason | null;
  readonly audit_flags?: readonly OcrAuditFlag[];
}

export interface ListScansOptions {
  readonly status?: ScanStatus;
  readonly cursor?: string;
  readonly limit?: number;
}

export interface ListScansResult {
  readonly items: ScanRecord[];
  readonly nextCursor: string | null;
}

export interface CatalogRepository {
  getCatalog(accessToken: string): Promise<CatalogSnapshot>;
  searchIngredients(
    accessToken: string,
    query: string,
    limit: number,
  ): Promise<IngredientSearchItem[]>;
}

export interface ReceiptStorageClient {
  downloadReceiptImage(accessToken: string, storagePath: string): Promise<OcrInputImage>;
}

export interface ScanRepository {
  getUserFridgeRole(
    accessToken: string,
    fridgeId: string,
    userId: string,
  ): Promise<FridgeRole | null>;
  createScan(accessToken: string, input: CreateScanPersistenceInput): Promise<ScanRecord>;
  getScanById(accessToken: string, scanId: string): Promise<ScanRecord | null>;
  listScansByFridge(
    accessToken: string,
    fridgeId: string,
    options: ListScansOptions,
  ): Promise<ListScansResult>;
  countRecentProcessedScans(
    accessToken: string,
    fridgeId: string,
    sinceIso: string,
  ): Promise<number>;
  claimScanForProcessing(accessToken: string, scanId: string): Promise<ScanRecord | null>;
  replaceScanItemsAndComplete(
    accessToken: string,
    scanId: string,
    update: CompleteScanUpdateInput,
    items: readonly ScanItemInsertInput[],
  ): Promise<ScanReviewResult>;
  markScanFailed(accessToken: string, scanId: string, errorMessage: string): Promise<ScanRecord>;
  cancelScan(accessToken: string, scanId: string): Promise<ScanRecord>;
  getScanItems(accessToken: string, scanId: string): Promise<ScanItemRecord[]>;
  updateScanItem(
    accessToken: string,
    scanId: string,
    itemId: string,
    patch: UpdateScanItemPersistencePatch,
  ): Promise<ScanItemRecord>;
  recalculateScanLineTotal(
    accessToken: string,
    scanId: string,
    lineTotalVnd: number | null,
  ): Promise<void>;
  confirmScan(
    accessToken: string,
    scanId: string,
    idempotencyKey: string,
  ): Promise<ConfirmScanResult>;
}
