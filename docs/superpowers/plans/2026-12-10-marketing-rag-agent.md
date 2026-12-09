# Near-Expiry Marketing RAG Agent Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a local, bilingual RAG agent that turns Idea 1 alerts into cited, margin-safe, pending-approval marketing recommendations.

**Architecture:** Enrich deterministic products with economics, ingest a reviewed document/campaign corpus through interfaces, retrieve it with BGE-M3/FAISS, and coordinate retrieval plus a deterministic discount simulator through a local-LLM provider interface. Tests substitute all external fetch/model dependencies.

**Tech Stack:** Python 3.11, unittest, urllib, pdftotext, sentence-transformers/FlagEmbedding, FAISS, llama-cpp-python.

**Spec:** `docs/superpowers/specs/2026-12-10-marketing-rag-agent-design.md`

## Global Constraints

- Work only on `feat/agent`; local commits are allowed, but never push, merge, or deploy.
- Keep implementation in `retail-ai`; do not change backend, household/OCR, Supabase, or live data.
- Tests require no network, GPU, API key, Supabase, or downloaded model.
- Product operational data remains explicitly synthetic; external knowledge retains source provenance.
- No recursive crawler, LangChain, message broker, or vector-database service.
- Marketing proposals always start `PENDING_APPROVAL`; this increment cannot publish or execute them.

## Review Focus

- HTML/PDF with empty or malformed content must fail without replacing a valid knowledge build.
- Duplicate or non-HTTPS source records must be rejected before network access.
- Cross-source chunk IDs must remain stable and collision-free across repeat builds.
- An LLM response referencing an unreturned strategy or invalid discount must be rejected.
- Products whose economics cannot satisfy minimum margin must return no executable discount candidate.

---

### Task 1: Deterministic product economics

**Files:**
- Create: `retail-ai/config/category_economics.json`
- Modify: `retail-ai/src/retail_ai/models.py`
- Modify: `retail-ai/src/retail_ai/generator.py`
- Modify: `retail-ai/src/retail_ai/writers.py`
- Modify: `retail-ai/src/retail_ai/validation.py`
- Modify: `retail-ai/src/retail_ai/cli.py`
- Test: `retail-ai/tests/test_product_economics.py`

**Interfaces:**
- Produces: `Product.unit_cost: int`, `Product.selling_price: int`; `load_category_economics(path) -> dict[str, PriceBand]`; `generate_dataset(..., category_economics=...)`.

- [ ] Write tests proving same-seed economics, positive cost, price above cost, category coverage, and CSV round-trip fields.
- [ ] Run the new tests and observe failures for missing economics interfaces.
- [ ] Implement validated category-group economics and seeded VND price generation.
- [ ] Regenerate committed synthetic/alert artifacts and run the full 39-test baseline plus new tests.
- [ ] Commit `feat: add deterministic product economics`.

### Task 2: Curated source registry, parsing, and chunking

**Files:**
- Create: `retail-ai/config/marketing_sources.json`
- Create: `retail-ai/src/retail_ai/knowledge_models.py`
- Create: `retail-ai/src/retail_ai/knowledge_registry.py`
- Create: `retail-ai/src/retail_ai/knowledge_ingestion.py`
- Test: `retail-ai/tests/fixtures/knowledge/*`
- Test: `retail-ai/tests/test_knowledge_ingestion.py`

**Interfaces:**
- Produces: `load_source_registry(path) -> tuple[KnowledgeSource, ...]`; `CuratedKnowledgeIngestor.build(sources, output) -> KnowledgeManifest`.

- [ ] Write fixture-driven tests for registry validation, HTML/PDF parsing, stable chunks, provenance, repeat builds, and atomic failure.
- [ ] Run tests and observe failures for missing knowledge modules.
- [ ] Implement fetcher/parser protocols, production adapters, chunking, JSONL serialization, and manifest hashing.
- [ ] Run ingestion tests and the complete retail suite.
- [ ] Commit `feat: add curated marketing knowledge ingestion`.

### Task 3: Multilingual retrieval adapters

**Files:**
- Modify: `retail-ai/pyproject.toml`
- Create: `retail-ai/src/retail_ai/retrieval.py`
- Test: `retail-ai/tests/test_retrieval.py`

**Interfaces:**
- Produces: `EmbeddingProvider`, `VectorIndex`, `MarketingRetrievalTool.search(query, limit)`, `BgeM3EmbeddingProvider`, `FaissVectorIndex`.

- [ ] Write offline tests for normalized indexing, metadata round-trip, deterministic ranking, empty-index rejection, and query limits.
- [ ] Run tests and observe failures for missing retrieval interfaces.
- [ ] Implement deterministic test adapters and lazy optional BGE-M3/FAISS production adapters.
- [ ] Run retrieval tests and the complete retail suite.
- [ ] Commit `feat: add multilingual marketing retrieval`.

### Task 4: Discount tool and LLM agent coordinator

**Files:**
- Create: `retail-ai/config/marketing_policy.json`
- Create: `retail-ai/src/retail_ai/marketing_models.py`
- Create: `retail-ai/src/retail_ai/marketing_policy.py`
- Create: `retail-ai/src/retail_ai/marketing_tools.py`
- Create: `retail-ai/src/retail_ai/marketing_agent.py`
- Create: `retail-ai/src/retail_ai/marketing_provider.py`
- Test: `retail-ai/tests/test_marketing_agent.py`

**Interfaces:**
- Produces: `DiscountSimulationTool.simulate(...)`; `MarketingPlannerProvider.plan(...)`; `NearExpiryMarketingAgent.recommend(...) -> MarketingProposal`.

- [ ] Write tests for margin gates, no-safe-discount result, tool-output-only selection, citations, provider validation, and mandatory pending approval.
- [ ] Run tests and observe failures for missing marketing interfaces.
- [ ] Implement policy loader, deterministic simulator, Qwen llama.cpp provider, response validation, and coordinator.
- [ ] Run marketing tests and the complete retail suite.
- [ ] Commit `feat: add near-expiry marketing agent`.

### Task 5: CLI, local demo, docs, and evidence

**Files:**
- Modify: `retail-ai/src/retail_ai/cli.py`
- Modify: `retail-ai/README.md`
- Create: `retail-ai/tests/test_marketing_cli.py`
- Create: `artifacts/marketing-rag-agent-report.md`

**Interfaces:**
- Produces: `knowledge-build`, `knowledge-query`, and `marketing-demo` CLI commands sharing the same services.

- [ ] Write CLI integration tests using fixture corpus and deterministic providers; assert citations, discount evidence, and `PENDING_APPROVAL`.
- [ ] Run tests and observe failures for missing commands.
- [ ] Implement commands, demo output, setup documentation, source/license notes, and reproducible report command.
- [ ] Run the full retail suite, generator, alerts, offline demo, and optional dependency smoke checks.
- [ ] Commit `docs: publish marketing rag agent demo`.

