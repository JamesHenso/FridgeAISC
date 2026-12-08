import type { ActionPlan, OutcomeComparison, ScenarioMetrics } from "./types.js";

function round(value: number): number {
  return Number(value.toFixed(2));
}

function metrics(overrides: Partial<ScenarioMetrics>): ScenarioMetrics {
  return {
    units_transferred: 0,
    units_sold_after_promotion: 0,
    units_wasted: 0,
    revenue: 0,
    transfer_cost: 0,
    discount_cost: 0,
    waste_value_avoided: 0,
    ...overrides,
  };
}

export function buildOutcomeComparison(plan: ActionPlan): OutcomeComparison {
  const baselineWaste = plan.evidence.intermediates.expected_surplus;
  const baselineWasteValue = plan.evidence.intermediates.estimated_waste_value;
  const unitCost = plan.evidence.inputs.unit_cost;
  const transferUnits = plan.transfer?.quantity ?? 0;
  const promotionUnits = plan.promotion?.expected_units_sold ?? 0;
  const fullUnitPrice = plan.promotion && plan.promotion.expected_units_sold > 0
    ? plan.promotion.expected_revenue
      / plan.promotion.expected_units_sold
      / (1 - plan.promotion.discount_percentage / 100)
    : 0;
  const transferRevenue = round(transferUnits * fullUnitPrice);
  const afterTransferWaste = Math.max(0, round(baselineWaste - transferUnits));
  const combinedWaste = Math.max(0, round(afterTransferWaste - promotionUnits));

  return {
    baseline: metrics({ units_wasted: baselineWaste }),
    after_transfer: metrics({
      units_transferred: transferUnits,
      units_wasted: afterTransferWaste,
      revenue: transferRevenue,
      transfer_cost: plan.transfer?.transfer_cost ?? 0,
      waste_value_avoided: round(Math.min(baselineWasteValue, transferUnits * unitCost)),
    }),
    after_transfer_and_promotion: metrics({
      units_transferred: transferUnits,
      units_sold_after_promotion: promotionUnits,
      units_wasted: combinedWaste,
      revenue: round(transferRevenue + (plan.promotion?.expected_revenue ?? 0)),
      transfer_cost: plan.transfer?.transfer_cost ?? 0,
      discount_cost: plan.promotion?.discount_cost ?? 0,
      waste_value_avoided: round(Math.min(baselineWasteValue, (baselineWaste - combinedWaste) * unitCost)),
    }),
    data_origin: "SYNTHETIC",
  };
}

