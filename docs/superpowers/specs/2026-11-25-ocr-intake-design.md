# FridgeWise OCR Intake (Phase 1) — Technical Architecture & Design Specification

- **Ngày lập:** `2026-11-25`
- **Trạng thái:** Approved scope — chờ review tài liệu trước khi thực thi Implementation Plan
- **Phạm vi:** Phân hệ OCR & Food Intake Pha 1 (Màn `#11`–`#15`: Receipt & Product Label Capture → Gemini AI Extraction → Deterministic Audit & Catalog Matching → Review 3 tầng → Atomic `confirm_scan` → Scan History)
- **Tài liệu liên quan:**
  - Product & UX: [`docs/features/F11-F15-ocr-intake-prd.md`](../../features/F11-F15-ocr-intake-prd.md)
  - Kế hoạch triển khai: [`docs/superpowers/plans/2026-11-25-ocr-intake-phase1.md`](../plans/2026-11-25-ocr-intake-phase1.md)
  - Hợp đồng hiện hữu: [`docs/DATA_MODEL.md`](../../DATA_MODEL.md), [`docs/API_CONTRACTS.md`](../../API_CONTRACTS.md), [`docs/DECISIONS.md`](../../DECISIONS.md), [`backend/openapi.yaml`](../../../backend/openapi.yaml)

---

## 1. Kiến trúc tổng thể & Ranh giới trách nhiệm

### 1.1. Sơ đồ luồng end-to-end

```mermaid
sequenceDiagram
  actor User
  participant App as Android (:app feature/intake)
  participant Storage as Supabase Storage (receipts)
  participant API as Express Backend (/api/v1)
  participant Gemini as Gemini REST API (Primary -> Fallback)
  participant DB as Supabase PostgreSQL (RLS + RPC)

  User->>App: Chụp 1-4 đoạn (ML Kit Scanner) hoặc chọn ảnh/screenshot
  App->>App: ReceiptImageProcessor (xoay EXIF, maxWidth=1600px JPEG)
  App->>App: Sinh scanId = UUID v4
  loop Mỗi ảnh i = 1..N (N <= 4)
    App->>Storage: PUT receipts/{fridgeId}/{scanId}/page_0i.jpg (User JWT)
  end
  App->>API: POST /api/v1/fridges/{fridgeId}/scans (id, source_type, bill_storage_paths)
  API->>DB: INSERT public.scans (status='UPLOADED', User JWT -> RLS)
  API-->>App: 201 ScanRecord

  App->>API: POST /api/v1/scans/{scanId}/process
  API->>DB: Kiểm daily quota (<= 20/fridge/24h) + Atomic claim PATCH status IN (UPLOADED,FAILED) -> PROCESSING
  API->>Storage: GET từng ảnh trong bill_storage_paths (validate prefix {fridgeId}/{scanId}/)
  API->>Gemini: generateContent(prompt + 1..4 inlineData, responseSchema, thinkingLevel=MINIMAL)
  alt Primary 429/503/timeout
    API->>Gemini: Fallback sang GEMINI_MODEL_FALLBACK (gemini-3.5-flash)
  end
  Gemini-->>API: Structured JSON (raw_name, normalized_name, qty, pack, price, discount)
  API->>API: OcrAuditService + OcrCatalogMatcherService (dùng catalog cache từ DB)
  API->>DB: DELETE scan_items cũ (nếu retry) + INSERT scan_items mới + PATCH scans -> NEEDS_REVIEW
  API-->>App: 200 ScanReviewResult (3 tầng items + đối soát tổng)

  opt User chỉnh sửa dòng trên màn Review
    App->>API: GET /api/v1/ingredients?q=... (khi đổi nguyên liệu)
    App->>API: PATCH /api/v1/scans/{scanId}/items/{itemId}
    API->>DB: Tính lại qty_base/conversion_status + UPDATE scan_items + cập nhật receipt_line_total_vnd
    API-->>App: 200 ScanItem
  end

  User->>App: Bấm "Xác nhận nhập X món vào tủ"
  App->>API: POST /api/v1/scans/{scanId}/confirm (Header: Idempotency-Key)
  API->>DB: RPC public.confirm_scan(p_scan_id, p_idempotency_key)
  DB-->>API: { scan_id, created_food_ids, created_count }
  API-->>App: 200 ConfirmScanResult
```

### 1.2. Nguyên tắc kiến trúc bất biến
1. **Không có `service_role` key trong luồng nghiệp vụ thông thường:** Express xác minh JWT (`authMiddleware`), sau đó chuyển tiếp đúng `Authorization: Bearer <user_jwt>` sang Supabase PostgREST, Storage và RPC để bảo toàn toàn bộ RLS Policies hiện có (đã xác minh `scans_update_writer` và `scan_items_*_writer` cho phép `OWNER`/`EDITOR` chuyển `UPLOADED ↔ PROCESSING ↔ NEEDS_REVIEW | FAILED | CANCELLED` và chặn tự set `CONFIRMED`).
2. **LLM chỉ trích xuất — Code quyết định 100% nghiệp vụ:**
   - Gemini tuyệt đối không tự sinh `ingredient_id`, không tự bịa `expiry_date` cho hóa đơn, không tự sửa số mờ, không tự gán `location`.
   - `OcrAuditService` và `OcrCatalogMatcherService` xử lý hoàn toàn deterministic và có unit test bao phủ.
