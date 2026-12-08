import { describe, it } from "node:test";
import assert from "node:assert/strict";
import {
  findTransferDestinations,
  selectEligibleAudience,
  simulatePromotion,
  simulateTransfer,
} from "../src/retail/decision-engines.js";
import { DeterministicMarketingProvider } from "../src/retail/marketing.js";
import { InMemoryRetailRepository } from "../src/retail/repository.js";
import { detectRiskCases } from "../src/retail/risk-engine.js";
import { generateSyntheticRetailData } from "../src/retail/synthetic.js";
import { DefaultRetailTools } from "../src/retail/tools.js";
import { validateMarketingDraft, validateTransferProposal } from "../src/retail/validation.js";

const AS_OF = "2026-12-09T00:00:00.000Z";

function scenario() {
  const data = generateSyntheticRetailData(20261209, AS_OF);
  const risk = detectRiskCases(data, AS_OF)
    .find((item) => item.lot_id === "LOT_STORE_B_RICEBALL_TUNA")!;
  return { data, risk };
}

describe("transfer decision engine", () => {
  it("caps the golden destination by surplus, inventory, and destination demand", () => {
    const { data, risk } = scenario();

    const candidates = findTransferDestinations(data, risk, AS_OF);

    assert.deepEqual(candidates.map((candidate) => ({
      store: candidate.destination_store_id,
      demand: candidate.expected_demand,
      quantity: candidate.max_transfer_quantity,
    })), [{ store: "STORE_A", demand: 3, quantity: 3 }]);

    const cappedRisk = structuredClone(risk);
    cappedRisk.features.expected_surplus = 2;
    assert.equal(findTransferDestinations(data, cappedRisk, AS_OF)[0].max_transfer_quantity, 2);
  });

  it("excludes expired, storage-incompatible, and no-demand destinations", () => {
    const { data, risk } = scenario();
    assert.deepEqual(findTransferDestinations(data, risk, "2026-12-11T00:00:00.000Z"), []);

    const incompatible = structuredClone(data);
    incompatible.stores.find((store) => store.id === "STORE_A")!.supported_storage = ["AMBIENT"];
    assert.deepEqual(findTransferDestinations(incompatible, risk, AS_OF), []);

    const noDemand = structuredClone(data);
    noDemand.inventory_lots.find((lot) => lot.store_id === "STORE_A" && lot.sku === risk.sku)!.quantity_on_hand = 10;
    assert.deepEqual(findTransferDestinations(noDemand, risk, AS_OF), []);
  });

  it("simulates and validates the golden three-unit transfer", () => {
    const { data, risk } = scenario();
    const destination = findTransferDestinations(data, risk, AS_OF)[0];

    const proposal = simulateTransfer(data, risk, destination, 3, AS_OF);

    assert.equal(proposal.quantity, 3);
    assert.equal(proposal.destination_store_id, "STORE_A");
    assert.equal(proposal.transfer_cost, 3.5);
    assert.equal(proposal.status, "DRAFT");
    assert.doesNotThrow(() => validateTransferProposal(proposal, data, AS_OF));
    assert.throws(() => simulateTransfer(data, risk, destination, 4, AS_OF), /maximum transfer/i);
  });
});

describe("promotion and marketing decisions", () => {
  it("selects the smallest discount that sells the two residual units with positive margin", () => {
    const { data, risk } = scenario();

    const proposal = simulatePromotion(data, risk, 2, { prevent_negative_margin: true });

    assert.ok(proposal);
    assert.equal(proposal.quantity_to_promote, 2);
    assert.equal(proposal.discount_percentage, 20);
    assert.equal(proposal.expected_units_sold, 2);
    assert.equal(proposal.expected_revenue, 4);
    assert.equal(proposal.expected_margin, 1.6);
    assert.equal(proposal.estimated_waste_avoided, 2.4);
    assert.ok(proposal.expected_margin >= 0);
  });

  it("does not propose a negative-margin promotion when policy prevents it", () => {
    const { data, risk } = scenario();
    const lot = data.inventory_lots.find((item) => item.lot_id === risk.lot_id)!;
    lot.unit_cost = lot.selling_price;

    assert.equal(simulatePromotion(data, risk, 2, { prevent_negative_margin: true }), null);
  });

  it("selects only consented customers with matching preferences and store affinity", () => {
    const { data, risk } = scenario();

    const audience = selectEligibleAudience(data, risk.category, [risk.store_id, "STORE_A"]);

    assert.ok(audience.length > 0);
    for (const customerId of audience) {
      const customer = data.customers.find((item) => item.customer_id === customerId)!;
      const consent = data.customer_consents.find((item) => item.customer_id === customerId)!;
      assert.equal(consent.marketing_allowed, true);
      assert.ok(customer.preferred_categories.includes(risk.category));
      assert.ok(customer.store_affinity.some((storeId) => [risk.store_id, "STORE_A"].includes(storeId)));
    }
  });

  it("drafts deterministic marketing through a provider and validates consent", () => {
    const { data, risk } = scenario();
    const promotion = simulatePromotion(data, risk, 2, { prevent_negative_margin: true })!;
    const audience = selectEligibleAudience(data, risk.category, [risk.store_id, "STORE_A"]);
    const provider = new DeterministicMarketingProvider();
    const input = { risk_case: risk, promotion, audience_customer_ids: audience };

    const first = provider.draft(input);
    const second = provider.draft(input);

    assert.deepEqual(first, second);
    assert.equal(first.status, "DRAFT");
    assert.equal(first.provider, "deterministic-v1");
    assert.match(first.body, /20%/);
    assert.doesNotThrow(() => validateMarketingDraft(first, data));
  });
});

describe("independent retail tool facade", () => {
  it("persists risk detection and exposes decision outputs without coordinator math", () => {
    const { data } = scenario();
    const repository = new InMemoryRetailRepository(data);
    const tools = new DefaultRetailTools(repository, new DeterministicMarketingProvider());

    const risks = tools.getAtRiskLots(AS_OF);
    const golden = risks.find((risk) => risk.lot_id === "LOT_STORE_B_RICEBALL_TUNA")!;
    const destination = tools.findTransferDestinations(golden.id, AS_OF)[0];
    const transfer = tools.simulateTransfer(golden.id, destination.destination_store_id, 3, AS_OF);
    const promotion = tools.simulatePromotion(golden.id, 2, { prevent_negative_margin: true })!;
    const audience = tools.selectEligibleAudience(golden.id, [golden.store_id, destination.destination_store_id]);
    const marketing = tools.draftMarketingContent(golden.id, promotion, audience);

    assert.deepEqual(tools.getRiskEvidence(golden.id), golden.evidence);
    assert.equal(transfer.quantity, 3);
    assert.equal(promotion.expected_units_sold, 2);
    assert.ok(audience.length > 0);
    assert.equal(marketing.status, "DRAFT");
  });
});
