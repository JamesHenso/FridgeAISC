import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { calculateLotFeatures, detectRiskCases } from "../src/retail/risk-engine.js";
import { generateSyntheticRetailData } from "../src/retail/synthetic.js";

const AS_OF = "2026-12-09T00:00:00.000Z";

describe("retail risk feature pipeline", () => {
  it("calculates the golden lot forecast and surplus from sixty days of sales", () => {
    const data = generateSyntheticRetailData(20261209, AS_OF);

    const features = calculateLotFeatures(data, "LOT_STORE_B_RICEBALL_TUNA", AS_OF);

    assert.deepEqual(features, {
      days_to_expiry: 2,
      quantity_on_hand: 5,
      average_daily_sales: 0.5,
      expected_sales_until_expiry: 1,
      expected_surplus: 4,
      estimated_waste_value: 4.8,
      waste_risk_score: 66.44,
      risk_level: "HIGH",
    });
  });

  it("uses only sales inside the sixty-day window", () => {
    const data = generateSyntheticRetailData(20261209, AS_OF);
    data.sales_history.push({
      sale_id: "SALE_TOO_OLD",
      store_id: "STORE_B",
      sku: "SKU_RICEBALL_TUNA",
      sold_at: "2026-10-01T00:00:00.000Z",
      quantity: 600,
      unit_price: 2.5,
      data_origin: "SYNTHETIC",
    });

    const features = calculateLotFeatures(data, "LOT_STORE_B_RICEBALL_TUNA", AS_OF);

    assert.equal(features.average_daily_sales, 0.5);
    assert.equal(features.expected_sales_until_expiry, 1);
  });

  it("normalizes exact-expiry features without negative days or sales", () => {
    const data = generateSyntheticRetailData(20261209, AS_OF);
    const lot = data.inventory_lots.find((item) => item.lot_id === "LOT_STORE_B_RICEBALL_TUNA")!;
    lot.expiry_date = AS_OF;

    const features = calculateLotFeatures(data, lot.lot_id, AS_OF);

    assert.equal(features.days_to_expiry, 0);
    assert.equal(features.expected_sales_until_expiry, 0);
    assert.equal(features.expected_surplus, 5);
    assert.ok(features.waste_risk_score >= 80);
    assert.equal(features.risk_level, "CRITICAL");
  });

  it("creates explainable risk evidence with inputs, formulas, intermediates, and reason", () => {
    const data = generateSyntheticRetailData(20261209, AS_OF);

    const golden = detectRiskCases(data, AS_OF)
      .find((riskCase) => riskCase.lot_id === "LOT_STORE_B_RICEBALL_TUNA");

    assert.ok(golden);
    assert.equal(golden.data_origin, "SYNTHETIC");
    assert.equal(golden.evidence.inputs.quantity_on_hand, 5);
    assert.equal(golden.evidence.inputs.units_sold_in_window, 30);
    assert.equal(golden.evidence.inputs.window_days, 60);
    assert.equal(golden.evidence.formulas.expected_surplus, "max(0, quantity_on_hand - expected_sales_until_expiry)");
    assert.deepEqual(golden.evidence.intermediates, golden.features);
    assert.match(golden.evidence.reason, /surplus 4/i);
    assert.match(golden.evidence.reason, /2 day/i);
  });

  it("does not flag a well-selling lot with no expected surplus", () => {
    const data = generateSyntheticRetailData(20261209, AS_OF);
    const lot = data.inventory_lots.find((item) => item.lot_id === "LOT_STORE_B_RICEBALL_TUNA")!;
    lot.quantity_on_hand = 1;

    const risks = detectRiskCases(data, AS_OF);

    assert.equal(risks.some((riskCase) => riskCase.lot_id === lot.lot_id), false);
  });
});
