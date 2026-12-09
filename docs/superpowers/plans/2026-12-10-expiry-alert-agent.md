# Expiry Alert Agent Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a deterministic Python agent that reads the generated retail dataset, detects actionable expiry conditions, and creates staff label tasks without changing source inventory.

**Architecture:** A read-only source adapter validates CSV joins and policy configuration. Two injected rule-based tools produce structured alerts and label tasks; a thin coordinator only sequences their outputs. A separate deterministic writer and CLI publish the result.

**Tech Stack:** Python 3.11+, standard library, dataclasses, protocols, CSV, JSON, `unittest`.

**Spec:** `docs/superpowers/specs/2026-12-10-expiry-alert-agent-design.md`

## Global Constraints

- Work only inside the standalone `retail-ai` package and its documentation; do not modify `backend/`.
- Do not call an LLM, network service, Supabase, or API key.
- Do not choose discounts, produce marketing content, notify users, print labels, or mutate inventory.
- Treat the generated retail files as read-only source data.
- Keep classification deterministic and derived only from `expiry_date`, manifest `as_of`, lot status, quantity, and versioned policy.
- Every derived row must say `data_origin=SYNTHETIC`.
- Use tests first for every production behavior.

## Review Focus

- A lot exactly 3 days from expiry must alert, while one exactly 4 days away must not.
- A missing expiry must remain blank and must not accidentally enter date arithmetic.
- Both `status=DEPLETED` and `quantity_on_hand=0` must suppress actions.
- Invalid foreign keys or malformed source values must fail before any output directory is published.
- Reruns must replace the full alert output without changing hashes of source files.

---

### Task 1: Alert contracts, policy, and read-only source adapter

**Files:**
- Create: `retail-ai/config/expiry_policy.json`
- Create: `retail-ai/src/retail_ai/alert_models.py`
- Create: `retail-ai/src/retail_ai/alert_policy.py`
- Create: `retail-ai/src/retail_ai/alert_reader.py`
- Test: `retail-ai/tests/test_alert_inputs.py`

**Interfaces:**
- Produces `load_expiry_policy(path: str | Path) -> ExpiryPolicy`.
- Produces `read_alert_source(input_dir: str | Path) -> AlertSourceDataset`.
- Produces dataclasses `ExpiryPolicy`, `AlertSourceDataset`, `ExpiryAlert`, `LabelTask`, and `ExpiryAgentResult` for later tasks.

- [ ] Write failing tests that load the real generated dataset and assert 230 products, 600 lots, the manifest `as_of`, source hashes, and no source writes.
- [ ] Write failing tests that reject an unknown product reference, duplicate lot ID, negative or non-integer quantity, malformed date, unsupported status, and missing required CSV columns.
- [ ] Write failing tests that accept a blank expiry date and load the versioned 3-day policy, while rejecting non-positive thresholds, missing alert mappings, or unsupported label mappings.
- [ ] Run `PYTHONPATH=retail-ai/src python3 -m unittest retail-ai/tests/test_alert_inputs.py -v` and confirm failure because alert input modules do not exist.
- [ ] Implement only the dataclasses, policy validation, CSV parsing, cross-table validation, and SHA-256 capture required by the tests; open all source files read-only.
- [ ] Run the task test and the complete retail test suite; confirm all pass.
- [ ] Commit with message `feat: add expiry alert input contracts`.

### Task 2: Detection and label tool interfaces

**Files:**
- Create: `retail-ai/src/retail_ai/alert_tools.py`
- Test: `retail-ai/tests/test_alert_tools.py`

**Interfaces:**
- Consumes `AlertSourceDataset` and `ExpiryPolicy` from Task 1.
- Produces protocols `ExpiryDetectionTool.detect(source, policy) -> list[ExpiryAlert]` and `LabelTaskTool.create_tasks(alerts, policy) -> list[LabelTask]`.
- Produces `RuleBasedExpiryDetectionTool` and `RuleBasedLabelTaskTool`.

