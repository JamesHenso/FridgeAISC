# Semantic Retrieval Evaluation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build and run a reproducible bilingual benchmark for the real marketing corpus with BGE-M3/FAISS and a hash baseline, preserving exact query and answer evidence.

**Architecture:** A strict JSON query-set loader feeds the existing `MarketingRetrievalTool`. An evaluator calculates hit-at-k from expected source IDs and renders a deterministic Markdown report with every ranked citation. The CLI reuses either the existing hash index or BGE-M3/FAISS index; production results are generated locally after offline tests pass.

**Tech Stack:** Python 3.11+, `unittest`, existing retrieval interfaces, optional FlagEmbedding BGE-M3 and FAISS.

**Spec:** `docs/superpowers/specs/2026-12-10-marketing-rag-agent-design.md`

## Global Constraints

- Keep code under `retail-ai`; do not modify backend, household/OCR, Supabase, or live data.
- Tests must not require network, GPU, API keys, or model downloads.
- Reports must preserve source URL, chunk ID, score, and exact query.
- Do not claim semantic quality from the hash adapter.
- No publishing, notification, inventory mutation, or automatic approval.

## Review Focus

- Empty or duplicate case IDs must fail before evaluation.
- Empty expected-source lists must fail because hit-at-k would be meaningless.
- A query with no relevant top-k result must be reported as a miss, not omitted.
- Output ordering must follow the reviewed query file and retrieval rank.
- The real BGE run must record its environment/model and actual results, not simulated values.

---

### Task 1: Query contracts and evaluator

**Files:**
- Create: `retail-ai/config/marketing_retrieval_queries.json`
- Create: `retail-ai/src/retail_ai/retrieval_evaluation.py`
- Create: `retail-ai/tests/test_retrieval_evaluation.py`

**Interfaces:**
- Consumes: `MarketingRetrievalTool.search(query: str, limit: int)`.
- Produces: `load_evaluation_cases(path)`, `evaluate_retrieval(cases, tool, limit)`, and `write_evaluation_report(result, path, metadata)`.

- [ ] **Step 1: Write failing contract/evaluation/report tests**
- [ ] **Step 2: Run `python3 -m unittest retail-ai/tests/test_retrieval_evaluation.py` and verify missing-module failure**
- [ ] **Step 3: Implement strict loader, hit-at-k evaluator, and deterministic Markdown renderer**
- [ ] **Step 4: Run targeted tests and verify pass**
- [ ] **Step 5: Commit query evaluation core**

### Task 2: CLI integration and offline regression

**Files:**
- Modify: `retail-ai/src/retail_ai/cli.py`
- Modify: `retail-ai/README.md`
- Modify: `retail-ai/tests/test_marketing_cli.py`

**Interfaces:**
- Consumes: Task 1 evaluator and existing `_build_retrieval_tool`.
- Produces: `retail-ai retrieval-eval --queries ... --knowledge ... --embedding ... --limit ... --report ...`.

- [ ] **Step 1: Write a failing CLI integration test with fixture hash index**
- [ ] **Step 2: Run it and verify `retrieval-eval` is not yet recognized**
- [ ] **Step 3: Add CLI arguments, evaluation execution, summary output, and README command**
- [ ] **Step 4: Run targeted and complete offline test suites**
- [ ] **Step 5: Commit CLI integration**

### Task 3: Real BGE-M3/FAISS benchmark evidence

**Files:**
- Modify: `artifacts/marketing-rag-agent-report.md`
- Generate locally, ignored: `retail-ai/data/knowledge-bge-m3/`
- Create: `artifacts/marketing-retrieval-evaluation.md`

**Interfaces:**
- Consumes: reviewed live corpus, Task 2 CLI, optional `rag` dependencies.
- Produces: reproducible real-query report and comparison summary.

- [ ] **Step 1: Create an isolated `.venv` and install the optional RAG dependencies**
- [ ] **Step 2: Build the live corpus with `--embedding bge-m3` and verify FAISS artifacts**
- [ ] **Step 3: Run the reviewed query set against BGE-M3 and hash indexes**
- [ ] **Step 4: Record exact queries, returned citations, hit-at-k totals, GPU/model environment, and limitations**
- [ ] **Step 5: Run the full test suite, compile check, demo, diff check, and commit**