3. **Không dùng database local trên Android (không Room/SQLite):** mọi trạng thái draft `scans` / `scan_items` lưu trực tiếp trên Supabase PostgreSQL.
4. **Dọn gọn code thừa từ giai đoạn spike:** gỡ `backend/src/repositories/ocr/azureOcr.provider.ts`, thư mục `backend/benchmarks/ocr/` và các test/script chỉ phục vụ Azure/benchmark; giữ nguyên 4 module cốt lõi đã pass test (`ocr.model.ts`, `geminiOcr.provider.ts`, `ocrAudit.service.ts`, `ocrCatalogMatcher.service.ts`).

---

## 2. Thiết kế Database Migration (`20261125000006_ocr_intake_phase1.sql`)

Migration chỉ mang tính **bổ sung (additive)** trên `public.scans` và `public.scan_items`, không thay đổi chữ ký của `public.confirm_scan` hay cấu trúc `public.foods` / `public.stock_events`.

### 2.1. Thay đổi trên `public.scans`

| Cột mới | Kiểu dữ liệu | Mặc định & Ràng buộc | Mục đích |
|---|---|---|---|
| `bill_storage_paths` | `text[]` | `NOT NULL DEFAULT '{}'::text[]`, `CHECK (cardinality(bill_storage_paths) <= 4)` | Lưu danh sách đường dẫn ảnh theo đúng thứ tự trang (1–4 ảnh cho hóa đơn dài). `bill_storage_path` cũ luôn được đồng bộ bằng `bill_storage_paths[1]` để tương thích ngược. |
| `purchased_at` | `timestamptz` | `NULL` | Ngày mua hàng ở cấp hóa đơn trích xuất từ bill, phục vụ hiển thị ở `ScanHistory` và mặc định kế thừa xuống `scan_items.purchased_at`. |

**Index bổ sung trên `public.scans`:**
- `idx_scans_fridge_quota ON public.scans (fridge_id, created_at DESC) WHERE status IN ('PROCESSING', 'NEEDS_REVIEW', 'CONFIRMED', 'FAILED')` — tăng tốc kiểm tra hạn mức quét 24 giờ theo `fridge_id`.

### 2.2. Thay đổi trên `public.scan_items`

| Cột mới | Kiểu dữ liệu | Mặc định & Ràng buộc | Mục đích |
|---|---|---|---|
| `skip_reason` | `text` | `NULL`, `CHECK (skip_reason IS NULL OR skip_reason IN ('NON_FOOD', 'BAG_OR_FEE', 'DISCOUNT_LINE', 'USER_SKIPPED'))` | Giải thích lý do dòng bị bỏ qua trong mục thu gọn *"Đã loại bỏ"* trên màn Review. |
| `audit_flags` | `text[]` | `NOT NULL DEFAULT '{}'::text[]`, `CHECK (audit_flags <@ ARRAY['MATH_MISMATCH','MISSING_QTY','MISSING_UNIT','DECIMAL_SHIFT_SUSPECT','DECIMAL_SHIFT_CORRECTED','OVERLAP_SUSPECT','RECEIPT_TOTAL_MISMATCH','UNMATCHED_INGREDIENT']::text[])` | Danh sách cờ kiểm toán deterministic giải thích vì sao dòng được đưa vào tầng *"Cần kiểm tra"*. |

**Ràng buộc nhất quán bổ sung:**
- `chk_scan_items_skip_reason_status`: `CHECK (skip_reason IS NULL OR review_status = 'SKIPPED')` — khi user khôi phục một dòng `SKIPPED` về `PENDING`/`APPROVED`, bắt buộc xóa `skip_reason = NULL`.

### 2.3. Kiểm tra tương thích RLS & Storage Policy hiện hữu
- `supabase/migrations/20261118000003_rls_and_storage_policies.sql`:
  - `receipts_insert_writer` / `receipts_select_member` / `receipts_delete_writer` kiểm tra `(storage.foldername(name))[1]::uuid` là `fridge_id` → **đã tương thích 100%** với nhiều file cùng prefix `<fridge_id>/<scan_id>/page_01.jpg`, `page_02.jpg`...
  - `scans_update_writer` cho phép `OWNER`/`EDITOR` update mọi cột khi `status <> 'CONFIRMED'` và `NEW.status IN ('UPLOADED','PROCESSING','NEEDS_REVIEW','FAILED','CANCELLED')`.
  - `scan_items_*_writer` cho phép `INSERT`/`UPDATE`/`DELETE` khi `scans.status IN ('UPLOADED','PROCESSING','NEEDS_REVIEW')`.
  - `confirm_scan(p_scan_id, p_idempotency_key)` chỉ lọc `WHERE review_status = 'APPROVED'` → các dòng `SKIPPED` (non-food/túi) hoàn toàn không tạo bản ghi trong `foods`.

---

## 3. Thiết kế AI Extraction & Cấu hình Gemini (`backend/`)

### 3.1. Biến môi trường (`backend/src/config/env.ts`)

