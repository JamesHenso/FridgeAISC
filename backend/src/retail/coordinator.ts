import type { RetailRepository } from "./repository.js";
import type { RetailTools } from "./tools.js";
import type {
  ActionPlan,
  PromotionPolicy,
  RiskCase,
  TransferDestination,
} from "./types.js";

export interface RetailAllocation {
  destination_store_id: string | null;
  transfer_quantity: number;
  promotion_quantity: number;
  promotion_policy: PromotionPolicy;
  assumptions: string[];
}

export interface RetailPlanner {
  createAllocation(riskCase: RiskCase, destinations: TransferDestination[]): RetailAllocation;
}

export class DeterministicRetailPlanner implements RetailPlanner {
  createAllocation(riskCase: RiskCase, destinations: TransferDestination[]): RetailAllocation {
    const destination = destinations[0] ?? null;
    const transferQuantity = destination?.max_transfer_quantity ?? 0;
    return {
      destination_store_id: destination?.destination_store_id ?? null,
      transfer_quantity: transferQuantity,
      promotion_quantity: Math.max(0, riskCase.features.quantity_on_hand - transferQuantity),
      promotion_policy: { prevent_negative_margin: true },
      assumptions: [
        "All data and execution are synthetic.",
        "The highest-ranked valid destination is selected.",
        "Residual physical stock is offered to the deterministic promotion engine.",
        "Negative-margin promotions are prohibited.",
      ],
    };
  }
}

export class RetailAgentCoordinator {
  constructor(
    private readonly repository: RetailRepository,
    private readonly tools: RetailTools,
    private readonly planner: RetailPlanner,
  ) {}

  createActionPlan(riskCaseId: string, asOf: string): ActionPlan {
    const riskCase = this.repository.getRiskCase(riskCaseId);
    if (!riskCase) throw new Error(`Unknown risk case: ${riskCaseId}`);
    const planId = `PLAN_${riskCase.id}`;
    if (this.repository.getActionPlan(planId)) {
      throw new Error(`Action plan already exists for risk case: ${riskCaseId}`);
    }

    const evidence = this.tools.getRiskEvidence(riskCaseId);
    const destinations = this.tools.findTransferDestinations(riskCaseId, asOf);
    const allocation = this.planner.createAllocation(riskCase, destinations);
    const transfer = allocation.destination_store_id
      ? this.tools.simulateTransfer(
        riskCaseId,
        allocation.destination_store_id,
        allocation.transfer_quantity,
        asOf,
      )
      : null;
    const promotion = this.tools.simulatePromotion(
      riskCaseId,
      allocation.promotion_quantity,
      allocation.promotion_policy,
    );
    const audienceStores = [riskCase.store_id, ...(transfer ? [transfer.destination_store_id] : [])];
    const audience = promotion
      ? this.tools.selectEligibleAudience(riskCaseId, audienceStores)
      : [];
    const marketing = promotion && audience.length > 0
      ? this.tools.draftMarketingContent(riskCaseId, promotion, audience)
      : null;

    const plan: ActionPlan = {
      id: planId,
      risk_case_id: riskCase.id,
      correlation_id: `CORR_${riskCase.id}`,
      created_at: new Date(Date.parse(asOf)).toISOString(),
      status: "DRAFT",
      evidence,
      transfer,
      promotion,
      marketing,
      tool_outputs: {
        risk_evidence: evidence,
        transfer_destinations: destinations,
        selected_allocation: allocation,
        transfer_simulation: transfer,
        promotion_simulation: promotion,
        eligible_audience: audience,
        marketing_draft: marketing,
      },
      assumptions: allocation.assumptions,
      manager_edits: null,
      data_origin: "SYNTHETIC",
    };
    this.repository.saveActionPlan(plan);
    return this.tools.submitForApproval(plan.id, asOf);
  }
}
