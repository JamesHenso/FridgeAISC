# FridgeWise OCR Intake (Phase 1) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Triển khai end-to-end phân hệ OCR Hóa đơn & Nhãn sản phẩm Pha 1 (Màn `#11`–`#15`) trên Supabase, Express TypeScript Backend (Google Gemini Primary/Fallback + Deterministic Audit & Catalog Matcher) và Android Jetpack Compose.

**Architecture:** Android nén ảnh (xoay EXIF, giới hạn chiều ngang `1600px`, giữ nguyên chiều cao) và upload `1..4` ảnh vào private bucket `receipts/{fridge_id}/{scan_id}/` qua Supabase Storage SDK bằng User JWT; Express Backend chuyển tiếp User JWT để bảo toàn RLS, claim trạng thái atomic (`UPLOADED|FAILED → PROCESSING`), gọi `FallbackOcrProvider` (`gemini-3.6-flash` → `gemini-3.5-flash` qua REST header `x-goog-api-key`), chạy `OcrAuditService` + `OcrCatalogMatcherService` trên catalog cache từ Supabase, trả 3 tầng items cho `ScanReviewScreen`, và chốt nhập kho bằng RPC atomic `public.confirm_scan(p_scan_id, p_idempotency_key)`.

**Tech Stack:** PostgreSQL/Supabase (SQL migrations, RLS, Storage `receipts`, RPC `confirm_scan`), Node 24 / Express 5 / TypeScript 5.8 / Zod / Vitest / Supertest, Gemini REST `v1beta`, Android Kotlin 2.2 / Jetpack Compose Material 3 / Hilt / Navigation Compose 2.10 / Retrofit + OkHttp / Supabase Kotlin SDK 3.5 (`storage-kt`) / ML Kit Document Scanner / ExifInterface / CameraX.

**Spec:** [`docs/superpowers/specs/2026-11-25-ocr-intake-design.md`](../specs/2026-11-25-ocr-intake-design.md) và Product/UX [`docs/features/F11-F15-ocr-intake-prd.md`](../../features/F11-F15-ocr-intake-prd.md).

---

## Global Constraints

- **No secrets in APK or logs:** `GEMINI_API_KEY` chỉ nằm ở `backend/.env` (truyền qua header `x-goog-api-key`, không gắn vào URL); không dùng `service_role` key trong luồng thường; không log `raw_name`, `merchant`, base64 ảnh, SĐT hội viên hay `Authorization` header.
- **Database invariants:** `RECEIPT` luôn `expiry_date = NULL`, `expiry_source = 'NONE'`; `price_vnd >= 0` (gộp giảm giá dòng vào giá ròng); `conversion_status = 'UNKNOWN'` tương đương `qty_base IS NULL AND base_unit IS NULL`; `skip_reason IS NULL OR review_status = 'SKIPPED'`; không dùng Room/SQLite trên Android.
- **API & Error contract:** Base path `/api/v1`, JSON `snake_case`, envelope `{ success, data, meta? }` / `{ success: false, error: { code, message, details?, requestId } }`; lỗi upstream Gemini map sang `503 SERVICE_UNAVAILABLE`; xác minh JWT và forward User JWT giữ nguyên RLS.
- **Android architecture & Design System:** `XxxRoute` (Hilt) → `XxxViewModel` (`StateFlow<XxxUiState>`) → `XxxScreen` (stateless Composable); mọi card nền trắng dùng `FridgeWiseCard` (`surfaceContainerLowest` + viền `1.dp` `outlineVariant`), không dùng `Card()` mặc định; chuỗi tiếng Việt đặt trong `strings.xml`; dependency pin trong `gradle/libs.versions.toml`; compileSdk 37 / targetSdk 36 / minSdk 26.
- **Quality gates bắt buộc:** Backend `cd backend && npm run check` (`format:check && lint && typecheck && test && build`); Android `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug`.

## Review Focus

Những failure mode thực tế dễ gây bug nhất mà các bài test trong plan phải chốt chặt:

1. **Path traversal hoặc chèn ảnh của tủ khác trong `bill_storage_paths`:** User gửi `["<other_fridge>/<scan>/a.jpg"]` hoặc `["<fridge>/<scan>/../secret.jpg"]` → `createScan` / `processScan` phải từ chối ngay bằng `400 VALIDATION_ERROR` (`INVALID_STORAGE_PATH`) trước khi gọi Storage *(pinned in Task 5 & Task 6)*.
2. **Gọi `POST /scans/{id}/process` đồng thời 2 lần (double-tap / 2 thành viên cùng mở):** Request thứ 2 không được gọi Gemini lần 2 hay ghi đúp `scan_items`, phải nhận `409 CONFLICT` (`SCAN_ALREADY_PROCESSING`) *(pinned in Task 4, Task 5 & Task 6)*.
3. **Retry `process` từ trạng thái `FAILED` hoặc `confirm_scan` khi rớt mạng:** Retry `process` phải xóa sạch `scan_items` cũ trước khi insert bộ mới; retry `confirm_scan` trên Android phải giữ nguyên `Idempotency-Key` UUID để không tạo đúp `foods` *(pinned in Task 5 & Task 10)*.
4. **Sửa `qty_display` / `unit_display` / `ingredient_id` hoặc khôi phục dòng `SKIPPED` qua `PATCH /scans/{id}/items/{itemId}`:** Server phải tự tính lại `qty_base`/`conversion_status`, cập nhật `scans.receipt_line_total_vnd`, tự xóa `skip_reason = null` khi đổi từ `SKIPPED` → `APPROVED`/`PENDING` (nếu không DB `CHECK` sẽ nổ!), và chặn `APPROVED` nếu thiếu số lượng/đơn vị *(pinned in Task 1 & Task 5)*.
5. **Ảnh chụp màn hình đơn đi chợ online dài (vd `1080×4500`) & ảnh camera bị xoay EXIF 90°:** `ReceiptImageProcessor` phải xoay đúng chiều theo EXIF và chỉ thu nhỏ theo chiều ngang (`<= 1600px`), **tuyệt đối không cắt/bóp chiều cao**; ảnh `> 4` trang bị chặn gọn trước khi upload *(pinned in Task 8)*.
6. **Thiết bị không có Google Play Services & Role `VIEWER`:** `ScannerScreen` ẩn thao tác ghi cho `VIEWER`, và khi ML Kit Document Scanner báo không khả dụng thì fallback sang CameraX/Photo Picker mượt mà không crash *(pinned in Task 9 & Task 11)*.

---

## File Structure

### Files to Delete (Dọn code spike Azure & benchmark thừa)
- Delete: `backend/src/repositories/ocr/azureOcr.provider.ts`
- Delete: `backend/benchmarks/ocr/` *(toàn bộ thư mục benchmark spike)*
- Delete: `backend/test/unit/benchmarks/ocrScorer.test.ts`

