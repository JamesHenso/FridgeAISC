import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { ApprovalWorkflow } from "../src/retail/approval.js";
import {
  findTransferDestinations,
  selectEligibleAudience,
  simulatePromotion,
  simulateTransfer,
} from "../src/retail/decision-engines.js";
import { DeterministicMarketingProvider } from "../src/retail/marketing.js";
import { buildOutcomeComparison } from "../src/retail/outcomes.js";
import { InMemoryRetailRepository } from "../src/retail/repository.js";
import { detectRiskCases } from "../src/retail/risk-engine.js";
import { generateSyntheticRetailData } from "../src/retail/synthetic.js";
import type { ActionPlan } from "../src/retail/types.js";

const AS_OF = "2026-12-09T00:00:00.000Z";

function fixture() {
  const data = generateSyntheticRetailData(20261209, AS_OF);
  const repository = new InMemoryRetailRepository(data);
  const risks = detectRiskCases(data, AS_OF);
  repository.replaceRiskCases(risks);
  const risk = risks.find((item) => item.lot_id === "LOT_STORE_B_RICEBALL_TUNA")!;
  const destination = findTransferDestinations(data, risk, AS_OF)[0];
  const transfer = simulateTransfer(data, risk, destination, 3, AS_OF);
  const promotion = simulatePromotion(data, risk, 2, { prevent_negative_margin: true })!;
  const audience = selectEligibleAudience(data, risk.category, [risk.store_id, destination.destination_store_id]);
  const marketing = new DeterministicMarketingProvider().draft({
    risk_case: risk,
    promotion,
    audience_customer_ids: audience,
  });
  const plan: ActionPlan = {
    id: "PLAN_GOLDEN",
    risk_case_id: risk.id,
    correlation_id: "CORR_GOLDEN",
    created_at: AS_OF,
    status: "DRAFT",
    evidence: risk.evidence,
    transfer,
    promotion,
    marketing,
    tool_outputs: {},
    assumptions: ["Synthetic execution only"],
    manager_edits: null,
    data_origin: "SYNTHETIC",
  };
  repository.saveActionPlan(plan);
  return { repository, workflow: new ApprovalWorkflow(repository), plan };
}

describe("approval execution gate", () => {
  it("blocks execution from DRAFT and PENDING_APPROVAL", () => {
    const { workflow, plan } = fixture();
    assert.throws(() => workflow.execute(plan.id, AS_OF), /requires APPROVED/i);

    workflow.submit(plan.id, "2026-12-09T01:00:00.000Z");
    assert.throws(() => workflow.execute(plan.id, "2026-12-09T02:00:00.000Z"), /requires APPROVED/i);
  });

  it("blocks execution after rejection", () => {
    const { workflow, plan } = fixture();
    workflow.submit(plan.id, "2026-12-09T01:00:00.000Z");
    workflow.reject(plan.id, "MANAGER_1", "2026-12-09T02:00:00.000Z", "Use a different campaign");

    assert.throws(() => workflow.execute(plan.id, "2026-12-09T03:00:00.000Z"), /requires APPROVED/i);
  });

  it("allows one approved execution and rejects a duplicate", () => {
    const { workflow, plan } = fixture();
    workflow.submit(plan.id, "2026-12-09T01:00:00.000Z");
    workflow.approve(plan.id, "MANAGER_1", "2026-12-09T02:00:00.000Z");

    const executed = workflow.execute(plan.id, "2026-12-09T03:00:00.000Z");

    assert.equal(executed.plan.status, "EXECUTED");
    assert.equal(executed.plan.transfer?.status, "EXECUTED");
    assert.equal(executed.plan.promotion?.status, "EXECUTED");
    assert.equal(executed.plan.marketing?.status, "EXECUTED");
    assert.throws(() => workflow.execute(plan.id, "2026-12-09T04:00:00.000Z"), /requires APPROVED|already executed/i);
  });

  it("permits marketing edits while pending and preserves them for approval", () => {
    const { repository, workflow, plan } = fixture();
    workflow.submit(plan.id, "2026-12-09T01:00:00.000Z");

    const edited = workflow.editMarketing(plan.id, "[SYNTHETIC] Manager-edited body");
    workflow.approve(plan.id, "MANAGER_1", "2026-12-09T02:00:00.000Z");

    assert.equal(edited.marketing?.body, "[SYNTHETIC] Manager-edited body");
    assert.equal(repository.getActionPlan(plan.id)?.manager_edits, "[SYNTHETIC] Manager-edited body");
  });

  it("writes one audit record for every legal state change", () => {
    const { repository, workflow, plan } = fixture();
    workflow.submit(plan.id, "2026-12-09T01:00:00.000Z");
    workflow.approve(plan.id, "MANAGER_1", "2026-12-09T02:00:00.000Z");
    workflow.execute(plan.id, "2026-12-09T03:00:00.000Z");
    workflow.record(plan.id, "2026-12-09T04:00:00.000Z");

    assert.deepEqual(repository.listApprovalRecords(plan.id).map((record) =>
      `${record.from_status}->${record.to_status}`), [
      "DRAFT->PENDING_APPROVAL",
      "PENDING_APPROVAL->APPROVED",
      "APPROVED->EXECUTED",
      "EXECUTED->OUTCOME_RECORDED",
    ]);
    assert.equal(repository.getActionPlan(plan.id)?.status, "OUTCOME_RECORDED");
    assert.throws(() => workflow.record(plan.id, "2026-12-09T05:00:00.000Z"), /requires EXECUTED|already recorded/i);
  });
});

