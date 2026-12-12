import type {
  AuditedReceiptResult,
  AuditedScanItem,
  BaseUnit,
  ConversionStatus,
  OcrAuditFlag,
  OcrExtractedLine,
  OcrExtractionResult,
  OcrSkipReason,
  ScanItemReviewStatus,
  UnitConversionRule,
} from '../models/ocr.model.js';
import {
  normalizeTextAccentless,
  type OcrCatalogMatcherService,
} from './ocrCatalogMatcher.service.js';

const UNIT_CANONICAL_ALIASES: Readonly<Record<string, string>> = {
  g: 'g',
  gr: 'g',
  gam: 'g',
  gram: 'g',
  kg: 'kg',
  kilogram: 'kg',
  ml: 'ml',
  l: 'lít',
  lit: 'lít',
  lít: 'lít',
  pcs: 'pcs',
  quả: 'quả',
  qua: 'quả',
  trái: 'trái',
  trai: 'trái',
  củ: 'củ',
  cu: 'củ',
  con: 'con',
  cái: 'cái',
  cai: 'cái',
};

const PACKAGE_UNITS = new Set([
  'hộp',
  'hop',
  'chai',
  'lon',
  'gói',
  'goi',
  'túi',
  'tui',
  'vỉ',
  'vi',
  'lốc',
  'loc',
  'khay',
  'bịch',
  'bich',
  'thùng',
  'thung',
  'hũ',
  'hu',
  'tuýp',
  'tuyp',
  'bó',
  'bo',
  'cây',
  'cay',
]);

export const RECEIPT_TOTAL_TOLERANCE_VND = 1_000;

export function normalizeUnitName(unit: string | null | undefined): string | null {
  if (!unit) return null;
  const trimmed = unit.trim();
  if (!trimmed) return null;
  // Preserve case sensitivity for 'M' (tablespoon) vs 'm' (teaspoon)
  if (trimmed === 'M' || trimmed === 'm') return trimmed;
  const lower = trimmed.toLowerCase();
  return UNIT_CANONICAL_ALIASES[lower] ?? lower;
}

export class OcrAuditService {
  private readonly globalUnitRules = new Map<string, UnitConversionRule>();
  private readonly ingredientUnitRules = new Map<string, UnitConversionRule>();

  constructor(
    private readonly catalogMatcher: OcrCatalogMatcherService,
    unitRules: readonly UnitConversionRule[],
  ) {
    for (const rule of unitRules) {
      const normalizedFrom = normalizeUnitName(rule.fromUnit) ?? rule.fromUnit.trim();
      if (rule.ingredientId) {
        this.ingredientUnitRules.set(`${rule.ingredientId}::${normalizedFrom}`, rule);
      } else {
        this.globalUnitRules.set(normalizedFrom, rule);
      }
    }
  }