### Files to Create
- **Supabase Migration & SQL Test:**
  - `supabase/migrations/20261125000006_ocr_intake_phase1.sql` — thêm `scans.bill_storage_paths`, `scans.purchased_at`, `scan_items.skip_reason`, `scan_items.audit_flags`, index quota + constraints.
  - `supabase/tests/02_ocr_phase1_constraints.sql` — kiểm chứng các `CHECK` mới và tương thích `confirm_scan` với `SKIPPED`.
- **Express Backend (`backend/src/`):**
  - `backend/src/repositories/ocr/fallbackOcr.provider.ts` — composite `FallbackOcrProvider` (Primary → Fallback cho 429/503/timeout, không fallback 400/401/403).
  - `backend/src/models/scan.model.ts` — domain types & repository ports (`ScanRepository`, `CatalogRepository`, `ReceiptStorageClient`, DTO input/output).
  - `backend/src/repositories/supabaseCatalog.repository.ts` — nạp & TTL-cache `ingredients`, `ingredient_aliases`, `unit_conversions`, `recipe_ingredients` counts + tìm kiếm tiếng Việt.
  - `backend/src/repositories/supabaseStorage.client.ts` — tải ảnh private từ bucket `receipts` bằng User JWT + kiểm magic bytes & 10 MB limit.
  - `backend/src/repositories/supabaseScan.repository.ts` — CRUD `scans`/`scan_items`, atomic claim `UPLOADED|FAILED → PROCESSING`, đếm quota 24h, gọi RPC `confirm_scan`.
  - `backend/src/services/scan.service.ts` — nghiệp vụ `createScan`, `processScan`, `getScan`, `updateScanItem`, `confirmScan`, `cancelScan`, `listScanHistory`.
  - `backend/src/services/ingredient.service.ts` — nghiệp vụ tìm kiếm nguyên liệu `GET /api/v1/ingredients?q=...`.
  - `backend/src/controllers/scan.controller.ts` & `backend/src/controllers/ingredient.controller.ts`.
  - `backend/src/routes/scan.routes.ts` & `backend/src/routes/ingredient.routes.ts`.
  - Tests: `backend/test/unit/repositories/fallbackOcr.provider.test.ts`, `backend/test/unit/repositories/supabaseCatalog.repository.test.ts`, `backend/test/unit/repositories/supabaseScan.repository.test.ts`, `backend/test/unit/services/scan.service.test.ts`, `backend/test/integration/scan.integration.test.ts`.
- **Android Client (`app/src/main/kotlin/com/fridgewise/app/`):**
  - `domain/model/ScanModels.kt`, `domain/repository/ScanRepository.kt`, `domain/usecase/ScanUseCases.kt`.
  - `data/remote/dto/ScanDtos.kt`, `data/remote/ScanApiService.kt`, `data/remote/SupabaseReceiptStorage.kt`, `data/media/ReceiptImageProcessor.kt`, `data/ScanRepositoryImpl.kt`.
  - `feature/intake/capture/ScannerUiState.kt`, `ScannerViewModel.kt`, `ScannerScreen.kt`, `DocumentScannerLauncher.kt`, `FallbackCameraDialog.kt`.
  - `feature/intake/review/ScanReviewUiState.kt`, `ScanReviewViewModel.kt`, `ScanReviewScreen.kt`, `ScanItemEditSheet.kt`, `ReceiptImageViewerDialog.kt`.
  - `feature/intake/history/ScanHistoryUiState.kt`, `ScanHistoryViewModel.kt`, `ScanHistoryScreen.kt`.
  - Tests: `app/src/test/kotlin/com/fridgewise/app/data/media/ReceiptImageProcessorTest.kt`, `feature/intake/ScannerViewModelTest.kt`, `feature/intake/ScanReviewViewModelTest.kt`, `feature/intake/ScanHistoryViewModelTest.kt`; `app/src/androidTest/kotlin/com/fridgewise/app/feature/intake/ScanReviewScreenTest.kt`.