| Biến môi trường | Kiểu (Zod) | Mặc định | Ghi chú |
|---|---|---|---|
| `GEMINI_API_KEY` | `string` optional (bắt buộc khi bật OCR routes) | `undefined` | Truyền qua HTTP header `x-goog-api-key`, không bao giờ gắn vào URL query string |
| `GEMINI_MODEL_PRIMARY` | `string` | `gemini-3.6-flash` | Model chính (đã kiểm chứng ổn định, hỗ trợ `MINIMAL`, 0 thinking tokens) |
| `GEMINI_MODEL_FALLBACK` | `string` optional | `gemini-3.5-flash` | Model dự phòng khi primary gặp `429`/`503`/timeout |
| `GEMINI_THINKING_LEVEL` | `'MINIMAL' \| 'LOW' \| 'MEDIUM' \| 'HIGH'` | `MINIMAL` | Tự động nâng lên `LOW` nếu người vận hành cấu hình model 3.7/3.8 không hỗ trợ `MINIMAL` |
| `GEMINI_THINKING_BUDGET` | `number` optional | `undefined` | Chỉ dùng nếu vận hành trên dòng Gemini 2.5 |
| `OCR_PROVIDER_TIMEOUT_MS` | `number` (`5000..60000`) | `25000` | Timeout cho mỗi lần gọi model (tổng Primary + Fallback tối đa ~45s) |
| `OCR_DAILY_QUOTA_PER_FRIDGE` | `number` (`1..500`) | `20` | Giới hạn số lượt gọi `process` trong 24 giờ cho mỗi tủ lạnh |
| `OCR_MAX_IMAGES_PER_SCAN` | `number` (`1..4`) | `4` | Số trang tối đa trong 1 hóa đơn dài |
| `OCR_CATALOG_CACHE_TTL_MS` | `number` (`10000..3600000`) | `300000` (5 phút) | Thời gian giữ cache catalog in-memory trên Express |

### 3.2. `FallbackOcrProvider` (Composite Decorator trên `OcrProvider`)
- Bọc danh sách `[primaryProvider, fallbackProvider]`.
- `GeminiOcrProvider` thực hiện tối đa `maxRetries = 1` với backoff `1000ms` cho lỗi tạm thời (`429`, `503`, `AbortError`).
- Nếu Primary vẫn thất bại vì lỗi hạ tầng (`429`, `503`, `5xx`, timeout, mạng), `FallbackOcrProvider` lập tức chuyển sang Fallback (`gemini-3.5-flash`) và gắn cảnh báo `fallback_from=<primary_model>` vào `warnings`.
- Nếu lỗi là `400` / `401` / `403` (lỗi cấu hình hoặc payload sai) → không fallback mù quáng, ném lỗi ngay.

### 3.3. Hợp đồng Prompt & Structured Output Schema
- Gửi `temperature: 0`, `responseMimeType: 'application/json'`, `responseSchema` chặt chẽ (đã định nghĩa trong [`geminiOcr.provider.ts`](../../../backend/src/repositories/ocr/geminiOcr.provider.ts)).
- Quy tắc bắt buộc đã kiểm chứng qua live smoke test:
  1. `raw_name`: chép nguyên văn trên bill (không tự sửa lỗi hay viết đầy đủ trong `raw_name`).
  2. `normalized_name`: phục hồi dấu tiếng Việt, giải nghĩa viết tắt bán lẻ (`ST TT VNM K.DUONG` → `Sữa tươi không đường`), bỏ SKU/thương hiệu.
  3. Tách rõ `purchase_qty`/`purchase_unit` (số lượng mua) khỏi `pack_qty`/`pack_unit` (quy cách in trên bao bì: `1L`, `400g`, `10 quả`, `4x100g`).
  4. Gộp dòng giảm giá gắn món (WiN `-20%`, KM trực tiếp) vào `line_discount_vnd` (>= 0) và `line_total_vnd` là giá ròng (>= 0). Nếu chân bill chỉ in lại tổng của các `line_discount_vnd` đã trừ ở trên, đặt `receipt_discount_vnd = 0`.
  5. `purchased_at` chuẩn hóa về `YYYY-MM-DD` (hỗ trợ cả `YYYY-MM-DDTHH:mm:ss` và `DD/MM/YYYY`).
  6. Khi `sourceType === 'RECEIPT'`: ép cứng `expiry_date = null`, `manufactured_at = null`.
  7. Khi `images.length > 1`: hợp nhất danh sách theo thứ tự từ trên xuống dưới và khử trùng 1–2 dòng chồng lấn ở mép tiếp giáp.

---

## 4. Thiết kế Deterministic Audit, Unit Resolver & Recipe-Aware Catalog Engine

### 4.1. `OcrAuditService` (Logic bất biến đã triển khai & mở rộng)
1. **Đối soát tổng bill (`receiptLineTotalVnd`, `reconciliationDeltaVnd`):**
   - Tính `receiptLineTotalVnd = SUM(line.lineTotalVnd)` trên **TẤT CẢ** các dòng (gồm cả `NON_FOOD` và `BAG_OR_FEE` ở trạng thái `SKIPPED`).
   - **Chống trừ đúp giảm giá footer (WinMart guard):** nếu `rawReceiptDiscountVnd > 0`, `SUM(lineDiscountVnd) > 0`, `|rawReceiptDiscountVnd - SUM(lineDiscountVnd)| <= 100` và `|receiptLineTotalVnd - receiptTotalVnd| <= 1000` → đặt `effectiveReceiptDiscountVnd = 0`.
   - `reconciliationDeltaVnd = receiptLineTotalVnd - effectiveReceiptDiscountVnd - targetTotalVnd`. Nếu `|delta| > 1000 VND` → gắn `RECEIPT_TOTAL_MISMATCH`.
