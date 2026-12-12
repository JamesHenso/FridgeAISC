# Retail Expiry Data Generator Design

## Intent

Build a standalone Python data generator for convenience-retail expiry scenarios. It is owned by the AI/data-engineering layer and must not depend on or modify the TypeScript backend.

## Scope

The generator reads the reviewed `retail-ai/config/product_pool.json` plus a versioned JSON settings file and emits deterministic CSV tables and a manifest. This phase does not implement expiry alerts, marketing, APIs, Supabase integration, or UI behavior.

## Inputs

- A curated pool of recognizable real-world brand and product names.
- Scale settings: stores, staff per store, selected products, and lots per store.
- Expiry scenario percentages and near-expiry day percentages.
- A fixed random seed and `as_of` date.

## Outputs

- `products.csv`
- `stores.csv`
- `store_staff.csv`
- `inventory_lots.csv`
- `manifest.json`

All generated operational records are labelled `SYNTHETIC`. Brand and product names are references; generated availability, quantities, dates, locations, and staff are synthetic.

## Generation Rules

- The same product pool, settings, and seed produce byte-identical output.
- Percentage buckets use deterministic largest-remainder allocation, then seeded shuffling.
- Scenario assignment is percentage-based, never tied to a named product.
- `received_at` is never after `as_of` and never after a non-null `expiry_date`.
- Safe lots have more than the configured near-expiry threshold remaining.
- Near-expiry lots follow the configured distribution of remaining days.
- Missing-expiry lots use an empty CSV value rather than an invented date.
- Zero-quantity lots are marked `DEPLETED`; positive lots are `ACTIVE`.

## Architecture

`retail-ai/src/retail_ai` is a standard-library-only Python package. Pure generation functions return records in memory; a separate writer owns deterministic CSV/JSON serialization; a CLI connects config loading, generation, validation, and output. Tests use `unittest` and never require network or backend services.

## Non-goals

- Predicting real shelf life or retailer inventory.
- Claiming that configured shelf-life ranges are manufacturer specifications.
- Generating alerts or marketing actions.
- Calling an LLM or website at generation time.