### Files to Modify
- `backend/openapi.yaml` — cập nhật schemas `ScanRecord`, `ScanItem`, `ScanReviewResult`, thêm `POST /scans/{scan_id}/process`, `POST /scans/{scan_id}/cancel`, `GET /ingredients`.
- `backend/package.json`, `backend/tsconfig.json`, `backend/eslint.config.mjs`, `backend/.gitignore`, `backend/.env.example` — gỡ script/include benchmark, cập nhật env config chuẩn cho Gemini Primary/Fallback.
- `backend/src/config/env.ts`, `backend/src/repositories/ocr/index.ts`, `backend/src/repositories/supabaseClient.ts` (map thêm lỗi OCR/RPC), `backend/src/routes/index.ts`, `backend/src/app.ts`, `backend/src/index.ts`.
- `backend/test/unit/repositories/ocrProviders.test.ts`, `backend/test/unit/services/ocrCatalogMatcher.service.test.ts` (không import `benchmarks/ocr/catalogLoader.ts` nữa — dùng fixture nhỏ hoặc đọc CSV trực tiếp trong test helper).
- `gradle/libs.versions.toml`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml` (quyền `CAMERA` optional `required="false"`).
- `app/src/main/kotlin/com/fridgewise/app/core/network/SupabaseClientProvider.kt` (install `Storage` plugin), `di/NetworkModule.kt`, `di/RepositoryModule.kt`, `navigation/AppDestinations.kt`, `navigation/MainScaffold.kt`, `navigation/FridgeWiseNavHost.kt`, `app/src/main/res/values/strings.xml`.

---

## Track A — Database Migration & OpenAPI Contract

### Task 1: SQL Migration `20261125000006` & OpenAPI 3.1 Contract Update

**Files:**
- Create: `supabase/migrations/20261125000006_ocr_intake_phase1.sql`
- Create: `supabase/tests/02_ocr_phase1_constraints.sql`
- Modify: `backend/openapi.yaml:1371-1700`, `backend/openapi.yaml:2985-3032`

**Interfaces:**
- Produces SQL columns: `public.scans(bill_storage_paths text[], purchased_at timestamptz)`, `public.scan_items(skip_reason text, audit_flags text[])`, index `idx_scans_fridge_quota`.
- Produces OpenAPI endpoints: `POST /fridges/{fridge_id}/scans`, `GET /fridges/{fridge_id}/scans`, `POST /scans/{scan_id}/process`, `GET /scans/{scan_id}`, `PATCH /scans/{scan_id}/items/{item_id}`, `POST /scans/{scan_id}/confirm`, `POST /scans/{scan_id}/cancel`, `GET /ingredients`.

- [ ] **Step 1: Write SQL constraint verification test `supabase/tests/02_ocr_phase1_constraints.sql`**

Test cases (dùng `BEGIN; ... ROLLBACK;` giống `supabase/tests/` hiện có):
1. Chấp nhận `scans.bill_storage_paths` có 1..4 phần tử và từ chối mảng 5 phần tử (`chk_scans_storage_paths_max`).
2. Chấp nhận `scan_items` có `review_status = 'SKIPPED'`, `skip_reason = 'NON_FOOD'` và từ chối `review_status = 'APPROVED'` với `skip_reason = 'NON_FOOD'` (`chk_scan_items_skip_reason_status`).
3. Từ chối `audit_flags` chứa giá trị ngoài allowlist 8 cờ (`chk_scan_items_audit_flags`).
4. Gọi `confirm_scan` trên scan gồm 1 dòng `APPROVED` + 1 dòng `SKIPPED` (`NON_FOOD`): xác nhận chỉ 1 bản ghi được tạo trong `public.foods`.

- [ ] **Step 2: Author `supabase/migrations/20261125000006_ocr_intake_phase1.sql`**

Áp dụng đúng DDL & `CHECK` constraints ở Mục 2 của Spec (`bill_storage_paths text[] NOT NULL DEFAULT '{}'`, `purchased_at timestamptz`, `idx_scans_fridge_quota`, `skip_reason text`, `audit_flags text[] NOT NULL DEFAULT '{}'`, `chk_scan_items_skip_reason_status`, backfill `bill_storage_paths = ARRAY[bill_storage_path]` cho row cũ nếu `bill_storage_path IS NOT NULL`).

- [ ] **Step 3: Update `backend/openapi.yaml`**

Cập nhật các schema `ScanRecord`, `ScanItem`, `ScanItemReviewInput`, `ScanReviewResult`, `IngredientOption` và khai báo đầy đủ paths `POST /scans/{scan_id}/process`, `POST /scans/{scan_id}/cancel`, `GET /ingredients` với đầy đủ responses (`400/401/403/404/409/429/503`).

- [ ] **Step 4: Validate migration syntax & OpenAPI formatting**

Run: `cd backend && npm run format:check` và kiểm tra cú pháp YAML/SQL (`node -e` hoặc `supabase db lint` nếu có Supabase CLI local).
Expected: PASS, 0 syntax/format errors.

- [ ] **Step 5: Commit**

```bash
git add supabase/migrations/20261125000006_ocr_intake_phase1.sql supabase/tests/02_ocr_phase1_constraints.sql backend/openapi.yaml
git commit -m "feat(db,api): add Phase 1 OCR migration columns and OpenAPI contract"
```

---

## Track B — Express Backend (Node/TS Clean Architecture)

### Task 2: Cleanup Spike Artifacts, Gemini Env Config & `FallbackOcrProvider`

**Files:**
- Delete: `backend/src/repositories/ocr/azureOcr.provider.ts`, `backend/benchmarks/ocr/`, `backend/test/unit/benchmarks/ocrScorer.test.ts`
- Create: `backend/src/repositories/ocr/fallbackOcr.provider.ts`
- Create: `backend/test/unit/repositories/fallbackOcr.provider.test.ts`
- Modify: `backend/src/repositories/ocr/index.ts`, `backend/src/config/env.ts`, `backend/.env.example`, `backend/package.json`, `backend/tsconfig.json`, `backend/eslint.config.mjs`, `backend/.gitignore`, `backend/test/unit/repositories/ocrProviders.test.ts`, `backend/test/unit/services/ocrCatalogMatcher.service.test.ts`, `backend/test/unit/config/env.test.ts`

**Interfaces:**
- Consumes: `OcrProvider`, `OcrExtractRequest`, `OcrExtractionResult` từ `src/models/ocr.model.ts`, `GeminiOcrProvider` từ `src/repositories/ocr/geminiOcr.provider.ts`.
- Produces:
  - `FallbackOcrProvider(providers: readonly OcrProvider[])` implements `OcrProvider` (gắn `fallback_from=<modelId>` vào `warnings` khi chuyển sang provider sau).
  - `AppConfig` mở rộng với `GEMINI_API_KEY?`, `GEMINI_MODEL_PRIMARY`, `GEMINI_MODEL_FALLBACK?`, `GEMINI_THINKING_LEVEL`, `GEMINI_THINKING_BUDGET?`, `OCR_PROVIDER_TIMEOUT_MS`, `OCR_DAILY_QUOTA_PER_FRIDGE`, `OCR_MAX_IMAGES_PER_SCAN`, `OCR_CATALOG_CACHE_TTL_MS`.

- [ ] **Step 1: Write failing tests in `backend/test/unit/repositories/fallbackOcr.provider.test.ts` và bổ sung test env trong `backend/test/unit/config/env.test.ts`**

Test assertions:
- `falls back to secondary provider on 503/429/timeout and appends fallback_from warning`
- `does NOT fall back on 400/401/403 client/auth errors`
- `throws clear error when all providers fail`
- `parseEnv applies defaults: GEMINI_MODEL_PRIMARY='gemini-3.6-flash', GEMINI_MODEL_FALLBACK='gemini-3.5-flash', GEMINI_THINKING_LEVEL='MINIMAL', OCR_DAILY_QUOTA_PER_FRIDGE=20, OCR_PROVIDER_TIMEOUT_MS=25000`

- [ ] **Step 2: Run tests to verify failure**

Run: `cd backend && npx vitest run test/unit/repositories/fallbackOcr.provider.test.ts test/unit/config/env.test.ts`
Expected: FAIL (`Cannot find module .../fallbackOcr.provider.js`).

- [ ] **Step 3: Implement `FallbackOcrProvider`, update `env.ts`, and remove Azure/benchmark spike files**

- Trong `fallbackOcr.provider.ts`: chỉ fallback khi lỗi là transient (`status 429/503/5xx`, `AbortError`, lỗi mạng `TypeError`/`fetch failed`); không fallback `400/401/403`.
- Chuyển helper đọc CSV test cho `ocrCatalogMatcher.service.test.ts` vào ngay trong file test (loại bỏ phụ thuộc `benchmarks/ocr/catalogLoader.ts`); gỡ phần test `AzureDocumentIntelligenceProvider` trong `ocrProviders.test.ts`; dọn script `benchmark:ocr*` trong `package.json`.

- [ ] **Step 4: Run full backend check**

Run: `cd backend && npm run check`
Expected: PASS (format, lint, typecheck, all unit + integration tests, build).

- [ ] **Step 5: Commit**

```bash
git add -A backend
git commit -m "feat(backend): add FallbackOcrProvider, Gemini env config, and drop spike artifacts"
```

---

### Task 3: `SupabaseCatalogRepository` (TTL Cache + Vietnamese Ingredient Search)

**Files:**
- Create: `backend/src/models/scan.model.ts`
- Create: `backend/src/repositories/supabaseCatalog.repository.ts`
- Create: `backend/src/services/ingredient.service.ts`
- Create: `backend/test/unit/repositories/supabaseCatalog.repository.test.ts`

**Interfaces:**
- Consumes: `supabaseFetchJson`, `SupabaseHttpConfig` từ `src/repositories/supabaseClient.ts`; `CatalogIngredient`, `CatalogAlias`, `UnitConversionRule` từ `src/models/ocr.model.ts`; `normalizeTextAccentless`, `normalizeTextPreserveAccents` từ `src/services/ocrCatalogMatcher.service.ts`.
- Produces:
  - `CatalogSnapshot = { ingredients: readonly CatalogIngredient[]; aliases: readonly CatalogAlias[]; unitRules: readonly UnitConversionRule[]; loadedAtMs: number }`
  - `CatalogRepository` interface (`getCatalog(accessToken: string): Promise<CatalogSnapshot>`, `searchIngredients(accessToken: string, query: string, limit: number): Promise<IngredientSearchItem[]>`)
  - `IngredientService.search(accessToken: string, rawQuery: string, limit?: number): Promise<IngredientSearchItem[]>`

- [ ] **Step 1: Write failing tests in `backend/test/unit/repositories/supabaseCatalog.repository.test.ts`**

Test assertions:
- `loads active ingredients, approved aliases, unit conversions, and recipe_ingredients counts in parallel and caches within TTL`
- `deduplicates concurrent cold-start loads (in-flight promise sharing — only 1 batch of HTTP calls)`
- `reloads snapshot after TTL expires`
- `searchIngredients matches accented & accentless Vietnamese queries, ranking exact -> prefix -> substring with higher recipeCount first`

- [ ] **Step 2: Run test to verify failure**

Run: `cd backend && npx vitest run test/unit/repositories/supabaseCatalog.repository.test.ts`
Expected: FAIL (`Cannot find module`).

- [ ] **Step 3: Implement `scan.model.ts`, `supabaseCatalog.repository.ts`, and `ingredient.service.ts`**

- Đặt các domain port (`ScanRepository`, `CatalogRepository`, `ReceiptStorageClient`) và DTO domain trong `src/models/scan.model.ts` (thuần framework-free để pass ESLint Clean Architecture rule!).
- `SupabaseCatalogRepository` truy vấn PostgREST với `Range` header đủ lớn (`0-4999`) để không bị cắt ở giới hạn mặc định 1000 dòng của PostgREST (`ingredients` có 1.385 dòng, `recipe_ingredients` có 3.059 dòng!).

- [ ] **Step 4: Run test & check**

Run: `cd backend && npm run check`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/models/scan.model.ts backend/src/repositories/supabaseCatalog.repository.ts backend/src/services/ingredient.service.ts backend/test/unit/repositories/supabaseCatalog.repository.test.ts
git commit -m "feat(backend): add SupabaseCatalogRepository with TTL cache and Vietnamese search"
```

