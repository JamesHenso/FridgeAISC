# Near-Expiry Marketing RAG Agent Design

## Goal

Extend the standalone Python `retail-ai` vertical slice so an LLM agent can
consume Idea 1 expiry alerts, retrieve cited near-expiry marketing guidance and
real convenience-store campaign cases, obtain a safe discount simulation from
deterministic tools, draft a recommendation, and submit it as
`PENDING_APPROVAL`.

## Boundaries

- Keep all AI/data-engineering code under `retail-ai`; do not change the
  TypeScript backend, household flow, OCR flow, Supabase, or live data.
- Product, lot, quantity, expiry, price, and cost records remain synthetic.
- Knowledge sources are public third-party documents and retailer pages. Every
  chunk retains source URL, title, publisher, publication date when known,
  retrieval time, language, and content hash; third-party text is never marked
  synthetic.
- The ingestion command uses a reviewed allowlist. It is not a recursive web
  crawler and does not follow discovered links.
- Tests never require network, GPU, model downloads, API keys, or Supabase.
- The LLM may select a retrieved strategy, a tool-returned discount, and a
  controlled campaign angle. It cannot generate customer-facing prose or
  invent inventory, economics, discounts, or approval state.
- Recommendation generation never publishes content or changes inventory.

## Architecture

### Synthetic product economics

The generator adds `unit_cost` and `selling_price` to `products.csv` using
seeded category-group price bands. Values are deterministic integer VND,
strictly positive, and `selling_price > unit_cost`. The generated fields let
the discount tool calculate margin without relying on an LLM or external
catalog.

### Curated knowledge ingestion

`config/marketing_sources.json` contains reviewed ReFED, EU CAP Network, EBRD,
Carrefour, Edeka/Wasteless, research, GS25, and Circle K sources.
`KnowledgeSourceRegistry` validates unique IDs, HTTPS URLs, supported
publishers, formats, languages, and source types. An optional per-source
`include_headings` allowlist narrows mixed pages to the reviewed case and fails
closed if the page structure changes. `CuratedKnowledgeIngestor` fetches
exactly those URLs through a fetcher
interface, parses HTML or PDF through parser interfaces, chunks by headings and
paragraph boundaries, and writes deterministic JSONL plus a manifest.

Production adapters use `urllib` for HTTPS, a conservative timeout and user
agent, standard-library HTML parsing, and `pdftotext` for public PDFs. Tests use
fixture fetchers and fixture documents.

### Retrieval

`EmbeddingProvider` and `VectorIndex` are interfaces. Production uses
`BAAI/bge-m3` dense FP16 embeddings and FAISS inner-product search. Both imports
are lazy and exposed through an optional `rag` dependency group. A deterministic
embedding/index implementation exists only for offline tests and demos that do
not claim semantic quality.

The query is composed from tool-owned alert facts: category, product name,
days to expiry, quantity, storage type, and requested decision. Search results
return chunk text and full citations. Optional `BAAI/bge-reranker-v2-m3`
reranking is left behind an interface but is not required for the first corpus.

### Discount and approval tools

`DiscountPolicy` defines candidate discount percentages, minimum margin rate,
and allowed alert types. `DiscountSimulationTool` evaluates every candidate
using product cost and selling price, rejects negative/under-policy margins,
and returns tool-owned numeric outputs. It does not forecast demand until sales
history exists.

Every generated marketing proposal starts in `PENDING_APPROVAL`. Editing draft
content is allowed while pending, but execution and publishing are out of scope
for this increment.

### Agent coordinator

`NearExpiryMarketingAgent` receives an actionable Idea 1 alert and product
economics. It calls `MarketingRetrievalTool`, `DiscountSimulationTool`, and an
injected `MarketingPlannerProvider`. The production provider runs a local
Qwen3-8B GGUF model through `llama-cpp-python`; tests use a deterministic
provider. The provider receives only tool outputs and must return a structured
plan containing a selected retrieved strategy, a selected valid discount, and
a controlled campaign angle. The coordinator validates all three values and
renders Vietnamese draft content from tool-owned facts before creating the
pending proposal.

## Initial sources

The reviewed seed corpus includes:

- ReFED retailer solutions and Retail Food Waste Action Guide;
- European Commission food-waste prevention recommendations;
- EBRD retailer roadmap;
- research on dynamic expiration-date markdowns and product salience;
- Circle K Vietnam CK Club and GS25 published campaign mechanisms;
- GS25 Vietnam membership and published promotion-rule cases.

These sources provide strategy evidence, not company policy. Exact discount
acceptance remains controlled by local deterministic policy.

## CLI

- `retail-ai knowledge-build`: fetch, parse, chunk, embed, and persist the
  reviewed corpus and manifest.
- `retail-ai knowledge-query`: run a Vietnamese or English query and print
  cited hits.
- `retail-ai marketing-demo`: choose a near-expiry alert, retrieve evidence,
  simulate discounts, generate a pending proposal, and prove it is not an
  executed action.

## Verification

- Generator economics are deterministic and preserve positive margins.
- Registry rejects unreviewed/malformed sources.
- Parser and chunker remove navigation noise and preserve headings/citations.
- Index round-trip returns correct source metadata.
- Discount simulation never returns a candidate below margin policy.
- Agent can only select strategies and discounts returned by tools.
- Proposal always starts `PENDING_APPROVAL` and has citation evidence.
- Existing Idea 1 and generator tests remain green.

### Semantic retrieval evaluation

The repository keeps a small reviewed Vietnamese/English query set with
expected relevant source IDs. A reproducible CLI runs each query against an
already-built index and writes a Markdown report containing the exact query,
ranked chunk citations and scores, plus hit-at-k totals. Tests use fixture
retrieval and never require a model or network; the implementation report also
records one real local BGE-M3/FAISS run and a hash baseline. The query set is an
MVP relevance smoke test, not a statistical claim about production quality.