2. **Kiểm toán từng dòng & Lệch dấu phẩy cân ký (`10 / 100 / 1000`):**
   - Sai số cho phép: `tolerance = max(100, round(0.01 * expectedGross))`.
   - Khi `|expectedNet - lineTotalVnd| > tolerance`: kiểm tra chia `purchaseQty` cho `10`, `100`, `1000`.
     - **Chỉ tự sửa** khi có **duy nhất 1 hệ số** khớp dòng **VÀ** tổng hóa đơn khớp (`receiptBalances === true`) → cập nhật `qtyDisplay`, gắn cờ `DECIMAL_SHIFT_CORRECTED` (**vẫn giữ `PENDING`** để người dùng thấy rõ).
     - Mọi trường hợp còn lại → giữ nguyên số gốc, gắn `DECIMAL_SHIFT_SUSPECT` + `MATH_MISMATCH`.
3. **Phát hiện nghi ngờ trùng mép bill nhiều trang:**
   - Nếu `pagesProcessed > 1` **và** `!receiptBalances`: mọi dòng có cùng cặp `(normalizeAccentless(rawName), lineTotalVnd)` xuất hiện `>= 2` lần đều bị gắn cờ `OVERLAP_SUSPECT` và đẩy sang `PENDING`.
4. **Quy đổi đơn vị cơ sở (`resolveBaseQuantity`) — dùng bảng `public.unit_conversions`:**
   - Giữ phân biệt hoa/thường cho `'M'` (`15 ml`) vs `'m'` (`5 ml`); chuẩn hóa alias metric (`gr`/`gam`/`gram` → `g`, `l`/`lit` → `lít`, `qua` → `quả`).
   - **Nhánh A (Trực tiếp):** `0.356 kg` → `qtyBase = 356`, `baseUnit = 'g'`, `conversionStatus = 'EXACT'`.
   - **Nhánh B (Quy cách đóng gói):** đơn vị mua thuộc nhóm bao bì (`hộp`, `chai`, `lon`, `gói`, `túi`, `vỉ`, `lốc`, `khay`, `bịch`, `thùng`, `hũ`, `tuýp`) **và** có `packQty > 0`, `packUnit` đổi được → `qtyBase = qtyDisplay * packQty * factor` (vd `2 hộp × 1 lít` → `2000 ml EXACT`; `1 vỉ × 10 quả` → `10 pcs EXACT`).
   - **Nhánh C (Không quy đổi được):** vd `1 bó` → `qtyBase = null`, `baseUnit = null`, `conversionStatus = 'UNKNOWN'` (thỏa tuyệt đối SQL CHECK `(conversion_status = 'UNKNOWN') = (qty_base IS NULL)`).
5. **Cổng tự duyệt 4 điều kiện (`AUTO-APPROVED`):**
   - `lineType !== 'FOOD'` → `reviewStatus = 'SKIPPED'`, `skipReason = lineType`.
   - `lineType === 'FOOD'` → `reviewStatus = 'APPROVED'` **CHỈ KHI** đạt đủ 4 điều kiện:
     1. `matchStatus === 'AUTO_MATCHED'`
     2. `qtyDisplay !== null && qtyDisplay > 0`
     3. `unitDisplay !== null`
     4. `auditFlags.length === 0`
   - Thiếu bất kỳ điều kiện nào → `reviewStatus = 'PENDING'`.

### 4.2. `OcrCatalogMatcherService` & `SupabaseCatalogRepository` (Runtime Cache)
- Khi Express xử lý OCR hoặc tìm nguyên liệu, `SupabaseCatalogRepository` nạp dữ liệu catalog read-only từ 4 bảng Supabase (`ingredients WHERE is_active = true`, `ingredient_aliases WHERE is_approved = true`, `unit_conversions`, và đếm `recipe_ingredients.ingredient_id`) qua PostgREST bằng JWT user hợp lệ đầu tiên và lưu cache in-memory với TTL `OCR_CATALOG_CACHE_TTL_MS` (5 phút), dùng in-flight promise deduplication để không gọi trùng lúc cold start.
- Thuật toán matching 3 tầng (đã viết & kiểm chứng với `data/cleaned/`):
  1. **Exact canonical** (có dấu / không dấu) + **Recipe-Aware Promotion:** nếu bản exact có `recipeCount === 0` (vd `"Cà chua beef"`, `"Khoai tây đông lạnh"`) nhưng tồn tại nguyên liệu cha là tập con token có `recipeCount > 0` và điểm BM25 `>= 10` (vd `"Cà chua"` [33], `"Khoai tây"` [nhiều công thức]) → gán `ingredientId` về nguyên liệu cha có công thức trong khi giữ tên hiển thị cụ thể.
  2. **Exact alias** (`confidence >= 0.90`).
  3. **Dual-field BM25 + Coverage Reranker + Char 3-gram Dice fallback + Recipe tie-break boost (`0..12%`):**
     - Chống short-word hijack (`"Phi lê ức gà"` không bị match `"Lê"`).
     - Nới `minMarginRatio (1.12x)` cho cặp cha/con cùng tập token (`"Thịt ba chỉ heo"` vs `"Thịt ba chỉ"`) khi điểm `>= 8.4`.
- **Gợi ý `location` hoàn toàn deterministic** (`suggestLocationByCategory` trên chuỗi ASCII không dấu): từ khóa đông lạnh → `FREEZER`; nhóm gia vị/ngũ cốc/đồ khô/mì khô → `PANTRY`; mặc định → `FRIDGE`.

