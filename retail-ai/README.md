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

## Build the reviewed marketing knowledge corpus

The marketing increment crawls a finite, reviewed allowlist; it does not crawl
links discovered on a page. The default registry includes public ReFED and EBRD
guidance, a Carrefour report, a European near-expiry awareness case, an
Edeka/Wasteless case, a registered pricing study, and published Circle K/GS25
campaign pages. Dunnhumby is not used. A source can optionally declare an
`include_headings` allowlist when a long page mixes the reviewed case with
unrelated material; the build fails if those headings disappear.

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai knowledge-build \
  --sources retail-ai/config/marketing_sources.json \
  --output retail-ai/data/knowledge \
  --embedding hash
```

The crawler sends an identifiable research user agent, uses HTTPS, a 30-second
timeout, a 25 MB response limit, rejection of redirects to unreviewed hosts,
and bounded exponential retries for `429` and transient `5xx` responses. A permanent `4xx`, empty response, malformed HTML/PDF,
or missing parser fails the whole staged build and preserves the last valid
output. Crawling, parsing, embedding, indexing, and manifest creation are
published as one atomic directory replacement. Each successful build stores:

- `raw/`: exact source snapshots for audit and re-parsing;
- `chunks.jsonl`: heading-aware chunks with URL, publisher, retrieval time,
  language, source type, publication date, and SHA-256 content hash;
- `manifest.json`: source/chunk counts, embedding provider, and hashes for raw,
  chunks, and index artifacts;
- `index.json` or `faiss-index/`: the selected local vector index.

For team reproducibility, the reviewed BGE-M3 `chunks.jsonl` and its HTML
source snapshots are committed. PDF snapshots, vector indexes, manifests,
model weights, caches, and the separate hash corpus remain local generated
artifacts and are gitignored. Review each site's terms and licensing before
redistributing or publishing the committed third-party HTML/content outside
this research repository.

The dependency-free `hash` embedding verifies the pipeline but provides only
lexical retrieval. For Vietnamese/English semantic retrieval, install the
optional local stack and rebuild:

```bash
python3 -m pip install -e 'retail-ai[rag]'
PYTHONPATH=retail-ai/src python3 -m retail_ai knowledge-build \
  --output retail-ai/data/knowledge --embedding bge-m3
```

`BAAI/bge-m3` is loaded lazily and the resulting normalized vectors are stored
in a local FAISS inner-product index. Tests do not install or download either
model or FAISS.

Query either index with a Vietnamese or English question:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai knowledge-query \
  --knowledge retail-ai/data/knowledge \
  --embedding hash \
  --query 'chiến lược cho thực phẩm còn hai ngày sử dụng' \
  --limit 5
```

Every result prints its score, stable chunk ID, original URL, and text. Source
material is strategy evidence; it never overrides the local margin policy.

Run the reviewed Vietnamese/English retrieval smoke test and preserve every
query, ranked citation, score, and hit/miss result in a report:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai retrieval-eval \
  --queries retail-ai/config/marketing_retrieval_queries.json \
  --knowledge retail-ai/data/knowledge \
  --embedding hash \
  --limit 5 \
  --report artifacts/marketing-retrieval-evaluation.md
```

Use `--embedding bge-m3` with a corpus built by the same embedding adapter for
the semantic evaluation. The reviewed query set is a reproducible MVP smoke
test, not a statistically representative production benchmark.

## Run the pending-approval marketing agent

The offline demo reuses the same alert, retrieval, discount, and proposal
services as the local-model path:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai marketing-demo \
  --input retail-ai/data/generated \
  --knowledge retail-ai/data/knowledge \
  --embedding hash \
  --planner deterministic \
  --report artifacts/marketing-rag-demo.md
```

The deterministic planner is solely a reproducible orchestration demo. To use a
local Qwen GGUF file, install `llama-cpp-python` with the appropriate CUDA build
for the machine and run `--planner qwen --model /absolute/path/model.gguf`.
Nothing in this repository downloads a model or asks for an API key.

The LLM receives only alert facts, retrieved chunks, and safe discount
candidates. It may choose only a returned chunk, a returned discount, and one
controlled campaign angle. It cannot generate customer-facing prose. The
coordinator renders the draft from tool-owned inventory and pricing facts, and
rejects any unreturned value or unknown angle. Pricing and margin calculations
never come from the LLM. Every proposal is created as `PENDING_APPROVAL`; this
increment contains no execution, publishing, notification, or
inventory-mutation path.

## Run grounded Qwen generation

The question-answering path keeps embedding, retrieval, and generation as
separate responsibilities: BGE-M3 embeds and retrieves evidence; a local Qwen
server writes an answer only from that evidence. The repository does not
download or commit model weights. The benchmark used the official
`Qwen/Qwen3-4B-GGUF` `Qwen3-4B-Q5_K_M.gguf` file with a CUDA llama.cpp server.

Start a local OpenAI-compatible server (example for the benchmark machine):

```bash
LD_LIBRARY_PATH=/path/to/llama.cpp/lib \
  /path/to/llama-server \
  --model retail-ai/models/Qwen3-4B-Q5_K_M.gguf \
  --host 127.0.0.1 --port 18080 \
  --ctx-size 8192 --gpu-layers 99 --flash-attn on \
  --parallel 1 --metrics --no-webui
```

