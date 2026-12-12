# Grounded Qwen Generation Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add real, citation-constrained local Qwen generation and benchmark its exact answers on the existing eight bilingual marketing queries.

**Architecture:** Keep BGE-M3/FAISS retrieval unchanged and add a separate answer provider behind an injectable transport. A service validates model-selected chunk IDs and reconstructs trusted citations; CLI commands expose one-shot answers and a report-producing benchmark.

**Tech Stack:** Python 3.11+, standard library, existing BGE-M3/FAISS stack, local llama.cpp server, Qwen3-4B Q5_K_M GGUF, `unittest`.

**Spec:** `docs/superpowers/specs/2026-12-10-grounded-qwen-generation-design.md`

## Global Constraints

- Work only on `feat/agent`; do not merge or deploy.
- Tests require no GPU, model, API key, Supabase, or network.
- Only loopback inference endpoints are accepted.
- The LLM cannot own discounts, margins, inventory, approval, publishing, or execution.
- Model weights, binaries, raw pages, and vector indexes stay out of Git.
- Real benchmark report must contain exact queries, answers, evidence, citations, token usage, and latency.

## Review Focus

- Prompt-injection text inside retrieved evidence must remain data, not instructions; Task 1 pins the system prompt boundary.
- A model citation not supplied by retrieval must be rejected; Task 1 covers unknown IDs.
- An external inference URL must be rejected; Task 1 covers non-loopback hosts and HTTPS.
- Empty, duplicate, or invisible citations must fail closed; Task 1 covers each malformed response.
- A failed benchmark case must be recorded without dropping successful cases; Task 3 covers partial failure reporting.

---

### Task 1: Grounded generation contracts and provider

**Files:**
- Create: `retail-ai/src/retail_ai/generation_models.py`
- Create: `retail-ai/src/retail_ai/generation_provider.py`
- Create: `retail-ai/tests/test_generation_provider.py`

**Interfaces:**
- Produces: `AnswerGenerationRequest`, `GenerationUsage`, `GeneratedAnswerDraft`, `RagAnswerProvider`, `ChatCompletionTransport`, `LoopbackOpenAITransport`, and `QwenRagAnswerProvider.generate(request)`.
- Consumes: existing `KnowledgeChunk` values supplied by retrieval.

- [ ] **Step 1: Write failing provider tests**

Cover valid strict JSON, unknown/duplicate/missing citations, citations absent
from prose, extra response fields, malformed server payload, untrusted evidence
prompt boundaries, and rejection of every non-loopback endpoint.

- [ ] **Step 2: Run provider tests and verify RED**

Run: `PYTHONPATH=retail-ai/src python3 -m unittest retail-ai/tests/test_generation_provider.py -v`
Expected: import failure because the generation modules do not exist.

- [ ] **Step 3: Implement contracts and provider**

Use strict dataclasses, an injectable transport, standard-library `urllib`,
deterministic sampling fields, `/no_think`, and fail-closed response validation.

- [ ] **Step 4: Run provider tests and the full retail suite**

Expected: provider tests and all existing tests pass.

- [ ] **Step 5: Commit**

Commit message: `feat: add grounded Qwen answer provider`

### Task 2: Grounded answer service and CLI

**Files:**
- Create: `retail-ai/src/retail_ai/generation_service.py`
- Modify: `retail-ai/src/retail_ai/cli.py`
- Create: `retail-ai/tests/test_generation_service.py`
- Modify: `retail-ai/tests/test_marketing_cli.py`

**Interfaces:**
- Consumes: Task 1 provider contracts and existing `MarketingRetrievalTool`.
- Produces: `GroundedAnswerService.answer(query, language, limit)` and CLI
  `rag-answer` with trusted source metadata.

- [ ] **Step 1: Write failing service and CLI tests**

Assert retrieval query propagation, trusted citation reconstruction, rank/score
preservation, no-hit failure, and exact CLI rendering from an injected provider.

- [ ] **Step 2: Run focused tests and verify RED**

Expected: missing service/CLI command failures.

- [ ] **Step 3: Implement the service and `rag-answer` command**

The CLI accepts knowledge path, embedding, language, top-k, loopback base URL,
model label, timeout, and optional plain-text output.

- [ ] **Step 4: Run focused tests and the full retail suite**

Expected: all tests pass and existing commands remain unchanged.

- [ ] **Step 5: Commit**

Commit message: `feat: add citation-grounded RAG answer CLI`

### Task 3: Generation evaluation and report

**Files:**
- Create: `retail-ai/src/retail_ai/generation_evaluation.py`
- Modify: `retail-ai/src/retail_ai/cli.py`
- Create: `retail-ai/tests/test_generation_evaluation.py`
- Modify: `retail-ai/tests/test_marketing_cli.py`

**Interfaces:**
- Consumes: reviewed retrieval cases and Task 2 answer service.
- Produces: `evaluate_generation`, Vietnamese plain-text report writer, and CLI
  `generation-eval`.

- [ ] **Step 1: Write failing evaluation and CLI tests**

Assert exact question/answer preservation, citation-source metric, usage and
latency output, and recording of one failure without losing another success.

- [ ] **Step 2: Run focused tests and verify RED**

Expected: missing evaluation functions/command failures.

- [ ] **Step 3: Implement evaluation, reporting, and CLI wiring**

Reuse `marketing_retrieval_queries.json`; do not duplicate the query set.

- [ ] **Step 4: Run focused tests and the full retail suite**

Expected: all tests pass.

- [ ] **Step 5: Commit**

Commit message: `feat: benchmark grounded marketing generation`

### Task 4: Real Qwen benchmark, documentation, and evidence

**Files:**
- Modify: `retail-ai/README.md`
- Modify: `retail-ai/requirements.txt`
- Modify: `.gitignore` if runtime paths are not already covered
- Create: `artifacts/marketing-generation-benchmark.txt`
- Create: `artifacts/bao-cao-generation-qwen.txt`

**Interfaces:**
- Consumes: Task 3 CLI, ignored BGE-M3 index, official llama.cpp runtime, and
  ignored official Qwen3-4B-Q5_K_M GGUF.
- Produces: reproducible setup commands and real benchmark evidence.

- [ ] **Step 1: Prepare ignored local runtime and model**

Download official Qwen GGUF and official llama.cpp CUDA binaries; verify file
hash, model label, GPU offload, and loopback-only server binding.

- [ ] **Step 2: Run all eight real generation cases**

Capture exact questions, answers, citations, token usage, per-case latency,
aggregate metric, GPU model, and runtime version in the plain-text report.

- [ ] **Step 3: Manually audit every answer**

Classify groundedness, usefulness, language, and any unsupported claim without
altering raw model answers.

- [ ] **Step 4: Update README, requirements notes, and detailed Vietnamese report**

Document installation, server startup, one-shot query, benchmark reproduction,
results, limitations, and the retrieval/generation/business-tool boundary.

- [ ] **Step 5: Run final verification**

Run the full retail suite, compile check, benchmark report checks, and confirm
the worktree contains no model/index/binary files.

- [ ] **Step 6: Commit and push**

Commit message: `docs: publish Qwen generation benchmark`; push `feat/agent` to
`origin` only after final review is clean.