---

### Task 4: `SupabaseStorageClient` & `SupabaseScanRepository` (RLS + Atomic Claim + Quota)

**Files:**
- Create: `backend/src/repositories/supabaseStorage.client.ts`
- Create: `backend/src/repositories/supabaseScan.repository.ts`
- Create: `backend/test/unit/repositories/supabaseScan.repository.test.ts`
- Modify: `backend/src/utils/appError.ts` (thêm tham số `details?: unknown` cho `AppError.rateLimited`, thêm `AppError.payloadTooLarge(message, details?)` [413] và `AppError.unsupportedMediaType(message, details?)` [415])
- Modify: `backend/src/repositories/supabaseClient.ts` (map thêm mã lỗi RPC `confirm_scan`: `SCAN_NOT_FOUND`, `SCAN_ALREADY_CONFIRMED`, `SCAN_INVALID_STATUS`, `SCAN_HAS_PENDING_ITEMS`, `INVALID_SCAN_ITEM_QUANTITY`)

**Interfaces:**
- Consumes: `SupabaseHttpConfig`, `supabaseFetchJson`, `mapSupabaseError` từ `src/repositories/supabaseClient.ts`; ports từ `src/models/scan.model.ts`.
- Produces:
  - `SupabaseStorageClient.downloadReceiptImage(accessToken: string, storagePath: string): Promise<OcrInputImage>` (validate magic bytes JPEG/PNG/WebP + max 10 MB).
  - `SupabaseScanRepository` implementing `ScanRepository`:
    - `createScan(accessToken, input): Promise<ScanRecord>`
    - `getScanById(accessToken, scanId): Promise<ScanRecord | null>`
    - `listScansByFridge(accessToken, fridgeId, options): Promise<{ items: ScanRecord[]; nextCursor: string | null }>`
    - `countRecentProcessedScans(accessToken, fridgeId, sinceIso): Promise<number>`
    - `claimScanForProcessing(accessToken, scanId): Promise<ScanRecord | null>` (conditional `PATCH /rest/v1/scans?id=eq.<id>&status=in.(UPLOADED,FAILED)` với `Prefer: return=representation`)
    - `replaceScanItemsAndComplete(accessToken, scanId, update, items): Promise<ScanReviewData>`
    - `markScanFailed(accessToken, scanId, errorMessage): Promise<ScanRecord>`
    - `cancelScan(accessToken, scanId): Promise<ScanRecord>`
    - `getScanItems(accessToken, scanId): Promise<ScanItemRecord[]>`
    - `updateScanItem(accessToken, scanId, itemId, patch): Promise<ScanItemRecord>`
    - `recalculateScanLineTotal(accessToken, scanId, lineTotalVnd): Promise<void>`
    - `confirmScan(accessToken, scanId, idempotencyKey): Promise<ConfirmScanResult>` (gọi `POST /rest/v1/rpc/confirm_scan`)

- [ ] **Step 1: Write failing unit tests in `backend/test/unit/repositories/supabaseScan.repository.test.ts`**

Test assertions:
- `claimScanForProcessing returns null when conditional PATCH returns empty array (already PROCESSING or CONFIRMED)`
- `downloadReceiptImage rejects non-image magic bytes with 415 UNSUPPORTED_MEDIA_TYPE and >10MB with 413 PAYLOAD_TOO_LARGE`
- `mapSupabaseError maps SCAN_HAS_PENDING_ITEMS / SCAN_ALREADY_CONFIRMED / SCAN_INVALID_STATUS -> 409 CONFLICT with details.reason, INVALID_SCAN_ITEM_QUANTITY -> 400 VALIDATION_ERROR`
- `confirmScan calls /rest/v1/rpc/confirm_scan with p_scan_id and p_idempotency_key using user JWT`

