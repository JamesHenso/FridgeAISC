import type {
  InventoryLot,
  RiskCase,
  RiskFeatures,
  RiskLevel,
  SyntheticRetailDataset,
} from "./types.js";

const DAY_MS = 86_400_000;
const SALES_WINDOW_DAYS = 60;

function round(value: number): number {
  return Number(value.toFixed(2));
}

function salesForLot(dataset: SyntheticRetailDataset, lot: InventoryLot, asOfMs: number) {
  const windowStart = asOfMs - SALES_WINDOW_DAYS * DAY_MS;
  return dataset.sales_history.filter((sale) => {
    const soldAt = Date.parse(sale.sold_at);
    return sale.store_id === lot.store_id
      && sale.sku === lot.sku
      && soldAt >= windowStart
      && soldAt < asOfMs;
  });
}

function riskLevel(score: number): RiskLevel {
  if (score >= 80) return "CRITICAL";
  if (score >= 60) return "HIGH";
  if (score >= 30) return "MEDIUM";
  return "LOW";
}

export function calculateLotFeatures(
  dataset: SyntheticRetailDataset,
  lotId: string,
  asOf: string,
): RiskFeatures {
  const lot = dataset.inventory_lots.find((item) => item.lot_id === lotId);
  if (!lot) throw new Error(`Unknown inventory lot: ${lotId}`);
  const asOfMs = Date.parse(asOf);
  if (!Number.isFinite(asOfMs)) throw new Error("asOf must be a valid ISO date");

  const daysToExpiry = Math.max(0, Math.ceil((Date.parse(lot.expiry_date) - asOfMs) / DAY_MS));
  const unitsSold = salesForLot(dataset, lot, asOfMs)
    .reduce((sum, sale) => sum + sale.quantity, 0);
  const averageDailySales = round(unitsSold / SALES_WINDOW_DAYS);
  const expectedSales = round(Math.min(lot.quantity_on_hand, averageDailySales * daysToExpiry));
  const expectedSurplus = round(Math.max(0, lot.quantity_on_hand - expectedSales));
  const estimatedWasteValue = round(expectedSurplus * lot.unit_cost);

  const surplusRatio = lot.quantity_on_hand === 0 ? 0 : expectedSurplus / lot.quantity_on_hand;
  const expiryUrgency = Math.max(0, Math.min(1, 1 - daysToExpiry / 7));
  const valueSeverity = Math.min(1, estimatedWasteValue / 50);
  const wasteRiskScore = round(surplusRatio * 50 + expiryUrgency * 35 + valueSeverity * 15);

  return {
    days_to_expiry: daysToExpiry,
    quantity_on_hand: lot.quantity_on_hand,
    average_daily_sales: averageDailySales,
    expected_sales_until_expiry: expectedSales,
    expected_surplus: expectedSurplus,
    estimated_waste_value: estimatedWasteValue,
    waste_risk_score: wasteRiskScore,
    risk_level: riskLevel(wasteRiskScore),
  };
}

export function detectRiskCases(dataset: SyntheticRetailDataset, asOf: string): RiskCase[] {
  const asOfMs = Date.parse(asOf);
  return dataset.inventory_lots.flatMap((lot) => {
    const features = calculateLotFeatures(dataset, lot.lot_id, asOf);
    if (features.expected_surplus <= 0 || features.days_to_expiry > 7 || features.waste_risk_score < 30) return [];

    const unitsSold = salesForLot(dataset, lot, asOfMs)
      .reduce((sum, sale) => sum + sale.quantity, 0);
    const caseId = `RISK_${lot.lot_id}`;
    const riskCase: RiskCase = {
      id: caseId,
      lot_id: lot.lot_id,
      store_id: lot.store_id,
      sku: lot.sku,
      product_name: lot.product_name,
      category: lot.category,
      detected_at: new Date(asOfMs).toISOString(),
      features,
      evidence: {
        inputs: {
          as_of: new Date(asOfMs).toISOString(),
          window_days: SALES_WINDOW_DAYS,
          quantity_on_hand: lot.quantity_on_hand,
          units_sold_in_window: unitsSold,
          unit_cost: lot.unit_cost,
          expiry_date: lot.expiry_date,
        },
        formulas: {
          average_daily_sales: "units_sold_in_60_day_window / 60",
          expected_sales_until_expiry: "min(quantity_on_hand, average_daily_sales * days_to_expiry)",
          expected_surplus: "max(0, quantity_on_hand - expected_sales_until_expiry)",
          estimated_waste_value: "expected_surplus * unit_cost",
          waste_risk_score: "surplus_ratio * 50 + expiry_urgency * 35 + value_severity * 15",
        },
        intermediates: features,
        reason: `${features.risk_level} risk: expected surplus ${features.expected_surplus} units with ${features.days_to_expiry} days to expiry; estimated synthetic waste value ${features.estimated_waste_value}.`,
      },
      data_origin: "SYNTHETIC",
    };
    return [riskCase];
  });
}

