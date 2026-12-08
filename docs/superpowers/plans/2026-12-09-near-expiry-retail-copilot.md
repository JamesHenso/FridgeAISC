# Near-Expiry Retail Copilot Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a deterministic, local near-expiry retail copilot vertical slice with adapter-ready state, explainable recommendations, mandatory manager approval, CLI/API access, and outcome reporting.

**Architecture:** A bounded `src/retail` module composes a seeded generator, repository-hidden state, deterministic engines and tools, a provider-backed coordinator, approval state machine, and one application service shared by CLI and REST. Express adds authentication and manager authorization; domain tests remain independent of Supabase and network.

**Tech Stack:** TypeScript ESM, Express, Node.js built-in test runner, existing `tsx`/`tsc`; no new dependencies.

**Spec:** `docs/superpowers/specs/2026-12-09-near-expiry-retail-copilot-design.md`

## Global Constraints

- Work only on local `feat/agent` based on `main`; do not push, merge, deploy, or modify `main`.
- Do not change household/OCR logic, dependencies, migrations, or Supabase live data.
- All generated records must identify `data_origin: "SYNTHETIC"`.
- No real LLM/API key/network in generator, engines, CLI, or retail tests.
- All transfer, promotion, and marketing execution is blocked until `APPROVED` and is simulation-only.
- Production code follows red-green-refactor; targeted retail tests must be observed failing before implementation.

## Review Focus

- Boundary date math at exact expiry must classify the lot expired and block transfer; covered in Task 2 tests.
- Floating-point forecast values must be normalized consistently so limits cannot be exceeded by rounding; covered in Task 3 tests.
- Empty transfer candidates must still allow a promotion-only plan; covered in Task 5 tests.
- Repeated approval/execution/outcome commands must not create illegal transitions or duplicate audits; covered in Task 4 tests.
- A role supplied anywhere except trusted authenticated user context must not authorize API writes; covered in Task 6 tests.

---

### Task 1: Domain contracts, repository, deterministic generator, and validation

**Files:**
- Create: `backend/src/retail/types.ts`
- Create: `backend/src/retail/repository.ts`
- Create: `backend/src/retail/synthetic.ts`
- Create: `backend/src/retail/validation.ts`
- Test: `backend/test/retail.synthetic.test.ts`

**Interfaces:**
- Produces: `generateSyntheticRetailData(seed: number, asOf: string): SyntheticRetailDataset`, `validateSyntheticDataset(dataset): void`, `RetailRepository`, and `InMemoryRetailRepository` snapshot/reset/persistence methods.
- Produces all domain contracts and proposal-state types used by later tasks.

- [ ] Write tests for identical seed output, required entity counts, golden source facts, explicit synthetic labels, clean snapshot isolation, and each required invalid-data case.
- [ ] Run `pnpm test:retail -- test/retail.synthetic.test.ts` and verify failures because retail modules do not exist.
- [ ] Implement focused contracts, seeded PRNG generator, validation, and repository-owned state/reset with no exported mutable arrays.
- [ ] Run the targeted file and then all current retail tests; expect pass.
- [ ] Commit domain foundation.

### Task 2: Feature pipeline and explainable risk detection

**Files:**
- Create: `backend/src/retail/risk-engine.ts`
- Test: `backend/test/retail.risk.test.ts`

**Interfaces:**
- Consumes: `SyntheticRetailDataset`, `InventoryLot`, `SaleEvent`, `RiskCase` from Task 1.
- Produces: `calculateLotFeatures(dataset, lotId, asOf): RiskFeatures`, `detectRiskCases(dataset, asOf): RiskCase[]`, and evidence with formula/input/intermediate/reason fields.

- [ ] Write tests for exact feature formula, risk level, evidence completeness, expired boundary behavior, and golden expected sales/surplus.
- [ ] Run the risk test and verify the expected missing-module failure.
- [ ] Implement normalized deterministic feature/risk calculations with no planner/LLM participation.
- [ ] Run targeted and all retail tests; expect pass.
- [ ] Commit risk pipeline.

### Task 3: Decision engines, consent-aware marketing provider, and tool interfaces

**Files:**
- Create: `backend/src/retail/decision-engines.ts`
- Create: `backend/src/retail/marketing.ts`
- Create: `backend/src/retail/tools.ts`
- Test: `backend/test/retail.decisions.test.ts`

**Interfaces:**
- Consumes: dataset/risk contracts and repository from Tasks 1–2.
- Produces: transfer destination/simulation, promotion simulation, audience selection, `MarketingProvider`, `DeterministicMarketingProvider`, `RetailTools`, and `DefaultRetailTools` implementing all twelve specified tool operations.

