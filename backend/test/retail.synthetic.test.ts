import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { InMemoryRetailRepository } from "../src/retail/repository.js";
import { generateSyntheticRetailData } from "../src/retail/synthetic.js";
import {
  validateMarketingDraft,
  validateSyntheticDataset,
  validateTransferProposal,
} from "../src/retail/validation.js";
import type { MarketingDraft, TransferProposal } from "../src/retail/types.js";

const AS_OF = "2026-12-09T00:00:00.000Z";
const SEED = 20261209;

function dataset() {
  return generateSyntheticRetailData(SEED, AS_OF);
}

describe("synthetic retail data", () => {
  it("recreates the same complete dataset from the same seed and reference time", () => {
    const first = dataset();
    const second = dataset();

    assert.deepEqual(first, second);
    assert.equal(first.stores.length, 3);
    assert.equal(first.products.length, 20);
    assert.equal(first.inventory_lots.length, 60);
    assert.equal(first.sales_history.length, 60 * 3 * 20);
    assert.equal(first.transfer_costs.length, 6);
    assert.equal(first.customers.length, 100);
    assert.equal(first.customer_consents.length, 100);
    assert.ok(first.campaign_outcomes.length >= 5);
  });

  it("changes generated non-golden data when the seed changes", () => {
    const first = dataset();
    const second = generateSyntheticRetailData(SEED + 1, AS_OF);

    assert.notDeepEqual(first.customers, second.customers);
    assert.notDeepEqual(first.inventory_lots.filter((lot) => lot.sku !== "SKU_RICEBALL_TUNA"),
      second.inventory_lots.filter((lot) => lot.sku !== "SKU_RICEBALL_TUNA"));
  });

  it("contains the golden tuna rice-ball facts as ordinary synthetic inputs", () => {
    const data = dataset();
    const lot = data.inventory_lots.find((item) =>
      item.store_id === "STORE_B" && item.sku === "SKU_RICEBALL_TUNA");
    const sourceSales = data.sales_history
      .filter((sale) => sale.store_id === "STORE_B" && sale.sku === "SKU_RICEBALL_TUNA")
      .reduce((sum, sale) => sum + sale.quantity, 0);
    const destinationSales = data.sales_history
      .filter((sale) => sale.store_id === "STORE_A" && sale.sku === "SKU_RICEBALL_TUNA")
      .reduce((sum, sale) => sum + sale.quantity, 0);
    const destinationLot = data.inventory_lots.find((item) =>
      item.store_id === "STORE_A" && item.sku === "SKU_RICEBALL_TUNA");

    assert.equal(lot?.quantity_on_hand, 5);
    assert.equal(lot?.expiry_date, "2026-12-11T00:00:00.000Z");
    assert.equal(sourceSales, 30);
    assert.equal(destinationSales, 120);
    assert.equal(destinationLot?.quantity_on_hand, 1);
  });

  it("marks every generated record as synthetic", () => {
    const data = dataset();
    const collections = [
      data.stores,
      data.products,
      data.inventory_lots,
      data.sales_history,
      data.transfer_costs,
      data.customers,
      data.customer_consents,
      data.campaign_outcomes,
    ];

    for (const collection of collections) {
      assert.ok(collection.length > 0);
      assert.ok(collection.every((record) => record.data_origin === "SYNTHETIC"));
    }
    assert.equal(data.data_origin, "SYNTHETIC");
  });
});

describe("RetailRepository state boundary", () => {
  it("returns isolated snapshots and reset clears workflow state", () => {
    const original = dataset();
    const repository = new InMemoryRetailRepository(original);
    const leaked = repository.getDataset();
    leaked.inventory_lots[0].quantity_on_hand = 99_999;

    assert.notEqual(repository.getDataset().inventory_lots[0].quantity_on_hand, 99_999);
    repository.replaceRiskCases([{ id: "RISK_TEMP" } as never]);
    repository.reset(original);
    assert.deepEqual(repository.listRiskCases(), []);
    assert.deepEqual(repository.listActionPlans(), []);
    assert.deepEqual(repository.listApprovalRecords(), []);
    assert.deepEqual(repository.listOutcomes(), []);
  });
});

