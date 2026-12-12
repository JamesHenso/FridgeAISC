export type DataOrigin = "SYNTHETIC";
export type StorageType = "AMBIENT" | "CHILLED" | "FROZEN";
export type RiskLevel = "LOW" | "MEDIUM" | "HIGH" | "CRITICAL";
export type ProposalStatus =
  | "DRAFT"
  | "PENDING_APPROVAL"
  | "APPROVED"
  | "REJECTED"
  | "EXECUTED"
  | "OUTCOME_RECORDED";

export interface SyntheticRecord {
  data_origin: DataOrigin;
}

export interface Store extends SyntheticRecord {
  id: string;
  name: string;
  latitude: number;
  longitude: number;
  supported_storage: StorageType[];
}

export interface Product extends SyntheticRecord {
  sku: string;
  product_name: string;
  category: string;
  storage_type: StorageType;
  shelf_life_days: number;
}

export interface InventoryLot extends SyntheticRecord {
  lot_id: string;
  store_id: string;
  sku: string;
  product_name: string;
  category: string;
  quantity_on_hand: number;
  received_at: string;
  expiry_date: string;
  unit_cost: number;
  selling_price: number;
  storage_type: StorageType;
}

export interface SaleEvent extends SyntheticRecord {
  sale_id: string;
  store_id: string;
  sku: string;
  sold_at: string;
  quantity: number;
  unit_price: number;
}

export interface TransferCost extends SyntheticRecord {
  source_store_id: string;
  destination_store_id: string;
  distance_km: number;
  fixed_cost: number;
  cost_per_unit: number;
  estimated_hours: number;
}

export interface CustomerProfile extends SyntheticRecord {
  customer_id: string;
  display_name: string;
  preferred_categories: string[];
  store_affinity: string[];
}

export interface CustomerConsent extends SyntheticRecord {
  customer_id: string;
  marketing_allowed: boolean;
  channel: "PUSH" | "EMAIL";
  updated_at: string;
}

export interface CampaignOutcome extends SyntheticRecord {
  campaign_id: string;
  store_id: string;
  sku: string;
  discount_percentage: number;
  audience_size: number;
  conversions: number;
  units_sold: number;
}

export interface RiskFeatures {
  days_to_expiry: number;
  quantity_on_hand: number;
  average_daily_sales: number;
  expected_sales_until_expiry: number;
  expected_surplus: number;
  estimated_waste_value: number;
  waste_risk_score: number;
  risk_level: RiskLevel;
}

export interface RiskEvidence {
  inputs: {
    as_of: string;
    window_days: number;
    quantity_on_hand: number;
    units_sold_in_window: number;
    unit_cost: number;
    expiry_date: string;
  };
  formulas: Record<string, string>;
  intermediates: RiskFeatures;
  reason: string;
}

export interface RiskCase extends SyntheticRecord {
  id: string;
  lot_id: string;
  store_id: string;
  sku: string;
  product_name: string;
  category: string;
  detected_at: string;
  features: RiskFeatures;
  evidence: RiskEvidence;
}

export interface TransferProposal extends SyntheticRecord {
  id: string;
  risk_case_id: string;
  lot_id: string;
  sku: string;
  source_store_id: string;
  destination_store_id: string;
  quantity: number;
  source_expected_surplus: number;
  destination_expected_demand: number;
  distance_km: number;
  transfer_cost: number;
  days_to_expiry: number;
  storage_compatible: boolean;
  explanation: string;
  status: ProposalStatus;
}

export interface TransferDestination extends SyntheticRecord {
  source_store_id: string;
  destination_store_id: string;
  expected_demand: number;
  max_transfer_quantity: number;
  distance_km: number;
  estimated_hours: number;
  estimated_transfer_cost: number;
  storage_compatible: boolean;
  net_waste_value_after_cost: number;
}

export interface PromotionProposal extends SyntheticRecord {
  id: string;
  risk_case_id: string;
  lot_id: string;
  sku: string;
  store_id: string;
  quantity_to_promote: number;
  discount_percentage: number;
  expected_units_sold: number;
  expected_revenue: number;
  expected_margin: number;
  estimated_waste_avoided: number;
  discount_cost: number;
  explanation: string;
  status: ProposalStatus;
}

export interface PromotionPolicy {
  prevent_negative_margin: boolean;
}

export interface MarketingDraft extends SyntheticRecord {
  id: string;
  risk_case_id: string;
  channel: "PUSH" | "EMAIL";
  subject: string;
  body: string;
  audience_customer_ids: string[];
  provider: string;
  status: ProposalStatus;
}

export interface ActionPlan extends SyntheticRecord {
  id: string;
  risk_case_id: string;
  correlation_id: string;
  created_at: string;
  status: ProposalStatus;
  evidence: RiskEvidence;
  transfer: TransferProposal | null;
  promotion: PromotionProposal | null;
  marketing: MarketingDraft | null;
  tool_outputs: Record<string, unknown>;
  assumptions: string[];
  manager_edits: string | null;
}

export interface ApprovalRecord extends SyntheticRecord {
  id: string;
  proposal_id: string;
  from_status: ProposalStatus;
  to_status: ProposalStatus;
  actor_id: string;
  actor_role: "retail_manager" | "system";
  note: string | null;
  created_at: string;
}

export interface ScenarioMetrics {
  units_transferred: number;
  units_sold_after_promotion: number;
  units_wasted: number;
  revenue: number;
  transfer_cost: number;
  discount_cost: number;
  waste_value_avoided: number;
}

export interface OutcomeComparison extends SyntheticRecord {
  baseline: ScenarioMetrics;
  after_transfer: ScenarioMetrics;
  after_transfer_and_promotion: ScenarioMetrics;
}

export interface ActionOutcome extends SyntheticRecord {
  id: string;
  proposal_id: string;
  recorded_at: string;
  units_transferred: number;
  units_sold_after_promotion: number;
  units_wasted: number;
  revenue: number;
  transfer_cost: number;
  discount_cost: number;
  waste_value_avoided: number;
  manager_decision: "APPROVED" | "REJECTED";
  manager_edits: string | null;
  campaign_conversions: number;
  comparison: OutcomeComparison;
}

export interface SyntheticRetailDataset extends SyntheticRecord {
  seed: number;
  as_of: string;
  stores: Store[];
  products: Product[];
  inventory_lots: InventoryLot[];
  sales_history: SaleEvent[];
  transfer_costs: TransferCost[];
  customers: CustomerProfile[];
  customer_consents: CustomerConsent[];
  campaign_outcomes: CampaignOutcome[];
}

export interface RetailState {
  dataset: SyntheticRetailDataset;
  risk_cases: RiskCase[];
  action_plans: ActionPlan[];
  approval_records: ApprovalRecord[];
  outcomes: ActionOutcome[];
}
