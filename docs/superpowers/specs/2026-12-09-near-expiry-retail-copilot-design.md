# Near-Expiry Retail Copilot Design

## Intent

Build a local, synthetic vertical slice that proves FridgeAISC can detect near-expiry retail inventory, recommend transfers and promotions, draft consent-aware marketing, require a manager approval, simulate execution, and compare outcomes. The slice must be deterministic, explainable, isolated from household/OCR behavior, and replaceable with real POS/WMS adapters later.

## Goals

- Generate a repeatable synthetic dataset with three stores, twenty food products, sixty days of sales, inventory lots, transfer costs, one hundred customers, consent/preferences/affinity, and campaign history.
- Run the golden tuna rice-ball scenario through the same engines and coordinator used by every other lot.
- Expose the workflow through one application service shared by a direct CLI and authenticated/authorized REST routes.
- Preserve evidence, tool outputs, assumptions, correlation IDs, proposal state, approval audit records, and simulated outcomes.
- Prove all business invariants with tests that require no Supabase credentials, tokens, network, or real LLM.

## Non-goals

- Cloud deployment, real POS/WMS integration, live Supabase writes, notification delivery, campaign publishing, or physical transfer execution.
- Changes to Android, household inventory, OCR, recipes, scans, or existing migrations.
- LangChain, queues, vector databases, or new persistence dependencies.

## Anti-goals

- Global mutable arrays or separate state implementations for CLI and REST.
- Risk, demand, financial, or outcome numbers invented by the agent/planner.
- Any transfer, promotion, or marketing action executing before `APPROVED`, or executing twice.
- Marketing audience members without active consent.

## Constraints

- Work remains on local branch `feat/agent`, based on `main`; no push, merge, or deploy.
- TypeScript, Express, Node's built-in test runner, and existing dependencies only.
- All generated entities and reports are explicitly labelled synthetic.
- Existing full test baseline fails on Node 20 while constructing the currently locked Supabase client; this is recorded as pre-existing and will not be addressed by changing dependencies or household/OCR code.

## Approaches Considered

### Selected: app-scoped in-memory repository

`RetailRepository` owns one `RetailState`; `InMemoryRetailRepository` supports explicit reset and atomic replacement. Deterministic domain engines consume repository snapshots and persist through repository methods. A single `RetailApplicationService` composes the repository, tools, coordinator, approval workflow, CLI, and API.

This is the smallest architecture that meets the local vertical-slice goal while preserving the adapter seam required for a future POS/WMS/database implementation.

### Rejected: JSON file persistence

This preserves state across restarts but introduces file locking, stale fixture cleanup, and environment-specific write behavior without proving more of the agent architecture.

### Rejected: local SQL database

This would model production persistence more closely, but adds dependency and migration work outside the MVP's purpose.

## Architecture

The retail module is a bounded context under `backend/src/retail`. Domain types and validation are dependency-free. A seeded generator produces an entire validated `SyntheticRetailDataset`, including the golden scenario as ordinary source data. `RetailRepository` hides mutable application state and exposes reset/snapshot/proposal/outcome operations.

Deterministic engines calculate features, risk, destination demand, transfer economics, promotion economics, eligible audiences, and outcome comparisons. Tool interfaces wrap those engines. `RetailAgentCoordinator` only orchestrates tool calls and records their outputs; its deterministic planner selects from tool-produced candidates and never computes business numbers itself. Marketing is produced through a `MarketingProvider` interface with a deterministic implementation.

`RetailApplicationService` is the composition root for reset, risk detection, recommendations, approval decisions, execution, outcomes, and report generation. The CLI constructs one app instance and calls it directly. Express constructs one app-scoped instance and exposes the same service behind `requireAuth` and `requireRetailManager`.

## State and Repository Contract

`RetailState` contains the synthetic dataset, risk cases, action plans, proposals, approval audit records, and outcomes. Callers receive snapshots rather than exported mutable collections. Reset replaces the entire state from a fixed seed and reference time.

The initial adapter is `InMemoryRetailRepository`. A future adapter can source stores/products/lots/sales from POS/WMS and persist proposals/outcomes in a database while retaining the same application and domain interfaces.

## Data Contracts

The module defines `Store`, `Product`, `InventoryLot`, `SaleEvent`, `TransferCost`, `CustomerProfile`, `CustomerConsent`, `CampaignOutcome`, `RiskCase`, `TransferProposal`, `PromotionProposal`, `MarketingDraft`, `ActionPlan`, `ApprovalRecord`, `ActionOutcome`, and `OutcomeComparison`.

Every synthetic entity carries `data_origin: "SYNTHETIC"`. Monetary amounts use number values in the demo's local currency units. Dates are ISO-8601 UTC strings. Proposal state follows the exact enum `DRAFT | PENDING_APPROVAL | APPROVED | REJECTED | EXECUTED | OUTCOME_RECORDED`.

Validation rejects negative quantity/price, expiry before receipt, unknown store/SKU references, invalid sale references, transfer quantities over source inventory/surplus/destination demand, expired transfers, incompatible storage, and marketing audiences without consent.

## Deterministic Generator and Golden Scenario