  audit(extraction: OcrExtractionResult): AuditedReceiptResult {
    const isReceipt = extraction.sourceType === 'RECEIPT';

    // First compute receipt-level reconciliation across ALL lines (including non-foods/bags)
    // so we know whether the receipt sum balances before deciding unique decimal-shift fixes.
    const rawSumVnd = extraction.lines.reduce((sum, line) => sum + (line.lineTotalVnd ?? 0), 0);
    const totalLineDiscountVnd = extraction.lines.reduce(
      (sum, line) => sum + (line.lineDiscountVnd ?? 0),
      0,
    );
    const hasAnyPrice = extraction.lines.some((line) => line.lineTotalVnd !== null);
    const receiptLineTotalVnd = hasAnyPrice ? rawSumVnd : null;
    const rawReceiptDiscountVnd = extraction.receiptDiscountVnd ?? 0;
    const targetTotalVnd = extraction.receiptTotalVnd ?? extraction.receiptSubtotalVnd;

    // Guard against double-counting footer discount summaries (e.g., WinMart prints
    // "CHIET KHAU HOI VIEN WIN: -19,700" after per-item discounts were already netted).
    const isDuplicateLineDiscountSummary =
      rawReceiptDiscountVnd > 0 &&
      totalLineDiscountVnd > 0 &&
      Math.abs(rawReceiptDiscountVnd - totalLineDiscountVnd) <= 100 &&
      receiptLineTotalVnd !== null &&
      targetTotalVnd !== null &&
      Math.abs(receiptLineTotalVnd - targetTotalVnd) <= RECEIPT_TOTAL_TOLERANCE_VND;

    const effectiveReceiptDiscountVnd = isDuplicateLineDiscountSummary ? 0 : rawReceiptDiscountVnd;

    const reconciliationDeltaVnd =
      receiptLineTotalVnd !== null && targetTotalVnd !== null
        ? receiptLineTotalVnd - effectiveReceiptDiscountVnd - targetTotalVnd
        : null;

    const receiptBalances =
      reconciliationDeltaVnd !== null &&
      Math.abs(reconciliationDeltaVnd) <= RECEIPT_TOTAL_TOLERANCE_VND;

    const receiptAuditFlags: OcrAuditFlag[] = [];
    if (
      reconciliationDeltaVnd !== null &&
      Math.abs(reconciliationDeltaVnd) > RECEIPT_TOTAL_TOLERANCE_VND
    ) {
      receiptAuditFlags.push('RECEIPT_TOTAL_MISMATCH');
    }

    // Detect duplicate normalized lines when multi-page scan failed total reconciliation
    const multiPageDiscrepancy = extraction.usage.pagesProcessed > 1 && !receiptBalances;
    const lineKeyCounts = new Map<string, number>();
    if (multiPageDiscrepancy) {
      for (const line of extraction.lines) {
        const key = `${normalizeTextAccentless(line.rawName)}::${line.lineTotalVnd ?? 'x'}`;
        lineKeyCounts.set(key, (lineKeyCounts.get(key) ?? 0) + 1);
      }
    }

    const auditedItems: AuditedScanItem[] = extraction.lines.map((line, idx) =>
      this.auditLine(line, idx + 1, {
        isReceipt,
        receiptBalances,
        multiPageDiscrepancy,
        lineKeyCounts,
      }),
    );

    return {
      merchant: extraction.merchant,
      purchasedAt: extraction.purchasedAt,
      receiptSubtotalVnd: extraction.receiptSubtotalVnd,
      receiptDiscountVnd:
        extraction.receiptDiscountVnd === null ? null : effectiveReceiptDiscountVnd,
      receiptLineTotalVnd,
      receiptTotalVnd: extraction.receiptTotalVnd,
      reconciliationDeltaVnd,
      receiptAuditFlags,
      items: auditedItems,
    };
  }