- [ ] **Step 2: Run test to verify failure**

Run: `cd backend && npx vitest run test/unit/repositories/supabaseScan.repository.test.ts`
Expected: FAIL.

- [ ] **Step 3: Implement `supabaseStorage.client.ts`, `supabaseScan.repository.ts`, and error mappings in `supabaseClient.ts`**

- Khi gọi `SupabaseStorageClient`, tải qua `GET {SUPABASE_URL}/storage/v1/object/authenticated/receipts/{storagePath}` kèm header `Authorization: Bearer <accessToken>` và `apikey`.
- Khi `replaceScanItemsAndComplete` chạy (kể cả retry từ `FAILED`): xóa `DELETE /rest/v1/scan_items?scan_id=eq.<scanId>`, chèn batch mới, rồi `PATCH /rest/v1/scans` sang `NEEDS_REVIEW`.

- [ ] **Step 4: Run check**

Run: `cd backend && npm run check`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/utils/appError.ts backend/src/repositories/supabaseClient.ts backend/src/repositories/supabaseStorage.client.ts backend/src/repositories/supabaseScan.repository.ts backend/test/unit/repositories/supabaseScan.repository.test.ts
git commit -m "feat(backend): add SupabaseStorageClient and SupabaseScanRepository with atomic claim"
```

---

### Task 5: `ScanService` (Orchestration, Quota, Path Guard, Item Edit Recalc)

**Files:**
- Create: `backend/src/services/scan.service.ts`
- Create: `backend/test/unit/services/scan.service.test.ts`

**Interfaces:**
- Consumes: `ScanRepository`, `CatalogRepository`, `ReceiptStorageClient` (`src/models/scan.model.ts`); `OcrProvider` (`src/models/ocr.model.ts`); `OcrAuditService`, `OcrCatalogMatcherService` (`src/services/ocr*.ts`).
- Produces: `ScanService`:
  - `createScan(accessToken, userId, fridgeId, input): Promise<ScanRecord>`
  - `processScan(accessToken, scanId): Promise<ScanReviewResult>`
  - `getScan(accessToken, scanId): Promise<ScanReviewResult>`
  - `updateScanItem(accessToken, scanId, itemId, patch): Promise<ScanItemRecord>`
  - `confirmScan(accessToken, scanId, idempotencyKey): Promise<ConfirmScanResult>`
  - `cancelScan(accessToken, scanId): Promise<ScanRecord>`
  - `listScanHistory(accessToken, fridgeId, query): Promise<{ items: ScanRecord[]; nextCursor: string | null }>`

- [ ] **Step 1: Write failing tests in `backend/test/unit/services/scan.service.test.ts`**

Test assertions (bao phủ trực tiếp Review Focus #1, #2, #3, #4):
- `createScan rejects storage path containing ".." or belonging to another fridge/scan with 400 INVALID_STORAGE_PATH`
- `processScan enforces per-fridge 24h daily quota (20) and throws 429 RATE_LIMITED (SCAN_DAILY_QUOTA_EXCEEDED) BEFORE claiming or calling Gemini`
- `processScan returns 409 SCAN_ALREADY_PROCESSING when claimScanForProcessing returns null while scan status is PROCESSING`
- `processScan downloads images, runs Gemini + OcrAuditService, persists 3-tier items, and returns NEEDS_REVIEW with summary counts`
- `processScan marks scan FAILED (NO_ITEMS_DETECTED) when provider returns 0 lines; marks FAILED and throws 503 SERVICE_UNAVAILABLE when provider throws`
- `updateScanItem recomputes qty_base & conversion_status when qty_display/unit_display changes, clears skip_reason when restoring SKIPPED -> APPROVED, sets match_status='USER_MATCHED' when ingredient_id changes, rejects APPROVED when qty/unit missing, and updates scans.receipt_line_total_vnd`
- `confirmScan validates Idempotency-Key (1..128 chars) and delegates to repository`

- [ ] **Step 2: Run test to verify failure**

Run: `cd backend && npx vitest run test/unit/services/scan.service.test.ts`
Expected: FAIL.

- [ ] **Step 3: Implement `backend/src/services/scan.service.ts`**

- Path regex chuẩn: ``new RegExp(`^${fridgeId}/${scanId}/[A-Za-z0-9._-]+\\.(?:jpg|jpeg|png|webp)$`, 'i')``.
- Nhận `ScanServiceOptions { dailyQuotaPerFridge: number; maxImagesPerScan: number }` qua constructor (không import `src/config/env.ts` để tuân thủ ESLint Clean Architecture boundary!).

- [ ] **Step 4: Run check**

Run: `cd backend && npm run check`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add backend/src/services/scan.service.ts backend/test/unit/services/scan.service.test.ts
git commit -m "feat(backend): implement ScanService with quota, path guard, and item recalc"
```

---

### Task 6: Express Controllers, Zod Routes, Composition Root & Supertest Integration Tests

**Files:**
- Create: `backend/src/controllers/scan.controller.ts`
- Create: `backend/src/controllers/ingredient.controller.ts`
- Create: `backend/src/routes/scan.routes.ts`
- Create: `backend/src/routes/ingredient.routes.ts`
- Create: `backend/test/integration/scan.integration.test.ts`
- Modify: `backend/src/routes/index.ts` (mount `createFridgeScanRouter` tại `/fridges`, `createScanRouter` tại `/scans`, `createIngredientRouter` tại `/ingredients`), `backend/src/app.ts`, `backend/src/index.ts`

**Interfaces:**
- Consumes: `ScanService`, `IngredientService`, `validate` middleware, `authMiddleware`, `sendSuccess`.
- Produces HTTP endpoints:
  - `POST /api/v1/fridges/:fridge_id/scans`
  - `GET /api/v1/fridges/:fridge_id/scans`
  - `POST /api/v1/scans/:scan_id/process`
  - `GET /api/v1/scans/:scan_id`
  - `PATCH /api/v1/scans/:scan_id/items/:item_id`
  - `POST /api/v1/scans/:scan_id/confirm`
  - `POST /api/v1/scans/:scan_id/cancel`
  - `GET /api/v1/ingredients`

- [ ] **Step 1: Write Supertest integration tests in `backend/test/integration/scan.integration.test.ts`**

