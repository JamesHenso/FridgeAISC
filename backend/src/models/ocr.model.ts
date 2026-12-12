export type OcrSourceType = 'RECEIPT' | 'EXPIRY_LABEL' | 'PRODUCT_LABEL';

export type OcrLineType = 'FOOD' | 'NON_FOOD' | 'BAG_OR_FEE' | 'DISCOUNT_LINE';

export type OcrSkipReason = 'NON_FOOD' | 'BAG_OR_FEE' | 'DISCOUNT_LINE' | 'USER_SKIPPED';

export type OcrAuditFlag =
  | 'MATH_MISMATCH'
  | 'MISSING_QTY'
  | 'MISSING_UNIT'
  | 'DECIMAL_SHIFT_SUSPECT'
  | 'DECIMAL_SHIFT_CORRECTED'
  | 'OVERLAP_SUSPECT'
  | 'RECEIPT_TOTAL_MISMATCH'
  | 'UNMATCHED_INGREDIENT';

export type BaseUnit = 'g' | 'ml' | 'pcs';

export type ConversionStatus = 'EXACT' | 'ESTIMATED' | 'UNKNOWN';

export type ScanItemMatchStatus = 'AUTO_MATCHED' | 'USER_MATCHED' | 'UNMATCHED';

export type ScanItemReviewStatus = 'PENDING' | 'APPROVED' | 'SKIPPED';

export type SupportedOcrMimeType = 'image/jpeg' | 'image/png' | 'image/webp';

export interface OcrInputImage {
  readonly filename: string;
  readonly mimeType: SupportedOcrMimeType;
  readonly data: Uint8Array;
}

export interface OcrExtractRequest {
  readonly sourceType: OcrSourceType;
  readonly images: readonly OcrInputImage[];
  readonly hintStoreChain?: string;
}

export interface OcrExtractedLine {
  readonly rawName: string;
  readonly normalizedName: string | null;
  readonly lineType: OcrLineType;
  readonly purchaseQty: number | null;
  readonly purchaseUnit: string | null;
  readonly packQty: number | null;
  readonly packUnit: string | null;
  readonly unitPriceVnd: number | null;
  readonly lineDiscountVnd: number | null;
  readonly lineTotalVnd: number | null;
  readonly expiryDate: string | null;
  readonly manufacturedAt: string | null;
  readonly ocrConfidence: number | null;
}

export interface OcrUsageMetrics {
  readonly latencyMs: number;
  readonly promptTokens: number | null;
  readonly thoughtsTokens: number | null;
  readonly outputTokens: number | null;
  readonly totalTokens: number | null;
  readonly pagesProcessed: number;
  readonly estimatedCostUsd: number | null;
}

export interface OcrExtractionResult {
  readonly providerId: string;
  readonly modelId: string;
  readonly sourceType: OcrSourceType;
  readonly merchant: string | null;
  readonly purchasedAt: string | null;
  readonly receiptSubtotalVnd: number | null;
  readonly receiptDiscountVnd: number | null;
  readonly receiptTotalVnd: number | null;
  readonly lines: readonly OcrExtractedLine[];
  readonly usage: OcrUsageMetrics;
  readonly warnings: readonly string[];
}

export interface OcrProvider {
  readonly id: string;
  readonly modelId: string;
  extract(request: OcrExtractRequest): Promise<OcrExtractionResult>;
}

export interface CatalogIngredient {
  readonly id: string;
  readonly name: string;
  readonly baseUnit: BaseUnit;
  readonly category: string;
  readonly recipeCount: number;
}

export interface CatalogAlias {
  readonly ingredientId: string;
  readonly aliasName: string;
  readonly confidence: number;
}

export interface UnitConversionRule {
  readonly ingredientId: string | null;
  readonly fromUnit: string;
  readonly toBaseUnit: BaseUnit;
  readonly factor: number;
  readonly conversionStatus: 'EXACT' | 'ESTIMATED';
}

export interface CatalogMatchCandidate {
  readonly ingredientId: string;
  readonly name: string;
  readonly category: string;
  readonly score: number;
  readonly recipeCount: number;
  readonly matchSource: 'EXACT' | 'ALIAS' | 'BM25_HYBRID';
}

export interface CatalogMatchResult {
  readonly matchStatus: 'AUTO_MATCHED' | 'UNMATCHED';
  readonly ingredientId: string | null;
  readonly canonicalName: string | null;
  readonly category: string | null;
  readonly confidence: number;
  readonly candidates: readonly CatalogMatchCandidate[];
}

export interface AuditedScanItem {
  readonly lineNumber: number;
  readonly rawName: string;
  readonly name: string;
  readonly lineType: OcrLineType;
  readonly ingredientId: string | null;
  readonly fallbackCategory: string;
  readonly qtyDisplay: number | null;
  readonly unitDisplay: string | null;
  readonly qtyBase: number | null;
  readonly baseUnit: BaseUnit | null;
  readonly conversionStatus: ConversionStatus;
  readonly unitPriceVnd: number | null;
  readonly priceVnd: number | null;
  readonly lineDiscountVnd: number | null;
  readonly expiryDate: string | null;
  readonly expirySource: 'LABEL' | 'USER_INPUT' | 'ESTIMATED' | 'NONE';
  readonly matchStatus: ScanItemMatchStatus;
  readonly reviewStatus: ScanItemReviewStatus;
  readonly skipReason: OcrSkipReason | null;
  readonly auditFlags: readonly OcrAuditFlag[];
  readonly confidenceScore: number | null;
  readonly candidates: readonly CatalogMatchCandidate[];
}

export interface AuditedReceiptResult {
  readonly merchant: string | null;
  readonly purchasedAt: string | null;
  readonly receiptSubtotalVnd: number | null;
  readonly receiptDiscountVnd: number | null;
  readonly receiptLineTotalVnd: number | null;
  readonly receiptTotalVnd: number | null;
  readonly reconciliationDeltaVnd: number | null;
  readonly receiptAuditFlags: readonly OcrAuditFlag[];
  readonly items: readonly AuditedScanItem[];
}
