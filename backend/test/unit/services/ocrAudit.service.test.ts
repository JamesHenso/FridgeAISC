import { describe, expect, it } from 'vitest';
import type {
  CatalogAlias,
  CatalogIngredient,
  OcrExtractionResult,
  UnitConversionRule,
} from '../../../src/models/ocr.model.js';
import { OcrAuditService } from '../../../src/services/ocrAudit.service.js';
import { OcrCatalogMatcherService } from '../../../src/services/ocrCatalogMatcher.service.js';

const INGREDIENTS: CatalogIngredient[] = [
  {
    id: '978db9d2-3162-4385-a385-005fa933dd66',
    name: 'Thịt ba chỉ',
    baseUnit: 'g',
    category: 'Thịt heo',
    recipeCount: 9,
  },
  {
    id: '30c416c2-19de-45ac-9a3e-682a78dfdf9a',
    name: 'Sữa tươi không đường',
    baseUnit: 'ml',
    category: 'Sữa & phô mai',
    recipeCount: 4,
  },
  {
    id: '89f8fa58-3a66-4115-a621-91fb287b63c9',
    name: 'Trứng gà',
    baseUnit: 'pcs',
    category: 'Trứng',
    recipeCount: 18,
  },
  {
    id: '565b1736-c434-40ce-a6bd-424ebe87139e',
    name: 'Dầu ăn',
    baseUnit: 'ml',
    category: 'Gia vị & nước chấm',
    recipeCount: 50,
  },
  {
    id: '0934e3ac-d5de-40a6-a702-0b36076d607d',
    name: 'Mực ống nguyên con đông lạnh',
    baseUnit: 'g',
    category: 'Cá & hải sản',
    recipeCount: 2,
  },
];

const ALIASES: CatalogAlias[] = [
  {
    ingredientId: '978db9d2-3162-4385-a385-005fa933dd66',
    aliasName: 'Thịt ba rọi heo',
    confidence: 0.95,
  },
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
  { ingredientId: null, fromUnit: 'quả', toBaseUnit: 'pcs', factor: 1, conversionStatus: 'EXACT' },
];

function makeAuditor(): OcrAuditService {
  const matcher = new OcrCatalogMatcherService(INGREDIENTS, ALIASES);
  return new OcrAuditService(matcher, UNIT_RULES);
}

function makeBaseExtraction(overrides: Partial<OcrExtractionResult> = {}): OcrExtractionResult {
  return {
    providerId: 'test',
    modelId: 'test-model',
    sourceType: 'RECEIPT',
    merchant: 'Bách hóa XANH',
    purchasedAt: '2026-11-20',
    receiptSubtotalVnd: null,
    receiptDiscountVnd: 0,
    receiptTotalVnd: null,
    lines: [],
    usage: {
      latencyMs: 500,
      promptTokens: 100,
      thoughtsTokens: 0,
      outputTokens: 100,
      totalTokens: 200,
      pagesProcessed: 1,
      estimatedCostUsd: 0.001,
    },
    warnings: [],
    ...overrides,
  };
}

