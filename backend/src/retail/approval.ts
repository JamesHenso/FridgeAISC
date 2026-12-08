import { buildOutcomeComparison } from "./outcomes.js";
import type { RetailRepository } from "./repository.js";
import type {
  ActionOutcome,
  ActionPlan,
  ApprovalRecord,
  OutcomeComparison,
  ProposalStatus,
} from "./types.js";

type ExecutionResult = { plan: ActionPlan; comparison: OutcomeComparison };

export class ApprovalWorkflow {
  constructor(private readonly repository: RetailRepository) {}

  submit(planId: string, at: string): ActionPlan {
    return this.transition(planId, "DRAFT", "PENDING_APPROVAL", "system", "system", at, "Submitted for manager approval");
  }

  approve(planId: string, actorId: string, at: string, managerEdits?: string): ActionPlan {
    if (managerEdits !== undefined) this.editMarketing(planId, managerEdits);
    return this.transition(planId, "PENDING_APPROVAL", "APPROVED", actorId, "retail_manager", at, "Manager approved synthetic actions");
  }

  reject(planId: string, actorId: string, at: string, note = "Manager rejected proposal"): ActionPlan {
    return this.transition(planId, "PENDING_APPROVAL", "REJECTED", actorId, "retail_manager", at, note);
  }

  editMarketing(planId: string, body: string): ActionPlan {
    const plan = this.plan(planId);
    if (plan.status !== "PENDING_APPROVAL") {
      throw new Error(`Marketing edits require PENDING_APPROVAL; current status is ${plan.status}`);
    }
    if (!plan.marketing) throw new Error("Action plan has no marketing draft");
    if (!body.trim()) throw new Error("Marketing body cannot be empty");
    plan.marketing.body = body.trim();
    plan.manager_edits = body.trim();
    this.repository.saveActionPlan(plan);
    return plan;
  }

  execute(planId: string, at: string): ExecutionResult {
    const plan = this.plan(planId);
    if (plan.status !== "APPROVED") {
      throw new Error(`Execution requires APPROVED; current status is ${plan.status}`);
    }
    const executed = this.transition(planId, "APPROVED", "EXECUTED", "system", "system", at, "Synthetic actions executed in simulation only");
    return { plan: executed, comparison: buildOutcomeComparison(executed) };
  }

  record(planId: string, at: string): ActionOutcome {
    const plan = this.plan(planId);
    if (plan.status !== "EXECUTED") {
      throw new Error(`Outcome recording requires EXECUTED; current status is ${plan.status}`);
    }
    if (this.repository.getOutcomeByProposal(planId)) throw new Error("Outcome already recorded");
    const comparison = buildOutcomeComparison(plan);
    const combined = comparison.after_transfer_and_promotion;
    const outcome: ActionOutcome = {
      id: `OUTCOME_${plan.id}`,
      proposal_id: plan.id,
      recorded_at: new Date(Date.parse(at)).toISOString(),
      units_transferred: combined.units_transferred,
      units_sold_after_promotion: combined.units_sold_after_promotion,
      units_wasted: combined.units_wasted,
      revenue: combined.revenue,
      transfer_cost: combined.transfer_cost,
      discount_cost: combined.discount_cost,
      waste_value_avoided: combined.waste_value_avoided,
      manager_decision: "APPROVED",
      manager_edits: plan.manager_edits,
      campaign_conversions: Math.min(
        plan.marketing?.audience_customer_ids.length ?? 0,
        plan.promotion?.expected_units_sold ?? 0,
      ),
      comparison,
      data_origin: "SYNTHETIC",
    };
    this.repository.saveOutcome(outcome);
    this.transition(planId, "EXECUTED", "OUTCOME_RECORDED", "system", "system", at, "Synthetic outcome recorded");
    return outcome;
  }

  private transition(
    planId: string,
    expected: ProposalStatus,
    next: ProposalStatus,
    actorId: string,
    actorRole: "retail_manager" | "system",
    at: string,
    note: string,
  ): ActionPlan {
    const plan = this.plan(planId);
    if (plan.status !== expected) {
      throw new Error(`Transition to ${next} requires ${expected}; current status is ${plan.status}`);
    }
    const from = plan.status;
    plan.status = next;
    if (plan.transfer) plan.transfer.status = next;
    if (plan.promotion) plan.promotion.status = next;
    if (plan.marketing) plan.marketing.status = next;
    this.repository.saveActionPlan(plan);
    const sequence = this.repository.listApprovalRecords(planId).length + 1;
    const record: ApprovalRecord = {
      id: `AUDIT_${planId}_${sequence}`,
      proposal_id: planId,
      from_status: from,
      to_status: next,
      actor_id: actorId,
      actor_role: actorRole,
      note,
      created_at: new Date(Date.parse(at)).toISOString(),
      data_origin: "SYNTHETIC",
    };
    this.repository.appendApprovalRecord(record);
    return plan;
  }

  private plan(planId: string): ActionPlan {
    const plan = this.repository.getActionPlan(planId);
    if (!plan) throw new Error(`Unknown action plan: ${planId}`);
    return plan;
  }
}