---

## 5. Đặc tả API & Hợp đồng HTTP (Cập nhật `backend/openapi.yaml`)

Mọi endpoint nằm dưới prefix `/api/v1`, yêu cầu `Authorization: Bearer <supabase_jwt>`, phản hồi theo envelope chuẩn `{ "success": true, "data": ..., "meta"?: ... }` / `{ "success": false, "error": { "code", "message", "details"?, "requestId" } }`.

### 5.1. Danh sách 7 endpoints

| # | Method & Path | Vai trò | Mục đích & Hành vi chính |
|---|---|---|---|
| 1 | `POST /api/v1/fridges/{fridge_id}/scans` | `OWNER`, `EDITOR` | Tạo bản ghi `scans` ở trạng thái `UPLOADED`. Validate `id` (UUID), `source_type`, `bill_storage_paths` (`1..4` path, mỗi path bắt buộc khớp `^{fridge_id}/{id}/[A-Za-z0-9._-]+$`). Tự gán `bill_storage_path = bill_storage_paths[0]`. Trả `201 Created` (`ScanRecord`). |
| 2 | `POST /api/v1/scans/{scan_id}/process` | `OWNER`, `EDITOR` | Khóa atomic `status IN ('UPLOADED','FAILED') → 'PROCESSING'` (nếu đang `PROCESSING` hoặc `CONFIRMED`/`NEEDS_REVIEW` → `409 CONFLICT` với `details.reason`: `SCAN_ALREADY_PROCESSING` / `SCAN_INVALID_STATUS`). Kiểm tra quota 24h (`<= OCR_DAILY_QUOTA_PER_FRIDGE`, vượt → `429 RATE_LIMITED`). Tải 1–4 ảnh từ Storage (kiểm MIME + max 10 MB/ảnh). Gọi `FallbackOcrProvider` → `OcrAuditService`. Nếu 0 dòng trích xuất được: cập nhật DB `status = 'FAILED'`, `error_message = 'NO_ITEMS_DETECTED'` và trả `200 OK` (`ScanReviewResult` với `status = 'FAILED'`). Nếu lỗi upstream Gemini / timeout: cập nhật DB `status = 'FAILED'` và trả `503 SERVICE_UNAVAILABLE`. Khi thành công: xóa `scan_items` cũ (nếu retry từ `FAILED`), insert `scan_items` mới, update `scans` (`status='NEEDS_REVIEW'`, `merchant`, `purchased_at`, `receipt_*_vnd`, `ocr_version`), trả `200 ScanReviewResult`. |
| 3 | `GET /api/v1/scans/{scan_id}` | `OWNER`, `EDITOR`, `VIEWER` | Lấy chi tiết `scans` + mảng `scan_items` sắp theo `line_number ASC` + tính `reconciliation_delta_vnd` và thống kê đếm (`pending_count`, `approved_count`, `skipped_count`). Trả `200 ScanReviewResult`. |
| 4 | `PATCH /api/v1/scans/{scan_id}/items/{item_id}` | `OWNER`, `EDITOR` | Sửa từng dòng khi `scans.status = 'NEEDS_REVIEW'`. Chấp nhận cả partial patch lẫn full editable snapshot (`null` xóa rõ ràng `ingredient_id` / `expiry_date` / `skip_reason`). Cho phép cập nhật: `name`, `ingredient_id` (nullable), `qty_display`, `unit_display`, `expiry_date` (nullable), `expiry_source` (`USER_INPUT`/`LABEL`/`NONE`), `location`, `price_vnd`, `review_status` (`PENDING`/`APPROVED`/`SKIPPED`), `skip_reason` (nullable). **Logic server:** nếu đổi `ingredient_id` → set `match_status = ingredient_id ? 'USER_MATCHED' : 'UNMATCHED'`; nếu đổi `qty_display`/`unit_display`/`ingredient_id` → **tính lại `qty_base`, `base_unit`, `conversion_status`** bằng `unit_conversions`; nếu set `review_status = 'APPROVED'` mà thiếu `qty_display > 0` hoặc `unit_display` → trả `400 VALIDATION_ERROR`; nếu set `review_status = 'APPROVED'` hoặc `'PENDING'` → tự xóa `skip_reason = null` và gỡ các cờ `audit_flags` đã được khắc phục; cập nhật lại `scans.receipt_line_total_vnd`. Trả `200 ScanItem`. |
| 5 | `POST /api/v1/scans/{scan_id}/confirm` | `OWNER`, `EDITOR` | Yêu cầu header `Idempotency-Key` (`1..128` ký tự). Gọi RPC `public.confirm_scan(p_scan_id, p_idempotency_key)` bằng User JWT. Map lỗi SQL (`SCAN_ALREADY_CONFIRMED`, `SCAN_INVALID_STATUS`, `SCAN_HAS_PENDING_ITEMS`, `INVALID_SCAN_ITEM_QUANTITY`, `IDEMPOTENCY_KEY_CONFLICT`) sang `409`/`400` kèm `details.reason`. Trả `200 ConfirmScanResult`. |
| 6 | `POST /api/v1/scans/{scan_id}/cancel` | `OWNER`, `EDITOR` | Chuyển `scans.status` từ `UPLOADED` / `NEEDS_REVIEW` / `FAILED` → `CANCELLED` (chặn nếu `CONFIRMED` hoặc `PROCESSING` → `409 CONFLICT`), giữ lịch sử theo schema v1. Trả `200 ScanRecord`. |
| 7 | `GET /api/v1/fridges/{fridge_id}/scans` & `GET /api/v1/ingredients` | `OWNER`, `EDITOR`, `VIEWER` | - `GET /fridges/{fridge_id}/scans?status=&cursor=&limit=20`: lịch sử quét theo `created_at DESC, id DESC`, trả `ScanRecord[]` + `meta.next_cursor`.<br>- `GET /ingredients?q=<text>&limit=15`: tìm nguyên liệu tiếng Việt có dấu & không dấu trên `SupabaseCatalogRepository` (xếp hạng theo exact → prefix → trigram/BM25 + `recipe_count DESC`), trả `[{ id, name, category, base_unit, recipe_count }]`. |

