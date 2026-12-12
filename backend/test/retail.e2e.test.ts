import { describe, it } from "node:test";
import assert from "node:assert/strict";
import { execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { createRetailApplication } from "../src/retail/application.js";
import { runRetailDemo } from "../src/retail/cli.js";
import { InMemoryRetailRepository } from "../src/retail/repository.js";
import { generateSyntheticRetailData } from "../src/retail/synthetic.js";

const AS_OF = "2026-12-09T00:00:00.000Z";

describe("golden near-expiry retail copilot scenario", () => {
  it("runs risk through recommendation, approval, one execution, and outcome recording", () => {
    const app = createRetailApplication({ seed: 20261209, as_of: AS_OF });
    const inventoryBefore = app.getSyntheticDataset().inventory_lots;

    const risks = app.runRiskDetection();
    const golden = risks.find((risk) => risk.lot_id === "LOT_STORE_B_RICEBALL_TUNA");
    assert.ok(golden);
    assert.equal(golden.features.quantity_on_hand, 5);
    assert.equal(golden.features.expected_sales_until_expiry, 1);

    const plan = app.generateRecommendation(golden.id);

    assert.equal(plan.transfer?.destination_store_id, "STORE_A");
    assert.equal(plan.transfer?.quantity, 3);
    assert.equal(plan.promotion?.quantity_to_promote, 2);
    assert.equal(plan.promotion?.expected_units_sold, 2);
    assert.ok(plan.marketing);
    assert.ok(plan.marketing.audience_customer_ids.length > 0);
    assert.equal(plan.status, "PENDING_APPROVAL");
    assert.equal(plan.transfer.status, "PENDING_APPROVAL");
    assert.equal(plan.promotion.status, "PENDING_APPROVAL");
    assert.equal(plan.marketing.status, "PENDING_APPROVAL");
    assert.equal(plan.data_origin, "SYNTHETIC");
    assert.match(plan.correlation_id, /^CORR_RISK_/);
    assert.ok(plan.assumptions.length > 0);
    assert.deepEqual(plan.evidence, golden.evidence);
    assert.ok(plan.tool_outputs.transfer_destinations);
    assert.ok(plan.tool_outputs.transfer_simulation);
    assert.ok(plan.tool_outputs.promotion_simulation);
    assert.ok(plan.tool_outputs.eligible_audience);
    assert.ok(plan.tool_outputs.marketing_draft);

    const data = app.getSyntheticDataset();
    for (const customerId of plan.marketing.audience_customer_ids) {
      assert.equal(data.customer_consents.find((consent) => consent.customer_id === customerId)?.marketing_allowed, true);
    }

    assert.throws(() => app.executeProposal(plan.id), /requires APPROVED/i);
    const approved = app.approveProposal(plan.id, "MANAGER_1", "[SYNTHETIC] Manager-approved copy");
    assert.equal(approved.status, "APPROVED");
    assert.equal(app.getProposalEvidence(plan.id).approval_audit.length, 2);

    const execution = app.executeProposal(plan.id);
    assert.equal(execution.plan.status, "EXECUTED");
    assert.throws(() => app.executeProposal(plan.id), /requires APPROVED|already executed/i);

    const outcome = app.recordOutcome(plan.id);
    assert.equal(outcome.comparison.baseline.units_wasted, 4);
    assert.equal(outcome.comparison.after_transfer.units_wasted, 1);
    assert.equal(outcome.comparison.after_transfer_and_promotion.units_wasted, 0);
    assert.ok(outcome.comparison.after_transfer_and_promotion.revenue > outcome.comparison.after_transfer.revenue);
    assert.deepEqual(app.getOutcomeReport(plan.id), outcome);
    assert.throws(
      () => app.generateRecommendation(golden.id),
      /already exists/i,
      "regenerating the deterministic plan ID must not bypass the single-execution gate",
    );
    assert.deepEqual(app.getSyntheticDataset().inventory_lots, inventoryBefore, "simulation must not mutate synthetic inventory");
  });

  it("renders every required CLI demo stage and a reproducible report", () => {
    const demo = runRetailDemo({ write_report: false });
    const output = demo.lines.join("\n");
    const repositoryRoot = fileURLToPath(new URL("../../", import.meta.url));
    const implementationCommit = execFileSync(
      "git",
      ["log", "-1", "--format=%h", "--", "backend", "docs/retail-agent-mvp.md"],
      { cwd: repositoryRoot, encoding: "utf8" },
    ).trim();

    for (const stage of [
      "Risk detected",
      "Evidence",
      "Transfer recommendation",
      "Promotion recommendation",
      "Marketing draft",
      "Approval status: PENDING_APPROVAL",
      "Execution blocked before approval",
      "Approved",
      "Executed",
      "Duplicate execution blocked",
      "Outcome comparison",
    ]) {
      assert.match(output, new RegExp(stage));
    }
    assert.match(demo.report, /Branch: `feat\/agent`/);
    assert.ok(demo.report.includes(`Generation commit: \`${implementationCommit}\``));
    assert.match(demo.report, /Golden scenario input/);
    assert.match(demo.report, /Approval evidence/);
    assert.match(demo.report, /Baseline vs action outcome/);
    assert.match(demo.report, /pnpm retail:demo/);
    assert.match(demo.report, /supabaseUrl is required/);
    assert.match(demo.report, /native WebSocket/);
    assert.doesNotMatch(demo.report, /`ackend\//, "Git porcelain leading space must not truncate the first path");
    assert.match(demo.report, /`backend\/package\.json`/);
  });

  it("builds a promotion-only plan when no destination has demand", () => {
    const data = generateSyntheticRetailData(20261209, AS_OF);
    for (const lot of data.inventory_lots) {
      if (lot.sku === "SKU_RICEBALL_TUNA" && lot.store_id !== "STORE_B") lot.quantity_on_hand = 100;
    }
    const repository = new InMemoryRetailRepository(data);
    const app = createRetailApplication({ repository, as_of: AS_OF });
    const golden = app.runRiskDetection()
      .find((risk) => risk.lot_id === "LOT_STORE_B_RICEBALL_TUNA")!;

    const plan = app.generateRecommendation(golden.id);

    assert.equal(plan.transfer, null);
    assert.ok(plan.promotion);
    assert.equal(plan.promotion.quantity_to_promote, 4);
    assert.equal(plan.status, "PENDING_APPROVAL");
  });

  it("reset reproduces data and clears all workflow records", () => {
    const app = createRetailApplication({ seed: 20261209, as_of: AS_OF });
    const initial = app.getSyntheticDataset();
    const risk = app.runRiskDetection()[0];
    app.generateRecommendation(risk.id);

    const reset = app.reset(20261209, AS_OF);

    assert.deepEqual(reset, initial);
    assert.deepEqual(app.listRiskCases(), []);
    assert.deepEqual(app.listActionPlans(), []);
  });
});