The generator uses an internal seeded PRNG and a caller-supplied reference date. Identical seed/reference date pairs produce deep-equal datasets. It generates three stores, twenty products, lots per store, sixty daily sale events per store/SKU, a directed transfer-cost matrix, one hundred customers with separate consent records, and historical campaigns.

The tuna rice-ball product and lot are input fixtures inside the generated dataset, not coordinator branches. At `STORE_B`, the lot has quantity five and two days to expiry; its sixty-day sales average makes expected sales equal one. `STORE_A` has destination demand/capacity of three. The engines therefore propose transferring three and promoting the remaining two.

## Feature and Risk Pipeline

For each lot:

- `days_to_expiry = max(0, ceil((expiry_date - as_of)/day))`
- `average_daily_sales = units sold in the 60-day window / 60`
- `expected_sales_until_expiry = min(quantity, average_daily_sales * days_to_expiry)`
- `expected_surplus = max(0, quantity - expected_sales_until_expiry)`
- `estimated_waste_value = expected_surplus * unit_cost`
- `waste_risk_score` is a deterministic 0–100 weighted score combining surplus ratio, expiry urgency, and waste value.
- `risk_level` maps score bands to `LOW`, `MEDIUM`, `HIGH`, or `CRITICAL`.

Each `RiskCase` stores all inputs, the formula text, intermediate values, and the reason it crossed the at-risk threshold.

## Tool and Coordinator Flow

The independent tools are `getAtRiskLots`, `getRiskEvidence`, `findTransferDestinations`, `simulateTransfer`, `simulatePromotion`, `selectEligibleAudience`, `draftMarketingContent`, `submitForApproval`, `approveProposal`, `rejectProposal`, `executeApprovedAction`, and `recordOutcome`.

The coordinator accepts a stored risk case, asks the tools for evidence and transfer candidates, lets `DeterministicRetailPlanner` select the best valid transfer, asks the promotion tool about only the residual surplus, selects consented customers, drafts content, and submits one action plan for approval. Its stored recommendation includes evidence, every tool output, explicit assumptions, status, `created_at`, and `correlation_id`.

## Transfer and Promotion Rules

A transfer candidate is capped by source expected surplus, source on-hand inventory, compatible destination capacity/demand, and expiry feasibility. Candidates are ranked by waste avoided net of transfer cost, then demand and distance. Expired lots yield no candidate.

Promotion simulation chooses the smallest configured discount expected to sell the residual units while keeping expected margin non-negative when policy requires it. It returns discount percentage, expected units, revenue, margin, waste avoided, and a plain-language explanation.

## Marketing

Audience selection filters by active consent, preferred product category, and source/destination store affinity. `MarketingProvider` receives only tool-produced proposal facts. `DeterministicMarketingProvider` produces stable copy for tests/demo. Draft content can be edited while pending approval, and edits are captured for the manager audit/outcome.

## Approval and Execution

Submission moves `DRAFT` to `PENDING_APPROVAL`. A manager can approve or reject, with an audit record for every transition. Marketing text may be edited before approval. Only `APPROVED` can move to `EXECUTED`; all three component actions share the gate. Execution is a deterministic simulation and never publishes, notifies, changes real inventory, or initiates a physical transfer. A second execution attempt fails. Recording an outcome moves `EXECUTED` to `OUTCOME_RECORDED` with another audit entry.

## Outcomes

The report compares:

- Baseline: expected source surplus becomes waste.
- Transfer: valid transferred units avoid source waste, with transfer cost.
- Transfer plus promotion: residual units sold at the simulated discount further reduce waste and add discounted revenue.

The stored outcome includes transferred/sold/wasted units, revenue, transfer cost, discount cost, waste value avoided, manager decision/edits, and deterministic campaign conversions.

## API and Authorization

Routes under `/retail` support reset, risk detection/listing, recommendation generation/evidence, approve/reject, execute, and outcome/report retrieval. The router applies existing `requireAuth` followed by `requireRetailManager`. Authentication enriches `req.user` with a role from trusted Supabase user app metadata; authorization accepts only `retail_manager`. Retail domain/API tests inject manager context and never import or call the Supabase client.

## CLI and Generated Report

`pnpm retail:demo` constructs the same application service used by REST, resets the fixed dataset, runs the golden case, prints evidence/recommendations/draft/status, proves pre-approval execution is blocked, approves, executes once, proves duplicate execution is blocked, records the outcome, and writes `artifacts/retail-agent-demo-report.md`. The command is the regeneration path for the artifact.

## Testing Strategy

Tests use real in-memory repository and engines. They assert deterministic equality and business invariants rather than internal call counts. Targeted files cover generator/validation/features, transfer/promotion/audience, approval transitions, manager authorization, golden scenario, end-to-end workflow, and outcome comparison. Build and CLI run separately. The pre-existing full-suite failure is rerun and documented without changing dependencies.

## Known Limitations

- State resets on process restart and is single-process only.
- Sales forecasts, promotion lift, conversions, and financial simulations are intentionally simple rules.
- Authorization assumes a trusted `app_metadata.role` claim provisioned outside this MVP.
- Execution is simulation only; real adapters need idempotency keys, transactions, retries, inventory reservations, privacy controls, and integration reconciliation.