Ask one grounded question using the same BGE-M3 corpus and service used by the
benchmark:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai rag-answer \
  --knowledge retail-ai/data/knowledge-bge-m3 \
  --embedding bge-m3 --limit 3 \
  --base-url http://127.0.0.1:18080 \
  --model-label Qwen3-4B-Q5_K_M \
  --language vi \
  --query 'Có case thực tế nào khuyến khích khách mua sản phẩm sữa gần hết hạn không?'
```

Reproduce the eight-query Vietnamese/English generation benchmark:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai generation-eval \
  --queries retail-ai/config/marketing_retrieval_queries.json \
  --knowledge retail-ai/data/knowledge-bge-m3 \
  --embedding bge-m3 --limit 3 \
  --base-url http://127.0.0.1:18080 \
  --model-label Qwen3-4B-Q5_K_M --timeout 180 \
  --hardware 'NVIDIA GeForce RTX 4060 8 GB' \
  --runtime-label 'llama.cpp b13129 CUDA 12.8; context 8192; GPU layers 99; flash attention on' \
  --report artifacts/marketing-generation-benchmark.txt
```

The provider uses deterministic decoding settings and `/no_think`. It requires
strict JSON, rejects unknown or invisible chunk IDs, and reconstructs URLs and
source metadata from trusted retrieval output rather than model text. The HTTP
transport accepts loopback hosts only. Retrieved pages are treated as untrusted
evidence, not instructions.

`expected-source citation` in the generated report is a smoke-test metric: it
checks that the answer cited at least one independently reviewed expected
source. It does not prove semantic correctness, complete citation coverage, or
business impact. The Vietnamese audit and exact raw answers are in
`artifacts/bao-cao-generation-qwen.txt` and
`artifacts/marketing-generation-benchmark.txt`.

## Viết bài quảng cáo cho hàng cận hạn

Trang web chạy trên máy cho nhân viên: chọn lô hàng, mô tả cách viết (hoặc để
trống), xem bài, chat để sửa, rồi duyệt.

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai.post_server
```

Mở `http://127.0.0.1:8100`.

### Agent quét kho

Nút **Quét kho ngay** ở đầu trang chạy cả vòng: quét kho, chọn tối đa
`scan_batch_size` lô (mặc định 5) gấp và nhiều hàng nhất, soạn và kiểm tra bài
cho từng lô, rồi xếp vào hàng chờ duyệt. Nhân viên bấm vào bài trong hàng chờ để
xem, sửa và duyệt. Agent không tự đăng gì. Lô đã có bài nháp thì lần quét sau bỏ
qua. Bài dùng kiểu viết đang chọn ở mục 2 và 3. Code: `post_agent.py`.

### Dữ liệu theo ngày hôm nay

Số ngày còn hạn tính theo `as_of` của dữ liệu, không theo ngày trên máy; khác
ngày thì trang hiện cảnh báo vàng. Sinh dữ liệu cho hôm nay vào thư mục
`data/demo` (không đưa lên git) rồi chạy với dữ liệu đó:

```bash
sed "s/\"as_of\": \"[0-9-]*\"/\"as_of\": \"$(date +%F)\"/" retail-ai/config/settings.json > /tmp/settings.today.json
PYTHONPATH=retail-ai/src python3 -m retail_ai generate --config /tmp/settings.today.json --output retail-ai/data/demo
PYTHONPATH=retail-ai/src python3 -m retail_ai.post_server --input retail-ai/data/demo
```

| Bước | File |
|---|---|
| Chọn lô còn 1-3 ngày, tính mức giảm | `post_facts.py` |
| AI (hoặc mẫu có sẵn) viết bài | `post_writer.py` |
| Kiểm tra số liệu, từ cấm | `post_check.py` |
| Viết lại khi lỗi, chat sửa, duyệt | `post_workflow.py` |
| Agent quét kho, hàng chờ duyệt | `post_agent.py` |
| Trang web | `post_server.py`, `post_web.html` |

Nhân viên chọn được giọng văn mượn từ: WinMart, GS25, Bách Hóa Xanh,
Kingfoodmart, Circle K, 7-Eleven. Bài chỉ mượn cách viết, luôn ghi tên cửa hàng
của mình; bài có tên chuỗi sẽ bị bước kiểm tra chặn. Giọng văn và bài mẫu nằm ở
`config/store_formats.json`, sửa file này rồi khởi động lại là đổi được format.
Không muốn theo mẫu thì bấm "Tự mô tả" và tả kiểu viết của mình.


AI không tự gõ số: nó viết `{gia_giam}`, `{hsd}`... và hệ thống điền từ kho.
Cấu hình cửa hàng, nhóm khách, từ cấm, mức giảm nằm ở `config/post_writer.json`.

### Bật AI

Key do người quản lý hệ thống đặt một lần trên máy chủ; nhân viên dùng trang
không cần biết đến key. Chép `retail-ai/.env.example` thành `retail-ai/.env`,
điền `AI_API_KEY`, `AI_BASE_URL`, `AI_MODEL`, rồi khởi động lại. File `.env`
không được đưa lên git.

Không có key thì trang dùng mẫu có sẵn: chỉ hiểu "ngắn gọn", "vui vẻ",
"mặc định", và bỏ qua bước AI soát bài.

Cũng có thể gọi thẳng Claude:

```bash
pip install anthropic
export ANTHROPIC_API_KEY=...
PYTHONPATH=retail-ai/src python3 -m retail_ai.post_server --writer claude
```

Hoặc dùng model Qwen chạy local (llama-server như phần trên): `--writer qwen`.

Chưa có: tự đăng lên Facebook. Bài đã duyệt được lưu ở `data/posts/`.