### 5.2. Ví dụ JSON Response `ScanReviewResult`

```json
{
  "success": true,
  "data": {
    "id": "8ec086a0-d4ac-4802-99a1-02ed3d2b51bb",
    "fridge_id": "88ea1fa1-d04d-472b-9138-0600b2ffcae2",
    "source_type": "RECEIPT",
    "status": "NEEDS_REVIEW",
    "bill_storage_path": "88ea1fa1-d04d-472b-9138-0600b2ffcae2/8ec086a0-d4ac-4802-99a1-02ed3d2b51bb/page_01.jpg",
    "bill_storage_paths": [
      "88ea1fa1-d04d-472b-9138-0600b2ffcae2/8ec086a0-d4ac-4802-99a1-02ed3d2b51bb/page_01.jpg"
    ],
    "merchant": "Bách hóa XANH",
    "purchased_at": "2026-11-20T00:00:00Z",
    "receipt_subtotal_vnd": 146104,
    "receipt_discount_vnd": 0,
    "receipt_line_total_vnd": 146104,
    "receipt_total_vnd": 146104,
    "reconciliation_delta_vnd": 0,
    "ocr_version": "gemini:gemini-3.6-flash",
    "error_message": null,
    "created_at": "2026-11-25T15:00:00Z",
    "summary": {
      "total_items": 6,
      "pending_count": 1,
      "approved_count": 3,
      "skipped_count": 2
    },
    "items": [
      {
        "id": "3f9a1c10-5c1f-4d1c-8c1e-001122334455",
        "line_number": 1,
        "ingredient_id": "82de1a34-cd5f-497a-b5c8-95570fe5a6f6",
        "ingredient_name": "Thịt ba chỉ heo",
        "raw_name": "Thịt ba chỉ heo (NK)",
        "name": "Thịt ba chỉ heo",
        "qty_display": 0.356,
        "unit_display": "kg",
        "qty_base": 356,
        "base_unit": "g",
        "conversion_status": "EXACT",
        "expiry_date": null,
        "expiry_source": "NONE",
        "purchased_at": "2026-11-20T00:00:00Z",
        "location": "FRIDGE",
        "unit_price_vnd": 159000,
        "price_vnd": 56604,
        "source_type": "RECEIPT",
        "match_status": "AUTO_MATCHED",
        "review_status": "APPROVED",
        "skip_reason": null,
        "audit_flags": [],
        "confidence_score": 0.95
      }
    ]
  }
}
```

### 5.3. Ma trận mã lỗi nghiệp vụ OCR

| HTTP | `error.code` | `details.reason` | Khi nào xảy ra |
|---:|---|---|---|
| 400 | `VALIDATION_ERROR` | `INVALID_STORAGE_PATH` / `INVALID_SCAN_ITEM_QUANTITY` | Path không thuộc `{fridge_id}/{scan_id}/`, vượt 4 ảnh, duyệt `APPROVED` khi thiếu số lượng/đơn vị |
| 401 | `UNAUTHORIZED` | — | Thiếu hoặc hết hạn Supabase JWT |
| 403 | `FORBIDDEN` | — | User là `VIEWER` hoặc không thuộc `fridge_id` |
| 404 | `NOT_FOUND` | `SCAN_NOT_FOUND` / `SCAN_ITEM_NOT_FOUND` | Scan hoặc item không tồn tại hoặc bị ẩn bởi RLS |
| 409 | `CONFLICT` | `SCAN_ALREADY_PROCESSING` / `SCAN_ALREADY_CONFIRMED` / `SCAN_INVALID_STATUS` / `SCAN_HAS_PENDING_ITEMS` / `IDEMPOTENCY_KEY_CONFLICT` | Xung đột state hoặc bấm confirm khi còn dòng `PENDING` |
| 413 | `PAYLOAD_TOO_LARGE` | `IMAGE_TOO_LARGE` | Ảnh trong Storage vượt 10 MB |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | `UNSUPPORTED_IMAGE_FORMAT` | Magic bytes không phải JPEG/PNG/WebP |
| 429 | `RATE_LIMITED` | `SCAN_DAILY_QUOTA_EXCEEDED` | Tủ lạnh vượt `OCR_DAILY_QUOTA_PER_FRIDGE` lượt/24h |
| 503 | `SERVICE_UNAVAILABLE` | `OCR_PROVIDER_UNAVAILABLE` | Cả Gemini Primary & Fallback đều lỗi sau retry (hoặc thiếu `GEMINI_API_KEY` trên server) |
| 503 | `SERVICE_UNAVAILABLE` | `OCR_PROVIDER_TIMEOUT` | Quá thời gian chờ xử lý OCR ở upstream |

