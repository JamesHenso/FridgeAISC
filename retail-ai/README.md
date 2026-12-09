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

This package only creates source tables. It does not emit `expiry_alerts`, choose discounts, draft posts, or execute actions. A later expiry agent can read `inventory_lots.csv` and `products.csv`, derive alerts from `as_of`, and keep its recommendations separate from the synthetic source data.