Test assertions:
- `401 UNAUTHORIZED` khi thiếu Bearer token trên mọi route `/scans` và `/ingredients`.
- `201 Created` cho `POST /api/v1/fridges/:id/scans` hợp lệ; `400 VALIDATION_ERROR` cho `bill_storage_paths` > 4 hoặc path sai prefix.
- `200 OK` cho full flow `POST /process` → `GET /scans/:id` → `PATCH /items/:itemId` → `POST /confirm` (kiểm header `Idempotency-Key` bắt buộc, thiếu trả `400`).
- `409 CONFLICT` cho concurrent `POST /process` (`SCAN_ALREADY_PROCESSING`) và `POST /confirm` còn item `PENDING` (`SCAN_HAS_PENDING_ITEMS`).
- `429 RATE_LIMITED` khi vượt quota ngày; `503 SERVICE_UNAVAILABLE` khi Gemini provider lỗi; `403 FORBIDDEN` cho `VIEWER`.
- `GET /api/v1/ingredients?q=ca+chua` trả danh sách đúng envelope `{ success: true, data: [...] }` kèm header `x-request-id`.

- [ ] **Step 2: Run integration tests to verify failure**

Run: `cd backend && npx vitest run test/integration/scan.integration.test.ts`
Expected: FAIL (404 route not found).

- [ ] **Step 3: Implement controllers, routes, and wire into `routes/index.ts`, `app.ts`, `index.ts`**

Trong `src/index.ts`: khởi tạo `FallbackOcrProvider` từ `GEMINI_MODEL_PRIMARY` + `GEMINI_MODEL_FALLBACK` khi `config.GEMINI_API_KEY` có mặt (nếu thiếu `GEMINI_API_KEY`, server vẫn boot được cho `/health` & `/fridges`, các route `/scans/*/process` trả `503 SERVICE_UNAVAILABLE` có kiểm soát — không crash dev local của đồng đội chưa có key!).

- [ ] **Step 4: Run full backend quality gate**

Run: `cd backend && npm run check`
Expected: PASS (0 format/lint/typecheck errors, all unit + integration tests PASS, clean build).

- [ ] **Step 5: Commit**

```bash
git add backend/src backend/test/integration/scan.integration.test.ts
git commit -m "feat(backend): wire OCR scan and ingredient Express endpoints with integration tests"
```

---

## Track C — Android Client (`:app` — Kotlin + Jetpack Compose + Hilt)

### Task 7: Gradle Dependencies & Android Domain Layer (`domain/` for Intake)

**Files:**
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/AndroidManifest.xml` (thêm `<uses-permission android:name="android.permission.CAMERA" />` và `<uses-feature android:name="android.hardware.camera" android:required="false" />`)
- Create: `app/src/main/kotlin/com/fridgewise/app/domain/model/ScanModels.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/domain/repository/ScanRepository.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/domain/usecase/ScanUseCases.kt`
- Create: `app/src/test/kotlin/com/fridgewise/app/domain/usecase/ScanUseCasesTest.kt`

**Interfaces:**
- Produces Kotlin domain models: `ScanSourceType`, `ScanStatus`, `FoodLocation`, `ScanAuditFlag`, `ScanSkipReason`, `ScanItem`, `ScanReview`, `ScanHistoryEntry`, `IngredientOption`, `ConfirmScanResult`, `ScanFailure` (sealed interface: `Unauthorized`, `ForbiddenViewer`, `QuotaExceeded`, `NoItemsDetected`, `AlreadyProcessing`, `HasPendingItems`, `ProviderUnavailable`, `Network`, `Unknown`).
- Produces `ScanRepository` interface và pure-Kotlin use cases (`StartScanUseCase`, `RetryScanUseCase`, `GetScanReviewUseCase`, `UpdateScanItemUseCase`, `ConfirmScanUseCase`, `CancelScanUseCase`, `ListScanHistoryUseCase`, `SearchIngredientsUseCase`).

- [ ] **Step 1: Add dependencies to `gradle/libs.versions.toml` & `app/build.gradle.kts`**

Pin: `supabase-storage` (`storage-kt` từ `supabase-bom`), `mlkit-document-scanner`, `androidx-exifinterface`, `camerax-core/camera2/lifecycle/view`.

- [ ] **Step 2: Write failing JVM unit tests in `ScanUseCasesTest.kt`**

Test assertions:
- `StartScanUseCase rejects empty image list or > 4 images before calling repository`
- `UpdateScanItemUseCase rejects APPROVED transition when qtyDisplay <= 0 or unitDisplay is blank`
- `ConfirmScanUseCase delegates with provided idempotencyKey`

- [ ] **Step 3: Implement `ScanModels.kt`, `ScanRepository.kt`, `ScanUseCases.kt`**

- [ ] **Step 4: Run Android unit tests & spotless**

Run: `./gradlew spotlessApply && ./gradlew spotlessCheck testDebugUnitTest --tests "com.fridgewise.app.domain.usecase.ScanUseCasesTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/kotlin/com/fridgewise/app/domain app/src/test/kotlin/com/fridgewise/app/domain
git commit -m "feat(android): add OCR intake dependencies and domain contracts"
```

---

### Task 8: `ReceiptImageProcessor`, `ScanApiService` (60s Timeout), Storage Uploader & `ScanRepositoryImpl`

**Files:**
- Create: `app/src/main/kotlin/com/fridgewise/app/data/media/ReceiptImageProcessor.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/data/remote/dto/ScanDtos.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/data/remote/ScanApiService.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/data/remote/SupabaseReceiptStorage.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/data/ScanRepositoryImpl.kt`
- Create: `app/src/test/kotlin/com/fridgewise/app/data/media/ReceiptImageProcessorTest.kt`
- Create: `app/src/test/kotlin/com/fridgewise/app/data/ScanRepositoryImplTest.kt`
- Modify: `app/src/main/kotlin/com/fridgewise/app/core/network/SupabaseClientProvider.kt` (install `Storage`), `app/src/main/kotlin/com/fridgewise/app/di/NetworkModule.kt` (`@OcrHttpClient` readTimeout `60s`, writeTimeout `45s` + `ScanApiService`), `app/src/main/kotlin/com/fridgewise/app/di/RepositoryModule.kt` (`@Binds ScanRepository`)

**Interfaces:**
- Consumes: `ScanRepository`, `ScanModels` (Task 7), `AuthSessionProvider`, `SupabaseClientProvider`.
- Produces:
  - `ReceiptImageProcessor.prepareForUpload(uris: List<Uri>): List<PreparedReceiptImage>` (xoay EXIF + thu ngang `<= 1600px`, **không giới hạn chiều cao**, JPEG quality `82 → 75 → 68`, max 4 ảnh).
  - `computeScaledDimensions(width: Int, height: Int, maxWidth: Int = 1600): Pair<Int, Int>` (hàm thuần để unit test JVM trực tiếp!).
  - `ScanRepositoryImpl` bound vào `ScanRepository` qua Hilt.

- [ ] **Step 1: Write failing unit tests in `ReceiptImageProcessorTest.kt` & `ScanRepositoryImplTest.kt`**

Test assertions (bao phủ Review Focus #5):
- `computeScaledDimensions keeps tall online grocery screenshot 1080x4500 untouched (1080x4500)`
- `computeScaledDimensions scales 3200x4800 down to 1600x2400 preserving aspect ratio without cropping height`
- `exifRotationDegrees maps ORIENTATION_ROTATE_90 -> 90f, 180 -> 180f, 270 -> 270f`
- `ScanRepositoryImpl maps HTTP 429 SCAN_DAILY_QUOTA_EXCEEDED -> ScanFailure.QuotaExceeded, 409 SCAN_ALREADY_PROCESSING -> AlreadyProcessing, 403 -> ForbiddenViewer, 503 -> ProviderUnavailable`
- `ScanRepositoryImpl uploads pages as {fridgeId}/{scanId}/page_01.jpg..page_0N.jpg before calling createScan and processScan`

- [ ] **Step 2: Run tests to verify failure**

Run: `./gradlew testDebugUnitTest --tests "com.fridgewise.app.data.*"`
Expected: FAIL.

- [ ] **Step 3: Implement processor, DTOs, Retrofit service, Storage uploader, repository impl, and Hilt wiring**

- Dùng `Json { ignoreUnknownKeys = true; explicitNulls = false }` cho `PATCH` request DTO hoặc wrapper rõ ràng để phân biệt "không gửi field" vs "gửi `ingredient_id = null` (bỏ liên kết)"! *(Ghi chú quan trọng: tạo `UpdateScanItemRequestDto` với trường `ingredient_id` chỉ có mặt khi user đổi, hoặc gửi full editable snapshot từ item hiện tại — chốt **gửi full editable snapshot của 1 item** để `explicitNulls = true` hiện có trong `NetworkModule.kt` hoạt động chính xác 100% khi user xóa `ingredient_id` hoặc `expiry_date` về `null`!)*

- [ ] **Step 4: Run quality gate**

Run: `./gradlew spotlessApply && ./gradlew spotlessCheck testDebugUnitTest`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/fridgewise/app/core app/src/main/kotlin/com/fridgewise/app/data app/src/main/kotlin/com/fridgewise/app/di app/src/test/kotlin/com/fridgewise/app/data
git commit -m "feat(android): implement OCR image processor, Storage uploader, and ScanRepositoryImpl"
```