describe("retail data validation", () => {
  it("accepts the generated dataset", () => {
    assert.doesNotThrow(() => validateSyntheticDataset(dataset()));
  });

  it("rejects negative inventory quantity and prices", () => {
    const negativeQuantity = dataset();
    negativeQuantity.inventory_lots[0].quantity_on_hand = -1;
    assert.throws(() => validateSyntheticDataset(negativeQuantity), /quantity_on_hand.*negative/i);

    const negativeCost = dataset();
    negativeCost.inventory_lots[0].unit_cost = -0.01;
    assert.throws(() => validateSyntheticDataset(negativeCost), /unit_cost.*negative/i);

    const negativePrice = dataset();
    negativePrice.inventory_lots[0].selling_price = -0.01;
    assert.throws(() => validateSyntheticDataset(negativePrice), /selling_price.*negative/i);
  });

  it("rejects expiry before receipt", () => {
    const invalid = dataset();
    invalid.inventory_lots[0].expiry_date = "2026-01-01T00:00:00.000Z";

    assert.throws(() => validateSyntheticDataset(invalid), /expiry_date.*received_at/i);
  });

  it("rejects unknown store and SKU references from lots and sales", () => {
    const unknownStore = dataset();
    unknownStore.inventory_lots[0].store_id = "STORE_UNKNOWN";
    assert.throws(() => validateSyntheticDataset(unknownStore), /unknown store/i);

    const unknownSku = dataset();
    unknownSku.inventory_lots[0].sku = "SKU_UNKNOWN";
    assert.throws(() => validateSyntheticDataset(unknownSku), /unknown SKU/i);

    const invalidSale = dataset();
    invalidSale.sales_history[0].store_id = "STORE_UNKNOWN";
    assert.throws(() => validateSyntheticDataset(invalidSale), /sale event.*unknown store/i);
  });

  it("rejects transfers beyond inventory or surplus and transfers of expired lots", () => {
    const data = dataset();
    const base: TransferProposal = {
      id: "TRANSFER_TEST",
      risk_case_id: "RISK_TEST",
      lot_id: "LOT_STORE_B_RICEBALL_TUNA",
      sku: "SKU_RICEBALL_TUNA",
      source_store_id: "STORE_B",
      destination_store_id: "STORE_A",
      quantity: 3,
      source_expected_surplus: 4,
      destination_expected_demand: 3,
      distance_km: 4,
      transfer_cost: 3.5,
      days_to_expiry: 2,
      storage_compatible: true,
      explanation: "Synthetic test transfer",
      status: "DRAFT",
      data_origin: "SYNTHETIC",
    };

    assert.doesNotThrow(() => validateTransferProposal(base, data, AS_OF));
    assert.throws(() => validateTransferProposal({ ...base, quantity: 6 }, data, AS_OF), /inventory/i);
    assert.throws(() => validateTransferProposal({ ...base, quantity: 5 }, data, AS_OF), /surplus/i);
    assert.throws(() => validateTransferProposal({ ...base, quantity: 4 }, data, AS_OF), /destination demand/i);
    assert.throws(() => validateTransferProposal(base, data, "2026-12-11T00:00:00.000Z"), /expired/i);
  });

  it("rejects marketing audiences containing a customer without consent", () => {
    const data = dataset();
    const denied = data.customer_consents.find((consent) => !consent.marketing_allowed);
    assert.ok(denied);
    const draft: MarketingDraft = {
      id: "MARKETING_TEST",
      risk_case_id: "RISK_TEST",
      channel: "PUSH",
      subject: "Synthetic offer",
      body: "Synthetic campaign",
      audience_customer_ids: [denied.customer_id],
      status: "DRAFT",
      provider: "deterministic",
      data_origin: "SYNTHETIC",
    };

    assert.throws(() => validateMarketingDraft(draft, data), /consent/i);
  });
});