  private auditLine(
    line: OcrExtractedLine,
    lineNumber: number,
    ctx: {
      isReceipt: boolean;
      receiptBalances: boolean;
      multiPageDiscrepancy: boolean;
      lineKeyCounts: ReadonlyMap<string, number>;
    },
  ): AuditedScanItem {
    const flags: OcrAuditFlag[] = [];

    // 1. Non-food / bag / discount lines -> SKIPPED with explicit skipReason (never silently deleted!)
    if (line.lineType !== 'FOOD') {
      const skipReason: OcrSkipReason = line.lineType;
      return {
        lineNumber,
        rawName: line.rawName,
        name: (line.normalizedName ?? line.rawName).trim(),
        lineType: line.lineType,
        ingredientId: null,
        fallbackCategory: 'Không phải thực phẩm',
        qtyDisplay: line.purchaseQty,
        unitDisplay: normalizeUnitName(line.purchaseUnit),
        qtyBase: null,
        baseUnit: null,
        conversionStatus: 'UNKNOWN',
        unitPriceVnd: line.unitPriceVnd,
        priceVnd: line.lineTotalVnd,
        lineDiscountVnd: line.lineDiscountVnd,
        expiryDate: null,
        expirySource: 'NONE',
        matchStatus: 'UNMATCHED',
        reviewStatus: 'SKIPPED',
        skipReason,
        auditFlags: [],
        confidenceScore: line.ocrConfidence,
        candidates: [],
      };
    }

    // 2. Line-level math audit & decimal-shift detection
    let qtyDisplay = line.purchaseQty;
    const unitDisplay = normalizeUnitName(line.purchaseUnit);

    if (qtyDisplay === null || qtyDisplay <= 0) {
      flags.push('MISSING_QTY');
    }
    if (!unitDisplay) {
      flags.push('MISSING_UNIT');
    }

    if (
      qtyDisplay !== null &&
      qtyDisplay > 0 &&
      line.unitPriceVnd !== null &&
      line.lineTotalVnd !== null
    ) {
      const discount = line.lineDiscountVnd ?? 0;
      const expectedGross = qtyDisplay * line.unitPriceVnd;
      const expectedNet = Math.max(0, Math.round(expectedGross) - discount);
      const tolerance = Math.max(100, Math.round(expectedGross * 0.01));

      if (Math.abs(expectedNet - line.lineTotalVnd) > tolerance) {
        const isSmallMetricUnit = unitDisplay === 'g' || unitDisplay === 'ml';
        const scaledGross = (qtyDisplay / 1000) * line.unitPriceVnd;
        const scaledNet = Math.max(0, Math.round(scaledGross) - discount);
        const scaledTolerance = Math.max(100, Math.round(scaledGross * 0.01));
        const matchesPerKgOrLitPrice =
          isSmallMetricUnit && Math.abs(scaledNet - line.lineTotalVnd) <= scaledTolerance;

        if (!matchesPerKgOrLitPrice) {
          const shiftMatches = [10, 100, 1000].filter((divisor) => {
            const shiftedQty = qtyDisplay! / divisor;
            const shiftedGross = shiftedQty * line.unitPriceVnd!;
            const shiftedNet = Math.max(0, Math.round(shiftedGross) - discount);
            const shiftedTol = Math.max(100, Math.round(shiftedGross * 0.01));
            return Math.abs(shiftedNet - line.lineTotalVnd!) <= shiftedTol;
          });

          if (shiftMatches.length === 1 && ctx.receiptBalances) {
            // Only correct when there is a single unambiguous power-of-10 shift AND receipt sum balances
            qtyDisplay = Number((qtyDisplay / shiftMatches[0]!).toFixed(4));
            flags.push('DECIMAL_SHIFT_CORRECTED');
          } else if (shiftMatches.length >= 1) {
            flags.push('DECIMAL_SHIFT_SUSPECT');
            flags.push('MATH_MISMATCH');
          } else {
            flags.push('MATH_MISMATCH');
          }
        }
      }
    }

    if (ctx.multiPageDiscrepancy) {
      const key = `${normalizeTextAccentless(line.rawName)}::${line.lineTotalVnd ?? 'x'}`;
      if ((ctx.lineKeyCounts.get(key) ?? 0) > 1) {
        flags.push('OVERLAP_SUSPECT');
      }
    }

    // 3. Deterministic Catalog Matching (try LLM-normalized name first, fall back to rawName)
    const primaryMatch = line.normalizedName
      ? this.catalogMatcher.match(line.normalizedName, 3)
      : this.catalogMatcher.match(line.rawName, 3);
    const match =
      primaryMatch.matchStatus === 'AUTO_MATCHED' || !line.normalizedName
        ? primaryMatch
        : this.pickBetterMatch(primaryMatch, this.catalogMatcher.match(line.rawName, 3));

    if (match.matchStatus !== 'AUTO_MATCHED') {
      flags.push('UNMATCHED_INGREDIENT');
    }

    // 4. Base-unit conversion (supports both direct weighed units and purchaseQty * packQty)
    const resolvedUnit = this.resolveBaseQuantity({
      ingredientId: match.ingredientId,
      qtyDisplay,
      unitDisplay,
      packQty: line.packQty,
      packUnit: normalizeUnitName(line.packUnit),
    });

    const displayName = match.canonicalName ?? (line.normalizedName ?? line.rawName).trim();
    const fallbackCategory = match.category ?? 'Khác';

    // 5. Expiry invariant: RECEIPT never invents expiry_date
    const expiryDate = ctx.isReceipt ? null : line.expiryDate;
    const expirySource = expiryDate ? 'LABEL' : 'NONE';

    // 7. Strict 4-condition AUTO-APPROVED gate
    const canAutoApprove =
      match.matchStatus === 'AUTO_MATCHED' &&
      qtyDisplay !== null &&
      qtyDisplay > 0 &&
      unitDisplay !== null &&
      flags.length === 0;

    const reviewStatus: ScanItemReviewStatus = canAutoApprove ? 'APPROVED' : 'PENDING';

    return {
      lineNumber,
      rawName: line.rawName,
      name: displayName,
      lineType: 'FOOD',
      ingredientId: match.ingredientId,
      fallbackCategory,
      qtyDisplay,
      unitDisplay,
      qtyBase: resolvedUnit.qtyBase,
      baseUnit: resolvedUnit.baseUnit,
      conversionStatus: resolvedUnit.conversionStatus,
      unitPriceVnd: line.unitPriceVnd,
      priceVnd: line.lineTotalVnd,
      lineDiscountVnd: line.lineDiscountVnd,
      expiryDate,
      expirySource,
      matchStatus: match.matchStatus,
      reviewStatus,
      skipReason: null,
      auditFlags: flags,
      confidenceScore:
        line.ocrConfidence !== null
          ? Number(Math.min(line.ocrConfidence, match.confidence || line.ocrConfidence).toFixed(3))
          : match.confidence > 0
            ? match.confidence
            : null,
      candidates: match.candidates,
    };
  }