*(Toàn bộ mã lỗi bám sát tập `ERROR_CODES` trong [`backend/src/utils/appError.ts`](../../../backend/src/utils/appError.ts) và Error Contract trong [`docs/API_CONTRACTS.md`](../../API_CONTRACTS.md#L75-L86).)*

---

## 6. Thiết kế Android (`:app` — Kotlin, Jetpack Compose, Hilt)

### 6.1. Thư viện bổ sung trong `gradle/libs.versions.toml`
- `supabase-storage` (`io.github.jan-tennert.supabase:storage-kt`, dùng chung `supabase-bom = 3.5.0`) — upload ảnh vào private bucket `receipts` và tạo signed URL xem lại ảnh bill.
- `mlkit-document-scanner` (`com.google.android.gms:play-services-mlkit-document-scanner`, bản ổn định `16.0.0-beta1` hoặc bản mới nhất tương thích compileSdk 37) — chụp hóa đơn 1–4 đoạn có sẵn crop/flatten/enhance.
- `androidx-exifinterface` (`androidx.exifinterface:exifinterface`) — đọc hướng ảnh EXIF tránh gửi ảnh bill nằm ngang.
- `camerax-core`, `camerax-camera2`, `camerax-lifecycle`, `camerax-view` — fallback nhẹ chỉ kích hoạt nếu thiết bị thiếu Google Play Services.

### 6.2. Cấu trúc package `feature/intake/` & `domain/` / `data/`

```text
app/src/main/kotlin/com/fridgewise/app/
├── domain/
│   ├── model/
│   │   └── ScanModels.kt                 # ScanSourceType, ScanStatus, FoodLocation, ScanAuditFlag,
│   │                                     # ScanSkipReason, ScanItem, ScanReview, ScanHistoryEntry,
│   │                                     # IngredientOption, ConfirmScanResult
│   ├── repository/
│   │   └── ScanRepository.kt             # uploadAndProcessScan, retryProcessScan, getScan,
│   │                                     # updateScanItem, confirmScan, cancelScan,
│   │                                     # listScanHistory, searchIngredients, getReceiptImageUrls
│   └── usecase/
│       └── ScanUseCases.kt               # StartReceiptScanUseCase, RetryScanUseCase, GetScanReviewUseCase,
│                                         # UpdateScanItemUseCase, ConfirmScanUseCase, CancelScanUseCase,
│                                         # ListScanHistoryUseCase, SearchIngredientsUseCase
├── data/
│   ├── remote/
│   │   ├── ScanApiService.kt             # Retrofit interface (dùng @OcrHttpClient timeout 60s)
│   │   ├── dto/ScanDtos.kt               # @Serializable DTOs snake_case khớp OpenAPI
│   │   └── SupabaseReceiptStorage.kt     # Upload receipts/{fridgeId}/{scanId}/page_0i.jpg + signed URLs
│   ├── media/
│   │   └── ReceiptImageProcessor.kt      # Xoay EXIF + resize maxWidth=1600px JPEG q=82 (không cắt chiều cao)
│   └── ScanRepositoryImpl.kt             # Kết nối Storage + ScanApiService + map lỗi HTTP -> Domain error
├── di/
│   └── NetworkModule.kt                  # Thêm @OcrHttpClient (readTimeout=60s, writeTimeout=45s) + ScanApiService
├── feature/intake/
│   ├── capture/
│   │   ├── ScannerUiState.kt             # ActiveFridge, Role, Mode, ProcessingStage, RecentDraft, Error
│   │   ├── ScannerViewModel.kt           # Quản lý luồng chọn/chụp -> nén -> upload -> process
│   │   ├── ScannerScreen.kt              # Stateless Composable + ScannerRoute (Hilt)
│   │   ├── DocumentScannerLauncher.kt    # Wrapper ML Kit Document Scanner (setPageLimit) + availability check
│   │   └── FallbackCameraDialog.kt       # CameraX fallback khi thiếu Google Play Services
│   ├── review/
│   │   ├── ScanReviewUiState.kt          # Loading/Content/Failed/Error, 3 nhóm items, editSheet, imageViewer
│   │   ├── ScanReviewViewModel.kt        # Patch item, restore skipped, search ingredient (debounce 250ms), confirm (Idempotency-Key)
│   │   ├── ScanReviewScreen.kt           # Stateless Composable + ScanReviewRoute (Hilt)
│   │   ├── ScanItemEditSheet.kt          # ModalBottomSheet chỉnh sửa chi tiết item
│   │   └── ReceiptImageViewerDialog.kt   # Pinch-to-zoom viewer xem ảnh bill gốc nhiều trang
│   └── history/
│       ├── ScanHistoryUiState.kt         # Filter chips, cursor pagination, pull-to-refresh
│       ├── ScanHistoryViewModel.kt
│       └── ScanHistoryScreen.kt          # Stateless Composable + ScanHistoryRoute
└── navigation/
    ├── AppDestinations.kt                # Thêm ScanGraph, ScannerHomeDestination, ScanHistoryDestination, ScanReviewDestination(scanId)
    └── MainScaffold.kt                   # Nối tab Scan vào ScanGraph; nối ScanReviewDestination vào rootNavController
```

### 6.3. Thiết kế `ReceiptImageProcessor` (Client-side Pre-flight)
- Nhận `Uri` từ ML Kit Document Scanner hoặc Android Photo Picker (`1..4` ảnh).
- Đọc EXIF orientation (`ExifInterface.TAG_ORIENTATION`) và xoay đúng chiều đứng.
- Tính tỉ lệ thu nhỏ **chỉ theo chiều ngang**: `if (width > 1600) scale = 1600f / width else 1f` — **tuyệt đối không giới hạn chiều cao** để ảnh chụp màn hình đơn đi chợ dài (ví dụ `1080 × 4500 px`) giữ nguyên độ sắc nét của từng dòng chữ.
- Nén về JPEG quality `82` (`ByteArray`); nếu dung lượng vẫn `> 4 MB`, giảm dần quality `75` → `68` (luôn `< 10 MB` giới hạn bucket).
- Ghi file tạm vào `context.cacheDir` và xóa ngay sau khi upload thành công hoặc thất bại (không lưu bản sao hóa đơn trên bộ nhớ ngoài).

---

## 7. Bảo mật, Riêng tư & Quan sát hệ thống (Observability)

1. **Cô lập bí mật:** `GEMINI_API_KEY` chỉ nằm trên server `backend/.env` (gitignored); APK Android chỉ có `SUPABASE_URL`, `SUPABASE_PUBLISHABLE_KEY`, `API_BASE_URL`.
2. **Bảo vệ dữ liệu cá nhân (PII):**
   - Dùng Gemini **Paid Tier** (không dùng AI Studio free tier trên môi trường người dùng thật).
   - Không ghi log `raw_name`, `merchant`, `base64` ảnh hay `Authorization` header trong Pino/Logcat. Chỉ ghi log structured metadata: `requestId`, `scanId`, `fridgeId`, `providerId`, `modelId`, `pagesProcessed`, `latencyMs`, `promptTokens`, `thoughtsTokens`, `outputTokens`, `itemCount`, `reconciliationDeltaVnd`.
3. **Chống Path Traversal trên Storage:** `ScanService.createScan` và `processScan` bắt buộc kiểm tra mọi phần tử `bill_storage_paths` khớp regex `^<fridge_id>/<scan_id>/[A-Za-z0-9._-]+\.(?:jpg|jpeg|png|webp)$` (không chấp nhận `..`, ký tự điều khiển hay path thuộc tủ khác).
4. **Chống lạm dụng chi phí (Quota + Atomic Lock):**
   - Giới hạn `OCR_DAILY_QUOTA_PER_FRIDGE = 20` lượt quét / 24h cho mỗi `fridge_id`.
   - Khóa atomic `status=in.(UPLOADED,FAILED)` → `PROCESSING` ngăn gọi song song 2 lần cho cùng 1 scan.
   - `Idempotency-Key` bắt buộc trên `POST /scans/{scan_id}/confirm` + `UNIQUE(foods.source_scan_item_id)` chống nhập đúp kho.

---

## 8. Chiến lược kiểm thử (Test Pyramid)

| Tầng | Phạm vi kiểm thử | Lệnh xác minh |
|---|---|---|
| **SQL / Migration** | Ràng buộc `CHECK` (`bill_storage_paths <= 4`, `skip_reason` chỉ đi kèm `SKIPPED`, `audit_flags` allowlist), tương thích `confirm_scan` với dòng `SKIPPED` | `supabase db reset` / chạy test SQL trên migration |
| **Backend Unit** | `GeminiOcrProvider` (header key, `thinkingLevel`, multi-image, retry 503), `FallbackOcrProvider` (chuyển sang 3.5-flash khi primary 503, không fallback 400), `OcrAuditService` (WinMart double-discount, decimal shift, 4-condition approve, pack-size → `qty_base`), `OcrCatalogMatcherService` (recipe-aware, short-word guard, accented/accentless), `ScanService` (quota, atomic lock, `updateScanItem` recalc) | `cd backend && npm run test:unit` |
| **Backend Integration** | Supertest qua toàn bộ router `/api/v1/fridges/:id/scans`, `/api/v1/scans/:id/*`, `/api/v1/ingredients` với mocked Supabase/Gemini: kiểm đủ 200/201/400/401/403/404/409/429/503, path traversal rejection, concurrent process lock | `cd backend && npm run check` |
| **Android Unit** | `ReceiptImageProcessor` (EXIF rotate, width cap 1600px, preserve tall screenshot height, max 4 images), `ScannerViewModel` (VIEWER blocked, upload → process → navigate, error retry), `ScanReviewViewModel` (3-tier grouping, keep unmatched, restore skipped, edit recalc, idempotency key stability across retry), `ScanHistoryViewModel` (filter chips + pagination) | `./gradlew testDebugUnitTest` |
| **Android Compose UI** | `ScannerScreenTest` (mode switch, viewer read-only state, resume draft card), `ScanReviewScreenTest` (3-tier rendering, pending CTA scroll, collapsible skipped restore, confirm enabled when 0 pending) | `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` |
| **E2E Smoke** | Quét 3 loại ảnh thật trên thiết bị/emulator: bill BHX/WinMart, bill dài 2 đoạn GO!, và screenshot đơn BHX online → kiểm bản ghi `scans`, `scan_items`, `foods`, `stock_events` trong Supabase | Thủ công trên thiết bị/emulator có log đối chiếu |
