# Retail Expiry Synthetic Data

Standalone Python generator for the convenience-store expiry dataset used by the AI/data-engineering layer. It does not import the TypeScript backend, call a network service, or write to Supabase.

## What it generates

The default configuration creates:

- 230 curated product references across food, ready-to-eat items, seasonings, household essentials, and beverages;
- 3 synthetic stores and 9 synthetic staff records;
- 600 synthetic inventory lots;
- expiry scenarios allocated by configured percentages rather than hard-coded products.

All operational rows contain `data_origin=SYNTHETIC`. Brand and product names in the product pool are recognizable references. Their generated availability, inventory, dates, quantities, store placement, and configured shelf-life ranges are synthetic modeling data—not retailer or manufacturer claims.

## Run

Python 3.11 or newer is sufficient; there are no runtime dependencies.

```bash
cd retail-ai
PYTHONPATH=src python3 -m retail_ai generate
```

Equivalent explicit command:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai generate \
  --config retail-ai/config/settings.json \
  --product-pool retail-ai/config/product_pool.json \
  --output retail-ai/data/generated
```

The command validates all inputs and the completed in-memory dataset before replacing the output directory. Running it again with the same settings, product pool, and seed produces byte-identical files and removes stale files from the previous output.

## Run Idea 1: expiry alert agent

Generate the source dataset first, then run:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai alerts
```

Equivalent explicit command:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai alerts \
  --input retail-ai/data/generated \
  --policy retail-ai/config/expiry_policy.json \
  --output retail-ai/data/alerts
```

The agent reads the source files without modifying them and writes:

- `expiry_alerts.csv`: actionable alerts with source facts and calculation evidence;
- `label_tasks.csv`: proposed staff tasks for lots expiring today or within the near-expiry window;
- `manifest.json`: policy/source hashes, totals, and output hashes.

The initial policy is:

| Alert | Condition | Staff action |
|---|---|---|
| `MISSING_EXPIRY` | Expiry date is blank | Verify and record expiry |
| `EXPIRED` | Expiry is before `as_of` | Remove from shelf |
| `EXPIRES_TODAY` | Expiry equals `as_of` | Label and inspect immediately |
| `NEAR_EXPIRY` | 1–3 days remain | Apply a near-expiry label |

Lots with zero quantity or `DEPLETED` status are ignored. Change `near_expiry_days` in `config/expiry_policy.json` to adjust the window. Policy alert and label mappings are validated before any output is replaced.

The `evidence` column is deterministic JSON. It contains `as_of`, `expiry_date`, `days_to_expiry`, `quantity_on_hand`, and the calculation used. A blank expiry stays blank and uses the explanation `expiry_date is missing`.

Every label task starts as `PENDING`. It is a proposal for `INVENTORY_STAFF`, not proof that a label was printed or attached. The agent never updates source inventory, marks work complete, sends a notification, chooses a discount, or creates marketing content.

## Configuration

Edit `config/settings.json` to change:

- `seed` and the dataset `as_of` date;
- store, staff, product, and lot counts;
- percentages for missing expiry, expired, expiring today, near-expiry, and safe lots;
- the 1/2/3-day mix inside near-expiry lots;
- expired-date range and quantity range.

Distribution weights must sum to exactly 1 within floating-point tolerance. Integer row totals are allocated with the largest-remainder method, so rounding never loses or invents lots.

To expand the catalog, append reviewed entries to `config/product_pool.json`. Each enabled item needs a unique `template_id`, brand/name/package identity, category, storage type, and a positive shelf-life range. Increase `scale.product_count` to select more enabled entries. No generator code change is required.

## Output contracts

### `products.csv`

`product_id, template_id, sku, brand, name, package_size, category, storage_type, shelf_life_min_days, shelf_life_max_days, data_origin`

### `stores.csv`

`store_id, name, timezone, data_origin`

### `store_staff.csv`

`staff_id, store_id, display_name, role, active, data_origin`

### `inventory_lots.csv`

`lot_id, store_id, product_id, quantity_on_hand, received_at, expiry_date, shelf_location, status, data_origin`

Missing expiry dates are empty CSV values. Zero-quantity lots are `DEPLETED`; positive lots are `ACTIVE`. `received_at` never occurs after `as_of` or after a known expiry date.

### `manifest.json`

Contains generator inputs, row totals, observed expiry-bucket totals, SHA-256 hashes of both input files, and SHA-256 hashes of generated CSV files. It intentionally has no wall-clock timestamp, preserving reproducibility.

## Tests

```bash
PYTHONPATH=retail-ai/src python3 -m unittest discover -s retail-ai/tests -v
```

The suite checks configuration validation, exact percentage allocation, deterministic generation, table relationships, date and shelf-life invariants, zero-stock status, byte-identical reruns, manifest totals, and stale-output replacement.

## Boundary with the future agent

The completed Idea 1 agent stops at alerts and proposed label tasks. A later discount-policy agent can consume `expiry_alerts.csv` and use alert type, days remaining, quantity, category, and store context without changing expiry detection. Discount selection, marketing drafts, user targeting, publishing, and action execution remain out of scope.
