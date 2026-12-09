# Retail Expiry Data Generator Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a deterministic standalone Python generator that turns the reviewed product pool and percentage configuration into synthetic retail expiry tables.

**Architecture:** A standard-library Python package separates config/schema validation, percentage allocation, record generation, deterministic serialization, and CLI orchestration. The backend is not imported or modified.

**Tech Stack:** Python 3.11+, standard library, `unittest`, CSV, JSON.

**Spec:** `docs/superpowers/specs/2026-12-10-retail-expiry-data-generator-design.md`

## Global Constraints

- Do not modify or depend on `backend/`.
- Do not use network, Supabase, API keys, LLM calls, or retailer crawling.
- Every generated operational row must say `data_origin=SYNTHETIC`.
- Fixed config and seed must produce byte-identical files.
- Expiry scenarios are configured as percentages, not named-product special cases.

## Review Focus

- Percentage rounding must preserve the requested total exactly.
- A product with a very short shelf life must never receive an impossible safe expiry.
- Missing expiry dates must remain missing while received dates remain valid.
- Invalid percentages, dates, scales, or product-pool rows must fail before output is published.
- Re-running into an existing output directory must replace the complete dataset without stale files.

---

### Task 1: Configuration and deterministic distribution

**Files:**
- Create: `retail-ai/config/settings.json`
- Create: `retail-ai/src/retail_ai/config.py`
- Create: `retail-ai/src/retail_ai/distributions.py`
- Test: `retail-ai/tests/test_config_and_distributions.py`

**Interfaces:**
- Produces `load_settings(path)`, `load_product_pool(path)`, and `allocate_counts(total, weights)`.

- [ ] Write failing tests for valid config loading, invalid percentage sums, invalid product rows, and largest-remainder totals.
- [ ] Run the task test and verify failure because modules are missing.
- [ ] Implement the minimum config and allocation functions.
- [ ] Run the task test and verify pass.
- [ ] Commit.

### Task 2: Dataset generation and validation

**Files:**
- Create: `retail-ai/src/retail_ai/models.py`
- Create: `retail-ai/src/retail_ai/generator.py`
- Create: `retail-ai/src/retail_ai/validation.py`
- Test: `retail-ai/tests/test_generator.py`

**Interfaces:**
- Consumes validated settings, product templates, and allocated scenario counts.
- Produces `generate_dataset(settings, product_pool)` and `validate_dataset(dataset, settings)`.

- [ ] Write failing tests for determinism, row counts, configured scenario distribution, foreign keys, date invariants, short-shelf-life safety, and zero-quantity status.
- [ ] Run the task test and verify failure because generation is missing.
- [ ] Implement the minimum models, generator, and dataset validation.
- [ ] Run the task test and verify pass.
- [ ] Commit.

### Task 3: Deterministic files and CLI

**Files:**
- Create: `retail-ai/src/retail_ai/writers.py`
- Create: `retail-ai/src/retail_ai/cli.py`
- Create: `retail-ai/src/retail_ai/__init__.py`
- Create: `retail-ai/src/retail_ai/__main__.py`
- Create: `retail-ai/pyproject.toml`
- Test: `retail-ai/tests/test_cli.py`

**Interfaces:**
- Consumes a validated in-memory dataset.
- Produces deterministic CSV tables, `manifest.json`, and `python -m retail_ai generate`.

- [ ] Write failing integration tests for file creation, byte-identical reruns, manifest totals, and stale output replacement.
- [ ] Run the task test and verify failure because writer/CLI is missing.
- [ ] Implement deterministic writers and CLI.
- [ ] Run the task test and verify pass.
- [ ] Commit.

### Task 4: Documentation and end-to-end verification

**Files:**
- Create: `retail-ai/README.md`
- Generate: `retail-ai/data/generated/*`

**Interfaces:**
- Documents the commands and generated table contracts for later consumers.

- [ ] Document setup, config, generation, schemas, provenance, and extension workflow.
- [ ] Run the complete Python test suite.
- [ ] Run the CLI twice and compare output hashes.
- [ ] Validate row counts and expiry distributions from generated CSV files.
- [ ] Commit the reproducible sample output and documentation.

