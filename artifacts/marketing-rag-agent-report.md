# Marketing RAG Agent Implementation Evidence

## Scope

This report covers the standalone Python `retail-ai` marketing knowledge and
pending-proposal vertical slice on branch `feat/agent`. It does not modify the
TypeScript backend, household/OCR flows, Supabase, or live data.

## Implemented pipeline

1. Generate explicitly synthetic products, inventory lots, expiry dates, and
   deterministic product economics.
2. Detect near-expiry alerts with Idea 1's deterministic tool.
3. Crawl exactly the reviewed HTTPS source registry into raw audit snapshots.
4. Parse HTML/PDF and create stable, provenance-rich chunks.
5. Embed/index with a dependency-free verification adapter or optional local
   BGE-M3 plus FAISS.
6. Retrieve cited strategies, then calculate margin-safe discount candidates
   with a deterministic tool.
7. Allow a planner to select only a returned strategy, a safe discount, and a
   controlled campaign angle. Render copy from tool-owned facts and create a
   draft with status `PENDING_APPROVAL`.

## Live crawl evidence

Command run on 2026-12-10:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai knowledge-build \
  --sources retail-ai/config/marketing_sources.json \
  --output retail-ai/data/knowledge \
  --embedding hash
```

Result: 11 reviewed public sources were fetched and parsed into 357 cited
chunks. The initial audit found and removed/replaced invalid inputs rather
than silently accepting bad data: an EU endpoint returning `429`, a publisher
landing page returning `403`, and a Circle K campaign URL redirecting to the
home page. A later content audit removed the noisy Circle K Special Offers page,
restricted CK Club to `GIỚI THIỆU` and `ƯU ĐÃI CHO THÀNH VIÊN`, and restricted
the Edeka page to its reviewed `Wasteless` section. The final
registry includes accessible international guidance and
cases from ReFED, EBRD, Carrefour, EU CAP Network, Edeka/Wasteless and a pricing
study, plus GS25 and Circle K campaign mechanisms.

## Demo evidence

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai marketing-demo \
  --input retail-ai/data/generated \
  --expiry-policy retail-ai/config/expiry_policy.json \
  --marketing-policy retail-ai/config/marketing_policy.json \
  --knowledge retail-ai/data/knowledge \
  --embedding hash \
  --planner deterministic \
  --report /tmp/marketing-demo-report.md
```

Observed proposal:

- synthetic input product: `Sữa đậu nành canxi`;
- selected discount: 30%;
- discounted unit price: 19,950 VND;
- unit margin: 6,950 VND;
- margin rate: 0.3484;
- citation: Carrefour's public food-waste report;
- final status: `PENDING_APPROVAL`;
- executed/published actions: none.

## Verification evidence

```bash
PYTHONPATH=retail-ai/src python3 -m unittest discover -s retail-ai/tests -v
```

Result: **82 tests passed**. The suite includes generator/Idea 1 regression
coverage plus allowlist validation, HTML/PDF parsing, atomic crawl failure,
bounded retry behaviour, cross-host redirect rejection, stable chunks, normalized retrieval, metadata
round-trip, margin gates, invalid LLM selection rejection, citations, CLI
integration, and mandatory pending status.

Additional successful checks:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai generate ...
PYTHONPATH=retail-ai/src python3 -m retail_ai alerts ...
PYTHONPATH=retail-ai/src python3 -m retail_ai marketing-demo ...
PYTHONPATH=retail-ai/src python3 -m compileall -q retail-ai/src retail-ai/tests
```

Observed totals: 600 synthetic lots, 237 expiry alerts, and 190 pending label
tasks. BGE-M3, FAISS and Qwen provider objects were also instantiated without
loading optional packages, proving their imports remain lazy.

## Real bilingual semantic retrieval evidence

The optional RAG stack was installed in the repository-local ignored `.venv`.
PyTorch reported CUDA available on an NVIDIA GeForce RTX 4060 8 GB. The live
11-source, 357-chunk corpus was embedded with `BAAI/bge-m3` and persisted in a
FAISS exact inner-product index.

```bash
.venv/bin/python -m retail_ai knowledge-build \
  --sources retail-ai/config/marketing_sources.json \
  --output retail-ai/data/knowledge-bge-m3 \
  --embedding bge-m3
.venv/bin/python -m retail_ai retrieval-eval \
  --queries retail-ai/config/marketing_retrieval_queries.json \
  --knowledge retail-ai/data/knowledge-bge-m3 \
  --embedding bge-m3 --limit 5 \
  --report artifacts/marketing-retrieval-evaluation.md
```

Eight reviewed queries were executed verbatim: four Vietnamese and four
English. BGE-M3 returned an expected source in the top five for **8/8** cases;
the dependency-free hash baseline reached **4/8**. Representative rank-one
answers were:

| Query intent | BGE-M3 rank-one evidence |
|---|---|
| Vietnamese near-expiry markdown | ReFED retailer recommendations |
| Vietnamese near-expiry dairy case | EU CAP Danish awareness campaign |
| Vietnamese loyalty promotion | Circle K CK Club member offers |
| English dynamic pricing | Edeka/Wasteless dynamic pricing case |
| English double loyalty points | GS25 double-points campaign rules |

The complete query text, top-five chunks, scores, URLs, hit/miss outcome, and
excerpts are committed in `artifacts/marketing-retrieval-evaluation.md`.

The marketing coordinator was then run with the real BGE-M3 index. For the
synthetic `Sữa đậu nành canxi` near-expiry alert, it cited the EU CAP dairy
campaign and produced a 30% discount draft at 19,950 VND, 6,950 VND unit
margin, status `PENDING_APPROVAL`. It did not publish or execute anything.

The final review added regression coverage proving that a failed embedding
phase cannot replace a complete previous build, unsafe `source_id` values are
rejected before filesystem access, same-host redirects to a homepage fail, and
reviewed heading filters exclude unrelated article sections. The planner no
longer returns prose: it can only select a retrieved chunk, safe discount, and
controlled campaign angle. The final manifest hashes the selected local index
and records its embedding provider.

## Safety and data boundaries

- Operational product and inventory data is marked `SYNTHETIC`.
- Third-party knowledge retains publisher, source URL, content hash and
  retrieval time and is not labelled synthetic.
- Failed fetch or parse does not replace the last valid corpus.
- The LLM cannot create numeric discounts, cite chunks absent from tool output,
  select unknown campaign angles, or write customer-facing claims.
- No API key, network, GPU, Supabase or model download is required by tests.
- Generated raw pages and local indexes are gitignored and should not be
  redistributed without a licensing review.

## Known limitations

- The hash embedding is a pipeline-test adapter, not semantic retrieval. The
  BGE-M3 smoke test is promising but only covers eight reviewed queries.
- Source pages can change or introduce anti-bot controls; the allowlist needs
  periodic human review.
- HTML extraction is generic; reviewed-heading filters should be added for any
  future mixed-content page that retains unrelated sections.
- There is no sales-history forecast, audience targeting, approval UI,
  publishing integration, or action execution in this increment.
- A real local Qwen GGUF model was not committed or downloaded; the lazy
  llama.cpp adapter must be smoke-tested after the team selects a model file.
