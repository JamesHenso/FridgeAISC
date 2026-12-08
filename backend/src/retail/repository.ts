import type {
  ActionOutcome,
  ActionPlan,
  ApprovalRecord,
  RetailState,
  RiskCase,
  SyntheticRetailDataset,
} from "./types.js";

function clone<T>(value: T): T {
  return structuredClone(value);
}

export interface RetailRepository {
  reset(dataset: SyntheticRetailDataset): void;
  getDataset(): SyntheticRetailDataset;
  replaceRiskCases(riskCases: RiskCase[]): void;
  listRiskCases(): RiskCase[];
  getRiskCase(id: string): RiskCase | undefined;
  saveActionPlan(plan: ActionPlan): void;
  listActionPlans(): ActionPlan[];
  getActionPlan(id: string): ActionPlan | undefined;
  appendApprovalRecord(record: ApprovalRecord): void;
  listApprovalRecords(proposalId?: string): ApprovalRecord[];
  saveOutcome(outcome: ActionOutcome): void;
  listOutcomes(): ActionOutcome[];
  getOutcomeByProposal(proposalId: string): ActionOutcome | undefined;
}

export class InMemoryRetailRepository implements RetailRepository {
  private state: RetailState;

  constructor(dataset: SyntheticRetailDataset) {
    this.state = this.freshState(dataset);
  }

  reset(dataset: SyntheticRetailDataset): void {
    this.state = this.freshState(dataset);
  }

  getDataset(): SyntheticRetailDataset {
    return clone(this.state.dataset);
  }

  replaceRiskCases(riskCases: RiskCase[]): void {
    this.state.risk_cases = clone(riskCases);
  }

  listRiskCases(): RiskCase[] {
    return clone(this.state.risk_cases);
  }

  getRiskCase(id: string): RiskCase | undefined {
    const riskCase = this.state.risk_cases.find((item) => item.id === id);
    return riskCase ? clone(riskCase) : undefined;
  }

  saveActionPlan(plan: ActionPlan): void {
    const index = this.state.action_plans.findIndex((item) => item.id === plan.id);
    if (index >= 0) this.state.action_plans[index] = clone(plan);
    else this.state.action_plans.push(clone(plan));
  }

  listActionPlans(): ActionPlan[] {
    return clone(this.state.action_plans);
  }

  getActionPlan(id: string): ActionPlan | undefined {
    const plan = this.state.action_plans.find((item) => item.id === id);
    return plan ? clone(plan) : undefined;
  }

  appendApprovalRecord(record: ApprovalRecord): void {
    this.state.approval_records.push(clone(record));
  }

  listApprovalRecords(proposalId?: string): ApprovalRecord[] {
    const records = proposalId
      ? this.state.approval_records.filter((item) => item.proposal_id === proposalId)
      : this.state.approval_records;
    return clone(records);
  }

  saveOutcome(outcome: ActionOutcome): void {
    const existing = this.state.outcomes.find((item) => item.proposal_id === outcome.proposal_id);
    if (existing) throw new Error(`Outcome already exists for proposal ${outcome.proposal_id}`);
    this.state.outcomes.push(clone(outcome));
  }

  listOutcomes(): ActionOutcome[] {
    return clone(this.state.outcomes);
  }

  getOutcomeByProposal(proposalId: string): ActionOutcome | undefined {
    const outcome = this.state.outcomes.find((item) => item.proposal_id === proposalId);
    return outcome ? clone(outcome) : undefined;
  }

  private freshState(dataset: SyntheticRetailDataset): RetailState {
    return {
      dataset: clone(dataset),
      risk_cases: [],
      action_plans: [],
      approval_records: [],
      outcomes: [],
    };
  }
}