---

### Task 9: `ScannerScreen` (#11–#12 — ML Kit Document Scanner + CameraX Fallback + Photo Picker)

**Files:**
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/capture/ScannerUiState.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/capture/ScannerViewModel.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/capture/ScannerScreen.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/capture/DocumentScannerLauncher.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/capture/FallbackCameraDialog.kt`
- Create: `app/src/test/kotlin/com/fridgewise/app/feature/intake/ScannerViewModelTest.kt`

**Interfaces:**
- Consumes: `StartScanUseCase`, `ListScanHistoryUseCase`, `FridgeRepository` (lấy tủ active + role hiện tại).
- Produces: `ScannerRoute(onOpenReview: (scanId: String) -> Unit, onOpenHistory: (fridgeId: String) -> Unit, onOpenFridges: () -> Unit)` và stateless `ScannerScreen(uiState, onEvent)`.

- [ ] **Step 1: Write failing tests in `ScannerViewModelTest.kt`**

Test assertions (bao phủ Review Focus #6):
- `shows ReadOnlyViewer state when active fridge role is VIEWER and blocks capture events`
- `shows NoActiveFridge empty state when user has no fridge`
- `switches between RECEIPT (maxPages=4) and PRODUCT_LABEL (maxPages=1)`
- `emits Uploading -> Processing -> NavigateToReview(scanId) effect on happy path`
- `surfaces QuotaExceeded / NoItemsDetected / ProviderUnavailable error with retry capability and preserves recent NEEDS_REVIEW draft banner`

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew testDebugUnitTest --tests "com.fridgewise.app.feature.intake.ScannerViewModelTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `ScannerUiState`, `ScannerViewModel`, `ScannerScreen`, `DocumentScannerLauncher`, `FallbackCameraDialog`**

- ML Kit Document Scanner dùng `GmsDocumentScannerOptions.Builder().setScannerMode(SCANNER_MODE_FULL).setResultFormats(RESULT_FORMAT_JPEG).setGalleryImportAllowed(false).setPageLimit(pageLimit)`.
- Bắt lỗi Play Services không khả dụng → tự động mở `FallbackCameraDialog` (CameraX chụp 1–4 ảnh theo bố cục `06-scan-receipt-camera.png`).
- Nút chọn thư viện dùng `ActivityResultContracts.PickMultipleVisualMedia(4)` (hoặc `PickVisualMedia` khi ở chế độ `PRODUCT_LABEL`).

- [ ] **Step 4: Run Android tests & lint**

Run: `./gradlew spotlessApply && ./gradlew spotlessCheck testDebugUnitTest --tests "com.fridgewise.app.feature.intake.ScannerViewModelTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/fridgewise/app/feature/intake/capture app/src/test/kotlin/com/fridgewise/app/feature/intake/ScannerViewModelTest.kt
git commit -m "feat(android): implement ScannerScreen with ML Kit Document Scanner and CameraX fallback"
```

---

### Task 10: `ScanReviewScreen` (#13–#14 — 3-Tier Review, Item Edit Sheet, Image Viewer & Confirm)

**Files:**
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/review/ScanReviewUiState.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/review/ScanReviewViewModel.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/review/ScanReviewScreen.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/review/ScanItemEditSheet.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/review/ReceiptImageViewerDialog.kt`
- Create: `app/src/test/kotlin/com/fridgewise/app/feature/intake/ScanReviewViewModelTest.kt`

**Interfaces:**
- Consumes: `GetScanReviewUseCase`, `RetryScanUseCase`, `UpdateScanItemUseCase`, `ConfirmScanUseCase`, `CancelScanUseCase`, `SearchIngredientsUseCase`, `ScanRepository.getReceiptImageUrls`.
- Produces: `ScanReviewRoute(scanId: String, onBack: () -> Unit, onConfirmed: (createdCount: Int) -> Unit)` và stateless `ScanReviewScreen`.

- [ ] **Step 1: Write failing tests in `ScanReviewViewModelTest.kt`**

