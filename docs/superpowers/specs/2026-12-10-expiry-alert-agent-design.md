# Expiry Alert Agent Design

## Intent

Build the first retail agent as a small, deterministic Python workflow that reads the generated convenience-store dataset, detects actionable expiry conditions, and prepares clear staff-facing label tasks. This proves Idea 1 before discount or marketing policy is introduced.

## Goals

- Detect active inventory lots that are expired, expire today, expire within the configured near-expiry window, or have no expiry date.
- Explain every alert with source values and a deterministic date calculation.
- Create label tasks only for lots that expire today or are near expiry.
- Keep source CSV files unchanged.
- Produce byte-identical output for the same dataset, policy, and `as_of` date.
- Keep detection and task creation behind tool interfaces coordinated by one agent class.

## Non-goals

- Choosing discounts or prices.
- Generating marketing content.
- Selecting customers or sending notifications.
- Printing labels, changing inventory, or marking staff work as completed.
- Calling an LLM, network service, backend API, or Supabase.

## Anti-goals

- Do not infer or invent an expiry date when it is missing.
- Do not alert on depleted lots or lots with zero quantity.
- Do not put expiry business rules into the synthetic data generator.
- Do not build a general agent framework for this single workflow.

## Approaches Considered

### 1. Rule tools coordinated by a small agent — selected

Separate deterministic tools detect expiry risk and create label tasks. A coordinator passes tool outputs through the workflow. This is easy to test and leaves a clean handoff point for a later discount-policy agent.

### 2. One CSV processing script

This would be shorter initially, but joins detection, evidence, staff actions, and file output in one unit. Extending it for later ideas would require pulling those responsibilities apart again.

### 3. LLM-based decision agent

An LLM adds nondeterminism to date arithmetic and is unnecessary for fixed expiry rules. It is deliberately excluded.

## Inputs

The agent reads the existing generated tables:

- `products.csv` for product name, brand, package size, and category.
- `inventory_lots.csv` for store, product, quantity, received date, expiry date, location, and lot status.
- `manifest.json` for the dataset `as_of` date and input provenance.

It also reads a versioned `expiry_policy.json` containing the near-expiry window and action mappings. The initial near-expiry window is 3 days.

## Classification Rules

Only lots with `status=ACTIVE` and `quantity_on_hand > 0` are actionable.

For an actionable lot:

| Condition | Alert type | Severity | Recommended staff action |
|---|---|---|---|
| Expiry is missing | `MISSING_EXPIRY` | `HIGH` | Verify and record the expiry date |
| `expiry_date < as_of` | `EXPIRED` | `CRITICAL` | Remove the lot from the shelf |
| `expiry_date = as_of` | `EXPIRES_TODAY` | `CRITICAL` | Apply an expires-today label and inspect immediately |
| `1 <= days_to_expiry <= 3` | `NEAR_EXPIRY` | `HIGH` | Apply a near-expiry label |
| More than 3 days remain | no alert | — | — |

`days_to_expiry` is always `expiry_date - as_of`. Missing expiry remains blank; the agent never substitutes a date.

## Outputs

### `expiry_alerts.csv`

One row per actionable alert:

- `alert_id`
- `lot_id`
- `store_id`
- `product_id`
- `product_name`
- `brand`
- `package_size`
- `quantity_on_hand`
- `shelf_location`
- `expiry_date`
- `as_of`
- `days_to_expiry`
- `alert_type`
- `severity`
- `recommended_action`
- `evidence`
- `status`
- `data_origin`

`status` starts as `OPEN`. `alert_id` is derived deterministically from the lot and evaluation date. `evidence` records the input dates and calculation; it does not contain model-generated claims.

### `label_tasks.csv`

Created only for `EXPIRES_TODAY` and `NEAR_EXPIRY` alerts:

- `task_id`
- `alert_id`
- `lot_id`
- `store_id`
- `product_id`
- `quantity_to_label`
- `shelf_location`
- `label_type`
- `label_text`
- `expiry_date`
- `assigned_role`
- `status`
- `data_origin`

`assigned_role` is `INVENTORY_STAFF`; task `status` starts as `PENDING`. The agent only creates a proposed task record—it does not print a label or claim completion.

### `manifest.json`

Records the policy version, `as_of`, row counts by alert type, label-task count, source and policy hashes, and output hashes. It contains no wall-clock timestamp so reruns stay reproducible.

## Agent and Tool Boundaries

- `ExpiryDatasetReader` loads and validates source tables without modifying them.
- `ExpiryDetectionTool` converts active lots into structured alerts using only policy rules.
- `LabelTaskTool` converts eligible alerts into structured label tasks.
- `ExpiryAlertAgent` coordinates the two tools and returns one result object.
- A deterministic writer serializes the result; a CLI connects input, policy, agent, and writer.

Tool outputs are the only source of coordinator decisions. The coordinator does not recalculate dates or invent evidence.

## CLI Flow

```text
python -m retail_ai alerts
  -> load generated dataset and policy
  -> validate joins and source values
  -> run ExpiryAlertAgent
  -> write expiry_alerts.csv, label_tasks.csv, manifest.json
  -> print alert totals
```

The default output directory is `retail-ai/data/alerts`. Re-running replaces the complete output so stale alerts cannot survive.

## Validation and Failure Behavior

- Unknown product references fail before output is written.
- Negative quantities, malformed dates, duplicate lot IDs, and unsupported statuses fail before output is written.
- Missing expiry is valid input and becomes a `MISSING_EXPIRY` alert.
- Depleted and zero-quantity lots are ignored even if their expiry is near.
- Invalid policy thresholds or action mappings fail before output is written.
- Source input files are opened read-only and never rewritten.

## Testing Strategy

Business-invariant tests cover each boundary: expired, today, 1 day, 3 days, 4 days, missing expiry, depleted stock, and zero quantity. Integration tests exercise the real generated CSV files, deterministic reruns, source-file hashes before and after execution, manifest totals, and stale-output replacement.

## Extension Point for Idea 2

A later discount-policy agent can consume `expiry_alerts.csv`. It may use alert type, days remaining, quantity, category, and store data without changing expiry detection. No discount or marketing field is reserved in this first output.