describe("outcome comparison", () => {
  it("compares baseline, transfer, and transfer plus promotion with decreasing waste", () => {
    const { plan } = fixture();

    const comparison = buildOutcomeComparison(plan);

    assert.deepEqual(comparison.baseline, {
      units_transferred: 0,
      units_sold_after_promotion: 0,
      units_wasted: 4,
      revenue: 0,
      transfer_cost: 0,
      discount_cost: 0,
      waste_value_avoided: 0,
    });
    assert.equal(comparison.after_transfer.units_transferred, 3);
    assert.equal(comparison.after_transfer.units_wasted, 1);
    assert.equal(comparison.after_transfer.revenue, 7.5);
    assert.equal(comparison.after_transfer.transfer_cost, 3.5);
    assert.equal(comparison.after_transfer_and_promotion.units_sold_after_promotion, 2);
    assert.equal(comparison.after_transfer_and_promotion.units_wasted, 0);
    assert.equal(comparison.after_transfer_and_promotion.revenue, 11.5);
    assert.equal(comparison.after_transfer_and_promotion.waste_value_avoided, 4.8);
  });

  it("records complete feedback only after execution", () => {
    const { repository, workflow, plan } = fixture();
    workflow.submit(plan.id, "2026-12-09T01:00:00.000Z");
    workflow.editMarketing(plan.id, "[SYNTHETIC] Approved edited body");
    workflow.approve(plan.id, "MANAGER_1", "2026-12-09T02:00:00.000Z");
    workflow.execute(plan.id, "2026-12-09T03:00:00.000Z");

    const outcome = workflow.record(plan.id, "2026-12-09T04:00:00.000Z");

    assert.equal(outcome.units_transferred, 3);
    assert.equal(outcome.units_sold_after_promotion, 2);
    assert.equal(outcome.units_wasted, 0);
    assert.equal(outcome.revenue, 11.5);
    assert.equal(outcome.transfer_cost, 3.5);
    assert.equal(outcome.discount_cost, 1);
    assert.equal(outcome.waste_value_avoided, 4.8);
    assert.equal(outcome.manager_decision, "APPROVED");
    assert.equal(outcome.manager_edits, "[SYNTHETIC] Approved edited body");
    assert.equal(outcome.campaign_conversions, 2);
    assert.deepEqual(repository.getOutcomeByProposal(plan.id), outcome);
  });
});
