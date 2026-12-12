import {
  findTransferDestinations as findDestinations,
  selectEligibleAudience as selectAudience,
  simulatePromotion as promotionSimulation,
  simulateTransfer as transferSimulation,
} from "./decision-engines.js";
import { ApprovalWorkflow } from "./approval.js";
import type { MarketingProvider } from "./marketing.js";
import type { RetailRepository } from "./repository.js";
import { detectRiskCases } from "./risk-engine.js";
import type {
  ActionOutcome,
  ActionPlan,
  MarketingDraft,
  OutcomeComparison,
  PromotionPolicy,
  PromotionProposal,
  RiskCase,
  RiskEvidence,
  TransferDestination,
  TransferProposal,
} from "./types.js";
import { validateMarketingDraft } from "./validation.js";

export interface RetailTools {
  getAtRiskLots(asOf: string): RiskCase[];
  getRiskEvidence(riskCaseId: string): RiskEvidence;
  findTransferDestinations(riskCaseId: string, asOf: string): TransferDestination[];
  simulateTransfer(riskCaseId: string, destinationStoreId: string, quantity: number, asOf: string): TransferProposal;
  simulatePromotion(riskCaseId: string, remainingQuantity: number, policy: PromotionPolicy): PromotionProposal | null;
  selectEligibleAudience(riskCaseId: string, storeIds: string[]): string[];
  draftMarketingContent(riskCaseId: string, promotion: PromotionProposal, audience: string[]): MarketingDraft;
  submitForApproval(planId: string, at: string): ActionPlan;
  approveProposal(planId: string, actorId: string, at: string, managerEdits?: string): ActionPlan;
  rejectProposal(planId: string, actorId: string, at: string, note?: string): ActionPlan;
  executeApprovedAction(planId: string, at: string): { plan: ActionPlan; comparison: OutcomeComparison };
  recordOutcome(planId: string, at: string): ActionOutcome;
}

export class DefaultRetailTools implements RetailTools {
  private readonly approvalWorkflow: ApprovalWorkflow;

  constructor(
    protected readonly repository: RetailRepository,
    private readonly marketingProvider: MarketingProvider,
  ) {
    this.approvalWorkflow = new ApprovalWorkflow(repository);
  }

  getAtRiskLots(asOf: string): RiskCase[] {
    const risks = detectRiskCases(this.repository.getDataset(), asOf);
    this.repository.replaceRiskCases(risks);
    return risks;
  }

  getRiskEvidence(riskCaseId: string): RiskEvidence {
    return this.risk(riskCaseId).evidence;
  }

  findTransferDestinations(riskCaseId: string, asOf: string): TransferDestination[] {
    return findDestinations(this.repository.getDataset(), this.risk(riskCaseId), asOf);
  }

  simulateTransfer(
    riskCaseId: string,
    destinationStoreId: string,
    quantity: number,
    asOf: string,
  ): TransferProposal {
    const destinations = this.findTransferDestinations(riskCaseId, asOf);
    const destination = destinations.find((item) => item.destination_store_id === destinationStoreId);
    if (!destination) throw new Error(`No valid transfer destination: ${destinationStoreId}`);
    return transferSimulation(this.repository.getDataset(), this.risk(riskCaseId), destination, quantity, asOf);
  }

  simulatePromotion(
    riskCaseId: string,
    remainingQuantity: number,
    policy: PromotionPolicy,
  ): PromotionProposal | null {
    return promotionSimulation(this.repository.getDataset(), this.risk(riskCaseId), remainingQuantity, policy);
  }

  selectEligibleAudience(riskCaseId: string, storeIds: string[]): string[] {
    return selectAudience(this.repository.getDataset(), this.risk(riskCaseId).category, storeIds);
  }

  draftMarketingContent(
    riskCaseId: string,
    promotion: PromotionProposal,
    audience: string[],
  ): MarketingDraft {
    const draft = this.marketingProvider.draft({
      risk_case: this.risk(riskCaseId),
      promotion,
      audience_customer_ids: audience,
    });
    validateMarketingDraft(draft, this.repository.getDataset());
    return draft;
  }

  submitForApproval(planId: string, at: string): ActionPlan {
    return this.approvalWorkflow.submit(planId, at);
  }

  approveProposal(planId: string, actorId: string, at: string, managerEdits?: string): ActionPlan {
    return this.approvalWorkflow.approve(planId, actorId, at, managerEdits);
  }

  rejectProposal(planId: string, actorId: string, at: string, note?: string): ActionPlan {
    return this.approvalWorkflow.reject(planId, actorId, at, note);
  }

  executeApprovedAction(planId: string, at: string): { plan: ActionPlan; comparison: OutcomeComparison } {
    return this.approvalWorkflow.execute(planId, at);
  }

  recordOutcome(planId: string, at: string): ActionOutcome {
    return this.approvalWorkflow.record(planId, at);
  }

  protected risk(riskCaseId: string): RiskCase {
    const riskCase = this.repository.getRiskCase(riskCaseId);
    if (!riskCase) throw new Error(`Unknown risk case: ${riskCaseId}`);
    return riskCase;
  }
}