  private pickBetterMatch(
    first: ReturnType<OcrCatalogMatcherService['match']>,
    second: ReturnType<OcrCatalogMatcherService['match']>,
  ): ReturnType<OcrCatalogMatcherService['match']> {
    if (second.matchStatus === 'AUTO_MATCHED') return second;
    return second.confidence > first.confidence ? second : first;
  }

  private lookupRule(ingredientId: string | null, unit: string): UnitConversionRule | undefined {
    if (ingredientId) {
      const specific = this.ingredientUnitRules.get(`${ingredientId}::${unit}`);
      if (specific) return specific;
    }
    return this.globalUnitRules.get(unit);
  }

  public resolveBaseQuantity(params: {
    ingredientId: string | null;
    qtyDisplay: number | null;
    unitDisplay: string | null;
    packQty: number | null;
    packUnit: string | null;
  }): {
    qtyBase: number | null;
    baseUnit: BaseUnit | null;
    conversionStatus: ConversionStatus;
  } {
    const { ingredientId, qtyDisplay, unitDisplay, packQty, packUnit } = params;
    if (qtyDisplay === null || !Number.isFinite(qtyDisplay) || qtyDisplay <= 0 || !unitDisplay) {
      return { qtyBase: null, baseUnit: null, conversionStatus: 'UNKNOWN' };
    }

    const toBaseResult = (
      rawQty: number,
      rule: UnitConversionRule,
    ): {
      qtyBase: number | null;
      baseUnit: BaseUnit | null;
      conversionStatus: ConversionStatus;
    } => {
      const qtyBase = Number(rawQty.toFixed(4));
      if (!Number.isFinite(qtyBase) || qtyBase <= 0) {
        return { qtyBase: null, baseUnit: null, conversionStatus: 'UNKNOWN' };
      }
      return {
        qtyBase,
        baseUnit: rule.toBaseUnit,
        conversionStatus: rule.conversionStatus,
      };
    };

    // Direct rule on purchase unit (e.g. "0.356 kg" -> 356 g, "10 quả" -> 10 pcs)
    const directRule = this.lookupRule(ingredientId, unitDisplay);
    if (directRule) {
      return toBaseResult(qtyDisplay * directRule.factor, directRule);
    }

    // Package unit × pack size (e.g. "2 hộp" × "1 lít" -> 2000 ml; "1 vỉ" × "10 quả" -> 10 pcs)
    if (
      packQty !== null &&
      Number.isFinite(packQty) &&
      packQty > 0 &&
      packUnit &&
      PACKAGE_UNITS.has(unitDisplay)
    ) {
      const packRule = this.lookupRule(ingredientId, packUnit);
      if (packRule) {
        return toBaseResult(qtyDisplay * packQty * packRule.factor, packRule);
      }
    }

    return { qtyBase: null, baseUnit: null, conversionStatus: 'UNKNOWN' };
  }
}