Test assertions (bao phủ Review Focus #3 & #4):
- `groups items into pendingItems (PENDING), approvedItems (APPROVED), skippedItems (SKIPPED, collapsed by default)`
- `keepUnmatchedItem updates PENDING item with only UNMATCHED_INGREDIENT flag to APPROVED with ingredientId=null`
- `restoreSkippedItem moves SKIPPED item back to PENDING/edit sheet with skipReason=null`
- `searchIngredients debounces 250ms and cancels stale requests`
- `confirmScan generates one UUID Idempotency-Key and REUSES the exact same key on retry after Network failure`
- `renders read-only mode when scan status is CONFIRMED (hides edit & confirm actions)`
- `retries POST /process when scan status is FAILED and reloads review items`

- [ ] **Step 2: Run test to verify failure**

Run: `./gradlew testDebugUnitTest --tests "com.fridgewise.app.feature.intake.ScanReviewViewModelTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `ScanReviewUiState`, `ScanReviewViewModel`, `ScanReviewScreen`, `ScanItemEditSheet`, `ReceiptImageViewerDialog`**

- Dùng `FridgeWiseCard`, màu `tertiary` / `tertiaryContainer` cho nhóm *Cần kiểm tra*, `primary` cho CTA xác nhận, Coil 3 (`AsyncImage`) + `detectTransformGestures` cho `ReceiptImageViewerDialog`.
- Mọi chuỗi text đặt vào `strings.xml`.

- [ ] **Step 4: Run unit tests**

Run: `./gradlew spotlessApply && ./gradlew spotlessCheck testDebugUnitTest --tests "com.fridgewise.app.feature.intake.ScanReviewViewModelTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/fridgewise/app/feature/intake/review app/src/test/kotlin/com/fridgewise/app/feature/intake/ScanReviewViewModelTest.kt
git commit -m "feat(android): implement 3-tier ScanReviewScreen, item editor, and idempotent confirm"
```

---

### Task 11: `ScanHistoryScreen` (#15), Navigation Wiring, `strings.xml` & Compose UI Tests

**Files:**
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/history/ScanHistoryUiState.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/history/ScanHistoryViewModel.kt`
- Create: `app/src/main/kotlin/com/fridgewise/app/feature/intake/history/ScanHistoryScreen.kt`
- Create: `app/src/test/kotlin/com/fridgewise/app/feature/intake/ScanHistoryViewModelTest.kt`
- Create: `app/src/androidTest/kotlin/com/fridgewise/app/feature/intake/ScanReviewScreenTest.kt`
- Modify: `app/src/main/kotlin/com/fridgewise/app/navigation/AppDestinations.kt`
- Modify: `app/src/main/kotlin/com/fridgewise/app/navigation/MainScaffold.kt`
- Modify: `app/src/main/kotlin/com/fridgewise/app/navigation/FridgeWiseNavHost.kt`
- Modify: `app/src/main/res/values/strings.xml`

**Interfaces:**
- Produces Navigation routes: `ScanGraph` (`ScannerHomeDestination`, `ScanHistoryDestination(fridgeId: String)`) trên `navController` tab giữa, và `ScanReviewDestination(scanId: String)` trên `rootNavController` (full-screen overlay, không kẹp double bar).

- [ ] **Step 1: Write failing tests in `ScanHistoryViewModelTest.kt` and Compose UI test `ScanReviewScreenTest.kt`**

Test assertions:
- `ScanHistoryViewModelTest`: filter chips (`ALL` / `NEEDS_REVIEW` / `CONFIRMED` / `FAILED`), cursor pagination (`loadNextPage` không gọi trùng khi `nextCursor == null`), empty state.
- `ScanReviewScreenTest`: render 3 tầng, mục *Đã loại bỏ* mặc định thu gọn và mở ra hiện nút `"Khôi phục"`, nút đáy hiện `"Còn N món cần kiểm tra"` khi có pending và chuyển sang `"Xác nhận nhập X món vào tủ"` khi `pending == 0`.

- [ ] **Step 2: Run unit test to verify failure**

Run: `./gradlew testDebugUnitTest --tests "com.fridgewise.app.feature.intake.ScanHistoryViewModelTest"`
Expected: FAIL.

- [ ] **Step 3: Implement `ScanHistory*`, update `strings.xml`, and wire `ScanGraph` + `ScanReviewDestination` into `AppDestinations.kt`, `MainScaffold.kt`, `FridgeWiseNavHost.kt`**

Thay placeholder `composable<ScanDestination> { ComingSoon(TopLevelDestination.SCAN) }` bằng `navigation<ScanGraph>(startDestination = ScannerHomeDestination)`.

- [ ] **Step 4: Run full Android quality gate**

Run: `./gradlew spotlessApply && ./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug`
Expected: PASS (0 Spotless/Lint/Test/Build errors).

- [ ] **Step 5: Commit**

```bash
git add app/src/main/kotlin/com/fridgewise/app/feature/intake/history app/src/main/kotlin/com/fridgewise/app/navigation app/src/main/res/values/strings.xml app/src/test/kotlin/com/fridgewise/app/feature/intake/ScanHistoryViewModelTest.kt app/src/androidTest/kotlin/com/fridgewise/app/feature/intake/ScanReviewScreenTest.kt
git commit -m "feat(android): add ScanHistoryScreen, wire Scan navigation, and add UI tests"
```

---

### Task 12: End-to-End Verification Gate & Evidence Capture

**Files:**
- Create: `docs/evidence/ocr-p1/REPORT.md` *(chỉ ghi kết quả kiểm thử & ảnh màn hình đã ẩn danh — tuyệt đối không commit ảnh hóa đơn thật hay SĐT hội viên)*

- [ ] **Step 1: Run full backend quality gate**

Run: `cd backend && npm run check`
Expected: PASS (format, lint, typecheck, unit + integration tests, build).

- [ ] **Step 2: Run full Android quality gate**

Run: `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug`
Expected: PASS.

- [ ] **Step 3: Apply migration `20261125000006` on Supabase & run end-to-end smoke test**

Chạy Express local + cài debug APK lên emulator/device (`./gradlew installDebug`):
1. Test chọn ảnh bill BHX/WinMart → upload bucket `receipts` → `POST /process` → màn Review 3 tầng → sửa 1 dòng → bấm Xác nhận → kiểm tra bản ghi mới trong `public.foods` và `public.stock_events('PURCHASE')` trên Supabase.
2. Test bill dài 2 đoạn và ảnh chụp màn hình đơn online.
3. Test tài khoản `VIEWER` bị khóa nút chụp/xác nhận và test `ScanHistory` mở lại bill `CONFIRMED` ở chế độ chỉ đọc.

- [ ] **Step 4: Verify no secrets or receipt images staged in git**

Run: `git status -sb` và kiểm tra `git diff --cached` không có `.env`, API key hay ảnh hóa đơn thật.

- [ ] **Step 5: Commit verification report**

```bash
git add docs/evidence/ocr-p1/REPORT.md
git commit -m "docs(ocr): record Phase 1 end-to-end verification report"
```
