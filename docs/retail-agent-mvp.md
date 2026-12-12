# Near-Expiry Retail Copilot MVP

## Problem statement

Retailers need an explainable way to identify food likely to expire before sale, move viable stock to stores with demand, promote the remainder, and retain manager control over every simulated write action. This MVP is a local vertical slice using only synthetic data. It never connects to a real POS/WMS, writes Supabase, publishes marketing, notifies users, or performs a physical transfer.

## Assumptions

- The demo clock is fixed at `2026-12-09T00:00:00.000Z` and default seed is `20261209`.
- Sixty days of synthetic sales are sufficient for the simple average forecast.
- Prices/costs are demo currency units and financial output is illustrative.
- `app_metadata.role = "retail_manager"` is provisioned by a trusted identity administrator outside this MVP.
- Execution means deterministic simulation only; source inventory is never mutated.

## Architecture

The bounded context lives in `backend/src/retail`.

1. `synthetic.ts` creates one validated, fixed-seed dataset.
2. `repository.ts` hides app-scoped state behind `RetailRepository`; no mutable arrays are exported.
3. `risk-engine.ts` calculates deterministic features and evidence.
4. `decision-engines.ts` calculates destinations, transfer caps, promotion economics, and consent-aware audiences.
5. `marketing.ts` exposes `MarketingProvider`; tests/demo use `DeterministicMarketingProvider`.
6. `tools.ts` exposes the twelve agent tools and delegates approval/outcomes to deterministic services.
7. `coordinator.ts` orchestrates tools through `RetailPlanner`; it does not calculate forecasts, margin, transfer economics, or outcomes.
8. `application.ts` is the shared composition root for the CLI and REST API.
9. `approval.ts` enforces the state machine and writes an audit record for every transition.
10. `outcomes.ts` compares baseline, transfer, and transfer-plus-promotion scenarios.

All generated entities carry `data_origin: "SYNTHETIC"`. `InMemoryRetailRepository.reset()` atomically replaces dataset and workflow state.

## Data contracts

`types.ts` defines `Store`, `Product`, `InventoryLot`, `SaleEvent`, `TransferCost`, `CustomerProfile`, `CustomerConsent`, `RiskCase`, `TransferProposal`, `PromotionProposal`, `MarketingDraft`, `ApprovalRecord`, `ActionOutcome`, `ActionPlan`, and supporting feature/report contracts.

Validation rejects negative quantity/price, expiry before receipt, unknown store/SKU references, invalid sale references, excessive/expired/incompatible transfers, and non-consented marketing audiences.

## Feature pipeline

- `days_to_expiry = max(0, ceil(expiry - as_of))`
- `average_daily_sales = units sold in 60 days / 60`
- `expected_sales_until_expiry = min(stock, average_daily_sales × days_to_expiry)`
- `expected_surplus = max(0, stock - expected_sales_until_expiry)`
- `estimated_waste_value = expected_surplus × unit_cost`
- `waste_risk_score` combines surplus ratio (50%), expiry urgency (35%), and value severity (15%).

Each risk case stores inputs, formula strings, intermediate results, and a human-readable reason.

## Agent tools

The tool interface exposes `getAtRiskLots`, `getRiskEvidence`, `findTransferDestinations`, `simulateTransfer`, `simulatePromotion`, `selectEligibleAudience`, `draftMarketingContent`, `submitForApproval`, `approveProposal`, `rejectProposal`, `executeApprovedAction`, and `recordOutcome`.

`DeterministicRetailPlanner` picks the highest-ranked valid destination and passes residual physical stock to the promotion engine. Every numeric recommendation is copied from risk/tool/planner output and stored under `tool_outputs` with assumptions and a correlation ID.

## Approval flow

```text
DRAFT -> PENDING_APPROVAL -> APPROVED | REJECTED -> EXECUTED -> OUTCOME_RECORDED
```

Only `APPROVED` can execute. DRAFT, pending, rejected, already executed, and already recorded transitions fail. Transfer, promotion, and marketing statuses move together. Marketing copy can be edited while pending and is stored in manager edits. Execution never mutates synthetic inventory.

## Golden scenario

The generator creates five tuna rice balls at `STORE_B` with two days remaining. Sixty-day history forecasts one natural sale. `STORE_A` has enough demand to receive three units. The pipeline recommends:

- Transfer three units from `STORE_B` to `STORE_A`.
- Promote the two physical units left at `STORE_B` with a 20% discount and positive expected margin.
- Target only customers with matching category/store affinity and active marketing consent.
- Create deterministic synthetic copy and submit the plan as `PENDING_APPROVAL`.

The outcome report models expected waste as 4 units at baseline, 1 after transfer, and 0 after transfer plus promotion.

## REST API

Every `/retail` route runs through `requireAuth` and `requireRetailManager`:

- `POST /retail/reset`
- `POST /retail/risks/run`
- `GET /retail/risks`
- `POST /retail/risks/:riskCaseId/recommendation`
- `GET /retail/proposals/:planId/evidence`
- `POST /retail/proposals/:planId/approve`
- `POST /retail/proposals/:planId/reject`
- `POST /retail/proposals/:planId/execute`
- `POST /retail/proposals/:planId/outcome`
- `GET /retail/proposals/:planId/outcome`

The role comes only from trusted authenticated user app metadata, never request body or headers. Retail domain tests inject manager context and do not import Supabase.

## How to run

From `backend`:

```bash
pnpm build
pnpm test:retail
pnpm retail:demo
```

The demo regenerates `artifacts/retail-agent-demo-report.md` and prints the risk, evidence, recommendations, pending state, blocked pre-approval execution, approval, execution, duplicate block, and outcome comparison.

## Test evidence

The isolated retail suite contains 38 passing tests covering deterministic generation, validation, features, risk, transfer limits/expiry/demand/storage, promotion margin, consent, deterministic copy, approval gates, single execution, audit trail, golden end-to-end behavior, manager authorization, reset, CLI stages, and outcome comparison. TypeScript build passes.

The repository's pre-existing full backend suite fails during Supabase client initialization: without local Supabase env it raises `supabaseUrl is required`; with dummy local env on Node 20 it reaches the locked client's native WebSocket/Node 22 requirement. Both signatures were reproduced before the retail implementation and are not caused by/imported into retail tests. Dependencies and household/OCR paths were intentionally left unchanged.

## Known limitations

- In-memory, single-process state is lost on restart.
- Forecasts, elasticity, conversions, costs, and outcomes are simple deterministic rules.
- API integration tests do not use real tokens or network; production auth provisioning must be acceptance-tested separately.
- No delivery/publish/notification/physical transfer occurs.

## Replacing synthetic adapters

Implement `RetailRepository` with a durable database for workflow state and adapters that map POS sales/inventory plus WMS lots/transfers into the existing contracts. Keep risk/decision/coordinator/application interfaces unchanged. A production adapter must add transactions, inventory reservation, idempotency keys, retry/reconciliation, privacy/consent governance, currency precision, observability, and operational error handling before enabling any write integration.