- [ ] Write tests for surplus/inventory/demand caps, expired/storage rejection, no-demand destination exclusion, non-negative-margin policy, consent exclusion, deterministic marketing, and transfer/promotion validation.
- [ ] Run decision tests and verify expected missing behavior.
- [ ] Implement deterministic transfer/promotion/audience/marketing engines and tool facade; keep all financial/demand calculations outside the coordinator.
- [ ] Run targeted and all retail tests; expect pass.
- [ ] Commit decision tools.

### Task 4: Approval state machine, audit trail, execution, and outcomes

**Files:**
- Create: `backend/src/retail/approval.ts`
- Create: `backend/src/retail/outcomes.ts`
- Test: `backend/test/retail.approval.test.ts`

**Interfaces:**
- Consumes: proposals/repository and deterministic simulations from Tasks 1–3.
- Produces: transition functions for submit/approve/reject/execute/record, editable pending marketing content, `buildOutcomeComparison(plan): OutcomeComparison`, and stored `ActionOutcome`.

- [ ] Write tests blocking DRAFT/PENDING/REJECTED, allowing only one approved execution, editing before approval, audit per state change, repeated-command rejection, and baseline/transfer/combined comparisons.
- [ ] Run approval tests and verify expected missing behavior.
- [ ] Implement explicit legal-transition table, app-scoped audit persistence, deterministic simulated execution, and outcome comparison.
- [ ] Run targeted and all retail tests; expect pass.
- [ ] Commit approval/outcome workflow.

### Task 5: Coordinator and shared application service

**Files:**
- Create: `backend/src/retail/coordinator.ts`
- Create: `backend/src/retail/application.ts`
- Test: `backend/test/retail.e2e.test.ts`

**Interfaces:**
- Consumes: repository/tools/provider/approval/outcome interfaces from Tasks 1–4.
- Produces: `RetailPlanner`, `DeterministicRetailPlanner`, `RetailAgentCoordinator.createActionPlan(riskCaseId)`, `RetailApplicationService`, and `createRetailApplication()`.

- [ ] Write golden and end-to-end tests asserting 5 source units, 1 forecast unit, transfer 3 to `STORE_A`, promotion 2, consent-only audience, `PENDING_APPROVAL`, blocked pre-approval execution, one successful execution, duplicate rejection, complete evidence/tool outputs/assumptions/correlation, and better combined outcome; include promotion-only behavior without destinations.
- [ ] Run end-to-end tests and verify expected missing behavior.
- [ ] Implement coordinator orchestration and app service without direct state mutation or invented calculations.
- [ ] Run targeted and all retail tests; expect pass.
- [ ] Commit vertical-slice application core.

### Task 6: Manager authorization and REST API

**Files:**
- Create: `backend/src/retail/authorization.ts`
- Create: `backend/src/controllers/retail.controller.ts`
- Create: `backend/src/routes/retail.routes.ts`
- Modify: `backend/src/middlewares/auth.ts`
- Modify: `backend/src/server.ts`
- Test: `backend/test/retail.authorization.test.ts`

**Interfaces:**
- Consumes: one app-scoped `RetailApplicationService` from Task 5 and authenticated `req.user`.
- Produces: `requireRetailManager` and authenticated manager endpoints for reset/risk/recommendation/evidence/decision/execution/outcomes.

- [ ] Write middleware tests with injected request/response/next contexts: manager allowed, absent/member role forbidden, body/header role unable to bypass.
- [ ] Run authorization tests and verify expected missing behavior.
- [ ] Extend authenticated context with trusted app-metadata role, add authorization middleware/controllers/routes, and mount one app-scoped router after `requireAuth` and `requireRetailManager`.
- [ ] Run authorization/all retail tests and TypeScript build; expect pass.
- [ ] Commit REST API.

### Task 7: CLI, reproducible artifact, documentation, and final verification

**Files:**
- Create: `backend/src/retail/cli.ts`
- Modify: `backend/package.json`
- Create: `docs/retail-agent-mvp.md`
- Generate: `artifacts/retail-agent-demo-report.md`

**Interfaces:**
- Consumes: `createRetailApplication()` from Task 5.
- Produces: `pnpm retail:demo` and reproducible Markdown audit/demo report.

- [ ] Add a CLI smoke expectation to the end-to-end test for the report model and required stage labels; verify it fails before CLI/report formatting exists.
- [ ] Implement direct-service CLI showing risk, evidence, transfer, promotion, marketing, pending status, blocked execution, approval, execution, duplicate block, outcome comparison, and report regeneration.
- [ ] Document architecture/contracts/tools/approval/golden run/adapters/limitations and update the generated report with branch, commit placeholder, changed files, commands, totals, evidence, outcomes, and blockers.
- [ ] Run `pnpm build`, `pnpm test:retail`, `pnpm retail:demo`, rerun `pnpm test` to confirm the pre-existing Node 20/Supabase failure signature, and inspect git diff/status for scope.
- [ ] Create final local commits, regenerate report with final commit metadata if needed, amend the documentation commit, verify a clean working tree, and do not push.