- [ ] Write a failing boundary fixture covering missing expiry, expired yesterday, expires today, 1 day, 3 days, 4 days, a depleted near-expiry lot, and an active zero-quantity lot.
- [ ] Assert the detector emits exactly `MISSING_EXPIRY`, `EXPIRED`, `EXPIRES_TODAY`, and the two `NEAR_EXPIRY` alerts, with correct days, product fields, severity, action, deterministic IDs, `OPEN` status, and calculation evidence.
- [ ] Assert depleted and zero-quantity lots produce no alert, and that source objects remain equal to a deep copy after tool execution.
- [ ] Assert the label tool emits tasks only for today/1-day/3-day alerts, copies the full actionable quantity, uses `INVENTORY_STAFF`, renders deterministic label text, and starts at `PENDING`.
- [ ] Run `PYTHONPATH=retail-ai/src python3 -m unittest retail-ai/tests/test_alert_tools.py -v` and confirm failure because tool implementations do not exist.
- [ ] Implement the protocols and minimum rule-based tools; sort outputs by lot ID and derive IDs from stable source values rather than random UUIDs.
- [ ] Run the task test and complete retail test suite; confirm all pass.
- [ ] Commit with message `feat: add expiry detection tools`.

### Task 3: Coordinator, deterministic writer, and CLI

**Files:**
- Create: `retail-ai/src/retail_ai/alert_agent.py`
- Create: `retail-ai/src/retail_ai/alert_writer.py`
- Modify: `retail-ai/src/retail_ai/cli.py`
- Test: `retail-ai/tests/test_alert_agent.py`
- Test: `retail-ai/tests/test_alert_cli.py`

**Interfaces:**
- Consumes the Task 1 source/policy types and Task 2 tool protocols.
- Produces `ExpiryAlertAgent(detector, labeler).run(source, policy) -> ExpiryAgentResult`.
- Produces `write_alert_result(result, source, policy, output_dir) -> Path`.
- Adds `python -m retail_ai alerts --input ... --policy ... --output ...`.

- [ ] Write a failing coordinator test using recording tool stubs and assert it passes the detector output unchanged into the label tool, without independently calculating risk.
- [ ] Write failing CLI integration tests against `retail-ai/data/generated` that assert all three output files, manifest totals, alert/task foreign keys, deterministic reruns, stale-file removal, and unchanged hashes for every source file.
- [ ] Write a failing integration test that corrupts a copied source dataset and asserts the existing output remains untouched when validation fails.
- [ ] Run the two task test modules and confirm failure because coordinator/writer/CLI behavior is missing.
- [ ] Implement the thin coordinator, fixed-field CSV writer, stable JSON manifest, safe whole-directory replacement, and `alerts` CLI subcommand.
- [ ] Run task tests and complete retail test suite; confirm all pass.
- [ ] Commit with message `feat: add expiry alert agent CLI`.

### Task 4: Reproducible alert output and documentation

**Files:**
- Modify: `retail-ai/README.md`
- Generate: `retail-ai/data/alerts/expiry_alerts.csv`
- Generate: `retail-ai/data/alerts/label_tasks.csv`
- Generate: `retail-ai/data/alerts/manifest.json`

**Interfaces:**
- Documents the Idea 1 command, policy, input/output contracts, evidence fields, non-goals, and Idea 2 handoff.

- [ ] Document how to run `alerts`, interpret every alert type, change the threshold policy, inspect evidence, and distinguish proposed label tasks from executed staff work.
- [ ] Run `PYTHONPATH=retail-ai/src python3 -m unittest discover -s retail-ai/tests -v` and record the exact passing total.
- [ ] Run the alert CLI twice into separate temporary directories and verify `diff -rq` returns no differences.
- [ ] Hash all source files before and after the CLI run and verify the hash lists are identical.
- [ ] Validate output row counts, alert-type totals, label-task eligibility, foreign keys, and `SYNTHETIC` provenance from the generated files.
- [ ] Commit generated outputs and documentation with message `docs: publish expiry alert agent demo`.