describe('OcrAuditService', () => {
  it('reconciles total including SKIPPED non-food/bag lines and auto-approves clean food items', () => {
    const auditor = makeAuditor();
    const audited = auditor.audit(
      makeBaseExtraction({
        receiptTotalVnd: 169604,
        lines: [
          {
            rawName: 'Thịt ba chỉ heo (NK)',
            normalizedName: 'Thịt ba chỉ',
            lineType: 'FOOD',
            purchaseQty: 0.356,
            purchaseUnit: 'kg',
            packQty: null,
            packUnit: null,
            unitPriceVnd: 159000,
            lineDiscountVnd: 0,
            lineTotalVnd: 56604,
            expiryDate: '2026-11-30', // must be stripped on RECEIPT
            manufacturedAt: null,
            ocrConfidence: 0.96,
          },
          {
            rawName: 'ST TT VNM K.DUONG 1L',
            normalizedName: 'Sữa tươi không đường',
            lineType: 'FOOD',
            purchaseQty: 2,
            purchaseUnit: 'hộp',
            packQty: 1,
            packUnit: 'lít',
            unitPriceVnd: 37000,
            lineDiscountVnd: 0,
            lineTotalVnd: 74000,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
          {
            rawName: 'Nước rửa chén Sunlight 750g',
            normalizedName: 'Nước rửa chén',
            lineType: 'NON_FOOD',
            purchaseQty: 1,
            purchaseUnit: 'chai',
            packQty: 750,
            packUnit: 'g',
            unitPriceVnd: 37000,
            lineDiscountVnd: 0,
            lineTotalVnd: 37000,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
          {
            rawName: 'Túi tự hủy sinh học',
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
            ocrConfidence: 0.95,
          },
        ],
      }),
    );

    expect(audited.reconciliationDeltaVnd).toBe(0);
    expect(audited.receiptAuditFlags).toEqual([]);

    const pork = audited.items[0]!;
    expect(pork.rawName).toBe('Thịt ba chỉ heo (NK)');
    expect(pork.qtyBase).toBe(356);
    expect(pork.baseUnit).toBe('g');
    expect(pork.conversionStatus).toBe('EXACT');
    expect(pork.expiryDate).toBeNull();
    expect(pork.expirySource).toBe('NONE');
    expect(pork.reviewStatus).toBe('APPROVED');

    const milk = audited.items[1]!;
    expect(milk.qtyDisplay).toBe(2);
    expect(milk.unitDisplay).toBe('hộp');
    expect(milk.qtyBase).toBe(2000);
    expect(milk.baseUnit).toBe('ml');
    expect(milk.conversionStatus).toBe('EXACT');
    expect(milk.reviewStatus).toBe('APPROVED');

    const soap = audited.items[2]!;
    expect(soap.reviewStatus).toBe('SKIPPED');
    expect(soap.skipReason).toBe('NON_FOOD');
    expect(soap.priceVnd).toBe(37000);

    const bag = audited.items[3]!;
    expect(bag.reviewStatus).toBe('SKIPPED');
    expect(bag.skipReason).toBe('BAG_OR_FEE');
  });

  it('auto-corrects unambiguous 1000x decimal shift ONLY when receipt total balances, and keeps item PENDING', () => {
    const auditor = makeAuditor();
    const balanced = auditor.audit(
      makeBaseExtraction({
        receiptTotalVnd: 56604,
        lines: [
          {
            rawName: 'Thịt ba chỉ heo',
            normalizedName: 'Thịt ba chỉ',
            lineType: 'FOOD',
            purchaseQty: 356, // misread 0.356 kg as 356 kg
            purchaseUnit: 'kg',
            packQty: null,
            packUnit: null,
            unitPriceVnd: 159000,
            lineDiscountVnd: 0,
            lineTotalVnd: 56604,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.9,
          },
        ],
      }),
    );

    expect(balanced.items[0]!.qtyDisplay).toBe(0.356);
    expect(balanced.items[0]!.qtyBase).toBe(356);
    expect(balanced.items[0]!.auditFlags).toContain('DECIMAL_SHIFT_CORRECTED');
    expect(balanced.items[0]!.reviewStatus).toBe('PENDING');

    const unbalanced = auditor.audit(
      makeBaseExtraction({
        receiptTotalVnd: 99999, // does NOT balance
        lines: [
          {
            rawName: 'Thịt ba chỉ heo',
            normalizedName: 'Thịt ba chỉ',
            lineType: 'FOOD',
            purchaseQty: 356,
            purchaseUnit: 'kg',
            packQty: null,
            packUnit: null,
            unitPriceVnd: 159000,
            lineDiscountVnd: 0,
            lineTotalVnd: 56604,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.9,
          },
        ],
      }),
    );

    // Must NOT silently overwrite when receipt does not reconcile
    expect(unbalanced.items[0]!.qtyDisplay).toBe(356);
    expect(unbalanced.items[0]!.auditFlags).toContain('DECIMAL_SHIFT_SUSPECT');
    expect(unbalanced.items[0]!.auditFlags).toContain('MATH_MISMATCH');
    expect(unbalanced.items[0]!.reviewStatus).toBe('PENDING');
  });

  it('flags OVERLAP_SUSPECT on duplicate lines when multi-page receipt total does not reconcile', () => {
    const auditor = makeAuditor();
    const audited = auditor.audit(
      makeBaseExtraction({
        receiptTotalVnd: 32500, // only 1 carton on real receipt, duplicated across page seam
        usage: {
          latencyMs: 1200,
          promptTokens: 200,
          thoughtsTokens: 0,
          outputTokens: 120,
          totalTokens: 320,
          pagesProcessed: 2,
          estimatedCostUsd: 0.001,
        },
        lines: [
          {
            rawName: 'Trứng gà CP vỉ 10 quả',
            normalizedName: 'Trứng gà',
            lineType: 'FOOD',
            purchaseQty: 1,
            purchaseUnit: 'vỉ',
            packQty: 10,
            packUnit: 'quả',
            unitPriceVnd: 32500,
            lineDiscountVnd: 0,
            lineTotalVnd: 32500,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
          {
            rawName: 'Trứng gà CP vỉ 10 quả',
            normalizedName: 'Trứng gà',
            lineType: 'FOOD',
            purchaseQty: 1,
            purchaseUnit: 'vỉ',
            packQty: 10,
            packUnit: 'quả',
            unitPriceVnd: 32500,
            lineDiscountVnd: 0,
            lineTotalVnd: 32500,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
        ],
      }),
    );

    expect(audited.receiptAuditFlags).toContain('RECEIPT_TOTAL_MISMATCH');
    expect(audited.items[0]!.auditFlags).toContain('OVERLAP_SUSPECT');
    expect(audited.items[0]!.reviewStatus).toBe('PENDING');
  });

  it('preserves LABEL expiry and resolves base quantity for product labels', () => {
    const auditor = makeAuditor();
    const audited = auditor.audit(
      makeBaseExtraction({
        sourceType: 'PRODUCT_LABEL',
        lines: [
          {
            rawName: 'Dầu ăn Tường An 1L',
            normalizedName: 'Dầu ăn',
            lineType: 'FOOD',
            purchaseQty: 1,
            purchaseUnit: 'chai',
            packQty: 1,
            packUnit: 'lít',
            unitPriceVnd: 54000,
            lineDiscountVnd: 0,
            lineTotalVnd: 54000,
            expiryDate: '2027-05-01',
            manufacturedAt: '2026-05-01',
            ocrConfidence: 0.95,
          },
          {
            rawName: 'Mực ống nguyên con đông lạnh 500g',
            normalizedName: 'Mực ống nguyên con đông lạnh',
            lineType: 'FOOD',
            purchaseQty: 1,
            purchaseUnit: 'gói',
            packQty: 500,
            packUnit: 'g',
            unitPriceVnd: 115000,
            lineDiscountVnd: 0,
            lineTotalVnd: 115000,
            expiryDate: '2027-01-15',
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
        ],
      }),
    );

    expect(audited.items[0]!.expiryDate).toBe('2027-05-01');
    expect(audited.items[0]!.expirySource).toBe('LABEL');
    expect(audited.items[1]!.qtyBase).toBe(500);
  });

  it('does not double-subtract footer discount summary when per-item discounts were already netted', () => {
    const auditor = makeAuditor();
    const audited = auditor.audit(
      makeBaseExtraction({
        merchant: 'WinMart+',
        receiptDiscountVnd: 19700,
        receiptTotalVnd: 152800,
        lines: [
          {
            rawName: 'THIT BA ROI HEO MEATDELI 400G',
            normalizedName: 'Thịt ba rọi heo',
            lineType: 'FOOD',
            purchaseQty: 1,
            purchaseUnit: 'khay',
            packQty: 400,
            packUnit: 'g',
            unitPriceVnd: 68500,
            lineDiscountVnd: 13700,
            lineTotalVnd: 54800,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
          {
            rawName: 'RAU MUONG WINECO 300G',
            normalizedName: 'Rau muống',
            lineType: 'FOOD',
            purchaseQty: 2,
            purchaseUnit: 'gói',
            packQty: 300,
            packUnit: 'g',
            unitPriceVnd: 15000,
            lineDiscountVnd: 6000,
            lineTotalVnd: 24000,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
          {
            rawName: 'ST TT VNM K.DUONG 1L',
            normalizedName: 'Sữa tươi không đường',
            lineType: 'FOOD',
            purchaseQty: 2,
            purchaseUnit: 'hộp',
            packQty: 1,
            packUnit: 'lít',
            unitPriceVnd: 37000,
            lineDiscountVnd: 0,
            lineTotalVnd: 74000,
            expiryDate: null,
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
        ],
      }),
    );

    expect(audited.reconciliationDeltaVnd).toBe(0);
    expect(audited.receiptDiscountVnd).toBe(0);
    expect(audited.receiptAuditFlags).toEqual([]);
  });

  it('resolveBaseQuantity returns UNKNOWN with null qtyBase when conversion rounds to 0 at 4 decimal places', () => {
    const auditor = makeAuditor();

    // Direct rule rounding to zero (0.00001 * 1 = 0.00001 -> 0.0000)
    expect(
      auditor.resolveBaseQuantity({
        ingredientId: null,
        qtyDisplay: 0.00001,
        unitDisplay: 'g',
        packQty: null,
        packUnit: null,
      }),
    ).toEqual({
      qtyBase: null,
      baseUnit: null,
      conversionStatus: 'UNKNOWN',
    });

    // Pack rule rounding to zero (0.00001 * 1 * 1 = 0.00001 -> 0.0000)
    expect(
      auditor.resolveBaseQuantity({
        ingredientId: null,
        qtyDisplay: 0.00001,
        unitDisplay: 'hộp',
        packQty: 1,
        packUnit: 'g',
      }),
    ).toEqual({
      qtyBase: null,
      baseUnit: null,
      conversionStatus: 'UNKNOWN',
    });
  });

  it('accepts weigh-scale g with per-kg unit price (MEATDeli 563 g * 106.900 đ/kg = 60.185 đ) without false shift/mismatch flags', () => {
    const auditor = makeAuditor();
    const audited = auditor.audit(
      makeBaseExtraction({
        sourceType: 'PRODUCT_LABEL',
        merchant: 'MEATDeli',
        receiptTotalVnd: 60185,
        lines: [
          {
            rawName: 'Thịt ba rọi MEATDeli',
            normalizedName: 'Thịt ba chỉ',
            lineType: 'FOOD',
            purchaseQty: 563,
            purchaseUnit: 'g',
            packQty: null,
            packUnit: null,
            unitPriceVnd: 106900,
            lineDiscountVnd: 0,
            lineTotalVnd: 60185,
            expiryDate: '2026-12-05',
            manufacturedAt: '2026-12-01',
            ocrConfidence: 0.96,
          },
        ],
      }),
    );

    const item = audited.items[0]!;
    expect(item.qtyDisplay).toBe(563);
    expect(item.unitDisplay).toBe('g');
    expect(item.qtyBase).toBe(563);
    expect(item.baseUnit).toBe('g');
    expect(item.conversionStatus).toBe('EXACT');
    expect(item.auditFlags).toEqual([]);
    expect(item.reviewStatus).toBe('APPROVED');
    expect(item.expiryDate).toBe('2026-12-05');
    expect(item.expirySource).toBe('LABEL');
  });

  it('accepts ml with per-lít unit price and still flags genuine math mismatches in g', () => {
    const auditor = makeAuditor();
    const audited = auditor.audit(
      makeBaseExtraction({
        sourceType: 'PRODUCT_LABEL',
        lines: [
          {
            rawName: 'Sữa tươi không đường 500ml',
            normalizedName: 'Sữa tươi không đường',
            lineType: 'FOOD',
            purchaseQty: 500,
            purchaseUnit: 'ml',
            packQty: null,
            packUnit: null,
            unitPriceVnd: 37000,
            lineDiscountVnd: 0,
            lineTotalVnd: 18500,
            expiryDate: '2026-12-10',
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
          {
            rawName: 'Thịt ba rọi MEATDeli',
            normalizedName: 'Thịt ba chỉ',
            lineType: 'FOOD',
            purchaseQty: 563,
            purchaseUnit: 'g',
            packQty: null,
            packUnit: null,
            unitPriceVnd: 106900,
            lineDiscountVnd: 0,
            lineTotalVnd: 90000,
            expiryDate: '2026-12-05',
            manufacturedAt: null,
            ocrConfidence: 0.95,
          },
        ],
      }),
    );

    const milk = audited.items[0]!;
    expect(milk.qtyDisplay).toBe(500);
    expect(milk.unitDisplay).toBe('ml');
    expect(milk.auditFlags).toEqual([]);
    expect(milk.reviewStatus).toBe('APPROVED');

    const badPork = audited.items[1]!;
    expect(badPork.qtyDisplay).toBe(563);
    expect(badPork.auditFlags).toContain('MATH_MISMATCH');
    expect(badPork.reviewStatus).toBe('PENDING');
  });
});
