import { RetailAgentCoordinator, DeterministicRetailPlanner, type RetailPlanner } from "./coordinator.js";
import { DeterministicMarketingProvider, type MarketingProvider } from "./marketing.js";
import { InMemoryRetailRepository, type RetailRepository } from "./repository.js";
import { generateSyntheticRetailData } from "./synthetic.js";
import { DefaultRetailTools, type RetailTools } from "./tools.js";
import type {
  ActionOutcome,
  ActionPlan,
  ApprovalRecord,
  OutcomeComparison,
  RiskCase,
  SyntheticRetailDataset,
} from "./types.js";

const DEFAULT_SEED = 20261209;
const DEFAULT_AS_OF = "2026-12-09T00:00:00.000Z";

export interface RetailApplicationOptions {
  seed?: number;
  as_of?: string;
  repository?: RetailRepository;
  marketing_provider?: MarketingProvider;
  planner?: RetailPlanner;
}

export interface ProposalEvidenceView {
  plan_id: string;
  correlation_id: string;
  status: ActionPlan["status"];
  evidence: ActionPlan["evidence"];
  tool_outputs: ActionPlan["tool_outputs"];
  assumptions: string[];
  approval_audit: ApprovalRecord[];
}

export class RetailApplicationService {
  private asOf: string;

  constructor(
    private readonly repository: RetailRepository,
    private readonly tools: RetailTools,
    private readonly coordinator: RetailAgentCoordinator,
    asOf: string,
  ) {
    this.asOf = new Date(Date.parse(asOf)).toISOString();
  }

  reset(seed = DEFAULT_SEED, asOf = DEFAULT_AS_OF): SyntheticRetailDataset {
    const dataset = generateSyntheticRetailData(seed, asOf);
    this.repository.reset(dataset);
    this.asOf = dataset.as_of;
    return dataset;
  }

  getSyntheticDataset(): SyntheticRetailDataset {
    return this.repository.getDataset();
  }

  runRiskDetection(): RiskCase[] {
    return this.tools.getAtRiskLots(this.asOf);
  }

  listRiskCases(): RiskCase[] {
    return this.repository.listRiskCases();
  }

  generateRecommendation(riskCaseId: string): ActionPlan {
    return this.coordinator.createActionPlan(riskCaseId, this.asOf);
  }

  listActionPlans(): ActionPlan[] {
    return this.repository.listActionPlans();
  }

  getActionPlan(planId: string): ActionPlan {
    const plan = this.repository.getActionPlan(planId);
    if (!plan) throw new Error(`Unknown action plan: ${planId}`);
    return plan;
  }

  getProposalEvidence(planId: string): ProposalEvidenceView {
    const plan = this.getActionPlan(planId);
    return {
      plan_id: plan.id,
      correlation_id: plan.correlation_id,
      status: plan.status,
      evidence: plan.evidence,
      tool_outputs: plan.tool_outputs,
      assumptions: plan.assumptions,
      approval_audit: this.repository.listApprovalRecords(planId),
    };
  }

  approveProposal(planId: string, actorId: string, managerEdits?: string): ActionPlan {
    return this.tools.approveProposal(planId, actorId, this.asOf, managerEdits);
  }

  rejectProposal(planId: string, actorId: string, note?: string): ActionPlan {
    return this.tools.rejectProposal(planId, actorId, this.asOf, note);
  }

  executeProposal(planId: string): { plan: ActionPlan; comparison: OutcomeComparison } {
    return this.tools.executeApprovedAction(planId, this.asOf);
  }

  recordOutcome(planId: string): ActionOutcome {
    return this.tools.recordOutcome(planId, this.asOf);
  }

  getOutcomeReport(planId: string): ActionOutcome {
    const outcome = this.repository.getOutcomeByProposal(planId);
    if (!outcome) throw new Error(`No outcome report for action plan: ${planId}`);
    return outcome;
  }
}

export function createRetailApplication(options: RetailApplicationOptions = {}): RetailApplicationService {
  const asOf = options.as_of ?? DEFAULT_AS_OF;
  const repository = options.repository
    ?? new InMemoryRetailRepository(generateSyntheticRetailData(options.seed ?? DEFAULT_SEED, asOf));
  const provider = options.marketing_provider ?? new DeterministicMarketingProvider();
  const tools = new DefaultRetailTools(repository, provider);
  const coordinator = new RetailAgentCoordinator(
    repository,
    tools,
    options.planner ?? new DeterministicRetailPlanner(),
  );
  return new RetailApplicationService(repository, tools, coordinator, asOf);
}

