# Data Model & Schema v1 — FridgeWise (Supabase PostgreSQL)

> **Trạng thái:** **Đã chốt thiết kế Schema/RLS/RPC v1** — SQL migration tương ứng đã được author trong `supabase/migrations/`; trạng thái deploy từng môi trường cần được xác nhận riêng.

Nguồn: tổng hợp từ [README.md](../README.md), [UI_REFERENCE.md](UI_REFERENCE.md), [API_CONTRACTS.md](API_CONTRACTS.md), [DECISIONS.md](DECISIONS.md) và kết quả audit 11 file CSV trong `data/`.

---

## 1. Quy ước thiết kế & danh sách 18 bảng v1

- **Quy ước đặt tên:** Toàn bộ bảng và cột dùng **`snake_case`**, tên bảng dùng **số nhiều (`plural`)**. Các cột camelCase trong CSV gốc (`imageUrl`, `videoUrl`, `servingText`, `recipeId`, `ingredientId`) bắt buộc chuẩn hóa sang `snake_case`.
- **Chuẩn kiểu dữ liệu:** `uuid` (`DEFAULT gen_random_uuid()`), `timestamptz` (UTC), `date` cho hạn sử dụng, `bigint` (`>= 0`) cho tiền tệ VND, `numeric(14,4)` cho số lượng, `jsonb` cho bước nấu & payload có cấu trúc.
- **Extensions bắt buộc:** `pg_trgm`, `unaccent` (schema `extensions`), `pgcrypto` (hàm `digest` cho `request_hash`).

### Danh sách 18 bảng v1 chính thức

| Nhóm | Bảng | Schema | Nguồn / Trạng thái |
|---|---|---|---|
| **Auth & Family (4)** | `profiles`, `user_settings`, `fridges`, `fridge_members` | `public` | 3 bảng CSV + thêm `user_settings` |
| **Catalog & Search (3)** | `ingredients`, `ingredient_aliases`, `unit_conversions` | `public` | 1 bảng CSV + thêm 2 bảng chuẩn hóa (read-only với client) |
| **Inventory, OCR & Ledger (5)** | `foods`, `scans`, `scan_items`, `cooking_sessions`, `stock_events` | `public` | 3 bảng CSV + thêm 2 bảng ledger/session |
| **Recipes & Favorites (4)** | `recipes`, `recipe_details`, `recipe_ingredients`, `favorites` | `public` | 4 bảng CSV |
| **Internal Security (2)** | `idempotency_records`, `invite_join_attempts` | `private` | Không expose qua PostgREST Data API; chỉ RPC `SECURITY DEFINER` truy cập |

**Các thành phần đã chốt loại bỏ khỏi v1:**
- Bỏ bảng `notifications` (thông báo nhắc hạn v1 chạy `WorkManager` local đọc từ `foods.expiry_date` + `user_settings`).
- Bỏ cột `recipes.like_count` (dùng trực tiếp bảng `favorites`).
- Bỏ cột `recipe_details.video_id` lặp (chỉ giữ `video_id` & `video_provider` nullable trên `recipes`).

---

## 2. Ma trận đối chiếu 25 màn hình ↔ Bảng & Cột v1

| Nhóm (Số màn) | # | Màn hình | Bảng & Cột sử dụng | Quy ước / Xử lý khoảng trống |
|---|---|---|---|---|
| **Auth & User (4)** | 1 | `SplashScreen` (Ảnh 01) | `auth.users`, `user_settings(active_fridge_id)`, `fridge_members` | Kiểm tra phiên; user OAuth lần đầu chưa có tủ gọi `ensure_default_fridge()` hoặc vào Onboarding Tạo/Join tủ. |
| | 2 | `SignInScreen` (Ảnh 02) | `auth.users`, `profiles(id, email, name, avatar_url)` | Email/Password + Google (Facebook TBD). |
| | 3 | `SignUpScreen` (Ảnh 03) | `auth.users` → trigger `profiles`, `user_settings`; `create_fridge` | Nhập `Fridge name` tạo tủ đầu tiên với `role = 'OWNER'`. |
| | 4 | `ForgotPassword` *(chưa có ảnh)* | `auth.users` (Supabase Auth reset flow) | `Profile` gộp làm sub-view trong `SettingsScreen`. |
| **Inventory & Family (6)** | 5 | `InventoryScreen` — Dashboard (Ảnh 04) | `foods`, `user_settings(active_fridge_id, timezone)` | Android đọc foods `ACTIVE` qua PostgREST + RLS; tính 4 nhóm theo ngày địa phương và ngưỡng cố định 3 ngày. |
| | 6 | `InventorySearch` (Ảnh 05) | `foods(name, raw_name)` | F05-B tìm tên hiển thị/OCR không dấu trên dữ liệu tồn kho đã tải; catalog aliases có thể bổ sung sau. |
| | 7 | Quản lý / Chuyển nhiều tủ *(chưa có ảnh)* | `fridges(id, name, owner_id)`, `fridge_members(role)`, `user_settings(active_fridge_id)` | Tạo tủ qua `create_fridge`; đổi tủ active qua `user_settings`; chỉ `OWNER` đổi tên/xóa tủ. |
| | 8 | Chia sẻ tủ & Thành viên *(chưa có ảnh)* | `fridges`, `fridge_members`, `profiles`, `private.invite_join_attempts` | Xem mã qua `get_fridge_invite_code` (`OWNER`), xoay mã `rotate_fridge_invite_code`, join qua `join_fridge_by_invite_code`, xem thành viên qua `get_fridge_members` (ẩn `email`). |
| | 9 | Nhập thực phẩm thủ công *(chưa có ảnh)* | `foods`, `stock_events`, `ingredients`, `ingredient_aliases`, `unit_conversions` | Gọi `add_manual_food` RPC để tạo lô + event `PURCHASE` cùng transaction. |
| | 10 | Chi tiết / Sửa / Bỏ đi lô *(chưa có ảnh)* | `foods`, `stock_events` | Sửa metadata (`name`, `location`, `expiry_date`, `expiry_source`, `ingredient_id`, `fallback_category`, giá khi lô còn nguyên) qua `update_food_details`; đổi lượng/bỏ đi qua `mutate_food_stock`. |
| **OCR & Food Intake (5)** | 11 | `ScannerScreen` — Hóa đơn (Ảnh 06) | `scans`, Storage bucket `receipts` | Upload vào private bucket `receipts/<fridge_id>/<scan_id>/...`, lưu `bill_storage_path`. |
| | 12 | Quét nhãn / Sản phẩm (Ảnh 06) | `scans(source_type)`, `scan_items(expiry_date, expiry_source)` | Tách `source_type`: `RECEIPT`, `EXPIRY_LABEL`, `PRODUCT_LABEL`. |
| | 13 | Review OCR Draft *(chưa có ảnh)* | `scans`, `scan_items`, `ingredients`, `ingredient_aliases`, `unit_conversions` | Chỉ sửa `scan_items` khi `scans.status IN ('UPLOADED','PROCESSING','NEEDS_REVIEW')`. |
| | 14 | Xác nhận nhập kho *(chưa có ảnh)* | `scans`, `scan_items`, `foods`, `stock_events`, `private.idempotency_records` | Gọi `confirm_scan(p_scan_id, p_idempotency_key)` atomic. |
| | 15 | Lịch sử quét (`ScanHistory`) *(chưa có ảnh)* | `scans(merchant, receipt_*_vnd, status, created_by, created_at)`, `scan_items` | Đọc lịch sử theo `fridge_id`; tên người tạo lấy qua `get_fridge_members`. |
| **Recipe & Cooking (7)** | 16 | `RecipeBrowseScreen` (Ảnh 07) | `recipes`, `recipe_details`, `favorites` | Không dùng `like_count`; trạng thái tim đọc từ `favorites`. |
| | 17 | `RecipeByIngredientScreen` / Search (Ảnh 08) | `recipes(search_text)`, `recipe_ingredients`, `ingredients(search_text)`, `foods`, `unit_conversions` | Đối chiếu kho 3 mức: `AVAILABLE`, `POSSIBLY_AVAILABLE`, `MISSING`. |
| | 18 | `RecipeDetailScreen` (Ảnh 09 & 10) | `recipes`, `recipe_details`, `recipe_ingredients`, `foods`, `favorites` | `instructions` dạng `jsonb` mảng bước; phân tách `Đang có` / `Cần thêm` tôn trọng `is_estimate` & `UNKNOWN`. |
| | 19 | `RecipeReelsScreen` *(chưa có ảnh)* | `recipes(id, name, slug, image_url, category, method, video_id, video_provider)`, `favorites` | Dùng trực tiếp `recipes WHERE video_id IS NOT NULL` (`205/218` món). |
| | 20 | `FavoriteRecipesScreen` (Ảnh 11) | `favorites(user_id, recipe_id, created_at)`, `recipes`, `recipe_details` | Đếm số công thức yêu thích trực tiếp từ `favorites`. |
| | 21 | Danh mục món ăn *(chưa có ảnh)* | `recipes(category, method)` | Lọc theo `category` và `method`. |
| | 22 | Xác nhận nấu ăn (`CookingConfirm`) *(chưa có ảnh)* | `cooking_sessions`, `foods`, `stock_events`, `recipes`, `recipe_ingredients` | Mở từ `RecipeDetail`, chọn khẩu phần + lô FEFO, gọi `confirm_cooking`. |
| **Analytics (1)** | 23 | `ReportScreen` (Ảnh 12) | `foods`, `stock_events`, `ingredients(category)` | Qua `get_fridge_analytics`: tách `PURCHASE`, `CONSUME`, `DISCARD` (waste) và hàng `ACTIVE` quá hạn; Donut dùng `COALESCE(i.category, f.fallback_category)`. |
| **Notification & Settings (2)** | 24 | Màn Nhắc hạn *(chưa có ảnh)* | `foods(expiry_date, status, name, location)`, `user_settings` | Chạy local `WorkManager` từ `foods.expiry_date` & `user_settings` (không có bảng `notifications` ở v1). |
| | 25 | `SettingsScreen` + `Profile` sub-view (Ảnh 13) | `user_settings`, `profiles` | Đồng bộ `expiry_reminder_enabled`, `reminder_lead_days`, `quiet_hours`, `timezone`, `active_fridge_id`, `profiles`. |

---

## 3. Đặc tả Schema chi tiết (16 bảng `public` + 2 bảng `private`)

### 3.1. Auth, Settings & Shared Fridge

#### 1) `public.profiles` (1:1 với `auth.users`)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY`, `FK -> auth.users(id) ON DELETE CASCADE ON UPDATE CASCADE` | Trùng UUID của Supabase Auth |
| `email` | `text` | `NOT NULL`, `CHECK (btrim(email) <> '')` | Chỉ chính chủ được `SELECT` |
| `name` | `text` | `NOT NULL DEFAULT ''` | Hiển thị cho thành viên cùng tủ qua RPC |
| `avatar_url` | `text` | `NULL` | URL/path avatar |
| `created_at` | `timestamptz` | `NOT NULL DEFAULT now()` | UTC |
| `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

#### 2) `public.user_settings` (1:1 với `profiles`)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `user_id` | `uuid` | `PRIMARY KEY`, `FK -> public.profiles(id) ON DELETE CASCADE` | |
| `expiry_reminder_enabled` | `boolean` | `NOT NULL DEFAULT true` | Bật/tắt nhắc hạn |
| `reminder_lead_days` | `smallint` | `NOT NULL DEFAULT 3 CHECK (reminder_lead_days IN (3, 5, 7))` | Ngưỡng nhắc theo thói quen; độc lập với ngưỡng nhóm dashboard |
| `quiet_hours_start` | `time` | `NOT NULL DEFAULT '20:00'` | Giờ yên lặng |
| `quiet_hours_end` | `time` | `NOT NULL DEFAULT '08:00'` | |
| `timezone` | `text` | `NOT NULL DEFAULT 'Asia/Ho_Chi_Minh' CHECK (btrim(timezone) <> '')` | |
| `active_fridge_id` | `uuid` | `NULL`, `FK -> public.fridges(id) ON DELETE SET NULL` | Tủ đang chọn trên thiết bị |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Index:** `(active_fridge_id) WHERE active_fridge_id IS NOT NULL`.

#### 3) `public.fridges`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `owner_id` | `uuid` | `NOT NULL`, `FK -> public.profiles(id) ON DELETE RESTRICT` | Chủ sở hữu tủ |
| `name` | `text` | `NOT NULL CHECK (char_length(btrim(name)) BETWEEN 1 AND 100)` | |
| `invite_code` | `text` | `NULL CHECK (invite_code IS NULL OR char_length(btrim(invite_code)) BETWEEN 6 AND 16)` | `REVOKE SELECT` với client |
| `invite_code_expires_at` | `timestamptz` | `NULL` | TTL mặc định 7 ngày |
| `invite_code_rotated_at` | `timestamptz` | `NULL` | |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Constraints:** `CHECK ((invite_code IS NULL) = (invite_code_expires_at IS NULL))`.
- **Column security:** `REVOKE SELECT (invite_code, invite_code_expires_at, invite_code_rotated_at) ON public.fridges FROM PUBLIC, anon, authenticated;`.
- **Indexes:** `UNIQUE (upper(btrim(invite_code))) WHERE invite_code IS NOT NULL`, `(owner_id)`.

#### 4) `public.fridge_members` (N:M `fridges` ↔ `profiles`)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `fridge_id` | `uuid` | `NOT NULL`, `FK -> public.fridges(id) ON DELETE CASCADE` | |
| `user_id` | `uuid` | `NOT NULL`, `FK -> public.profiles(id) ON DELETE CASCADE` | |
| `role` | `text` | `NOT NULL CHECK (role IN ('OWNER', 'EDITOR', 'VIEWER'))` | 3 vai trò v1 |
| `invited_by` | `uuid` | `NULL`, `FK -> public.profiles(id) ON DELETE SET NULL` | |
| `joined_at` | `timestamptz` | `NOT NULL DEFAULT now()` | |

- **PK:** `(fridge_id, user_id)`.
- **Indexes:** `(user_id, fridge_id)`, `(fridge_id, role)`.

---

### 3.2. Catalog, Search & Normalization (Read-only với client)

#### 5) `public.ingredients`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | Giữ UUID chuẩn từ CSV |
| `name` | `text` | `NOT NULL CHECK (btrim(name) <> '')` | |
| `search_text` | `text` | `NOT NULL` | Cập nhật bởi trigger `sync_search_text` (`lower(unaccent(name))`) |
| `base_unit` | `text` | `NOT NULL CHECK (base_unit IN ('g', 'ml', 'pcs'))` | Chuẩn hóa theo chiều đo |
| `pcs_to_gram` | `numeric(12,4)` | `NULL CHECK (pcs_to_gram IS NULL OR pcs_to_gram > 0)` | Chỉ điền khi có căn cứ |
| `category` | `text` | `NOT NULL CHECK (btrim(category) <> '')` | |
| `image_url` | `text` | `NULL` | Path asset chuẩn hóa hoặc `NULL` |
| `is_active` | `boolean` | `NOT NULL DEFAULT true` | Ẩn các dòng rác nếu cần giữ FK |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Indexes:** `GIN (search_text gin_trgm_ops)`, `(category) WHERE is_active`.

#### 6) `public.ingredient_aliases`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `ingredient_id` | `uuid` | `NOT NULL`, `FK -> public.ingredients(id) ON DELETE CASCADE` | |
| `alias_name` | `text` | `NOT NULL CHECK (btrim(alias_name) <> '')` | Tên biến thể / OCR |
| `search_text` | `text` | `NOT NULL` | Trigger `sync_search_text` |
| `alias_type` | `text` | `NOT NULL CHECK (alias_type IN ('RECIPE_VARIANT', 'OCR_SYNONYM', 'COMMON_NAME', 'MANUAL'))` | |
| `confidence` | `numeric(4,3)` | `NOT NULL DEFAULT 1.000 CHECK (confidence > 0 AND confidence <= 1.0)` | |
| `source` | `text` | `NOT NULL DEFAULT 'CATALOG'` | |
| `is_approved` | `boolean` | `NOT NULL DEFAULT true` | |
| `created_at` | `timestamptz` | `NOT NULL DEFAULT now()` | |

- **Constraints & Indexes:** `UNIQUE (ingredient_id, search_text)`, `GIN (search_text gin_trgm_ops) WHERE is_approved`, `(ingredient_id)`.

#### 7) `public.unit_conversions`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `ingredient_id` | `uuid` | `NULL`, `FK -> public.ingredients(id) ON DELETE CASCADE` | `NULL` = quy tắc toàn cục |
| `from_unit` | `text` | `NOT NULL CHECK (btrim(from_unit) <> '')` | Ví dụ: `kg`, `gr`, `lít`, `M`, `m`, `củ` |
| `to_base_unit` | `text` | `NOT NULL CHECK (to_base_unit IN ('g', 'ml', 'pcs'))` | |
| `dimension` | `text` | `NOT NULL CHECK (dimension IN ('MASS', 'VOLUME', 'COUNT'))` | |
| `factor` | `numeric(14,6)` | `NOT NULL CHECK (factor > 0)` | `qty_base = qty_display * factor` |
| `conversion_status` | `text` | `NOT NULL CHECK (conversion_status IN ('EXACT', 'ESTIMATED'))` | |
| `source` | `text` | `NOT NULL DEFAULT 'SYSTEM'` | |
| `created_at` | `timestamptz` | `NOT NULL DEFAULT now()` | |

- **Constraints & Indexes:** `CHECK ((dimension = 'MASS' AND to_base_unit = 'g') OR (dimension = 'VOLUME' AND to_base_unit = 'ml') OR (dimension = 'COUNT' AND to_base_unit = 'pcs'))`, `UNIQUE NULLS NOT DISTINCT (ingredient_id, btrim(from_unit), to_base_unit)` *(phân biệt hoa/thường để `'M'` [15 ml, muỗng canh] và `'m'` [5 ml, muỗng cà phê] cùng tồn tại; các alias khác chuẩn hóa chữ thường khi làm sạch như `'Củ'` → `'củ'`, `'lit'` → `'lít'`)*.

---

### 3.3. Inventory, OCR & Stock Ledger

#### 8) `public.foods` (Tồn kho theo từng lô độc lập)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `fridge_id` | `uuid` | `NOT NULL`, `FK -> public.fridges(id) ON DELETE CASCADE` | |
| `ingredient_id` | `uuid` | `NULL`, `FK -> public.ingredients(id) ON DELETE SET NULL` | Nullable khi chưa match |
| `source_scan_item_id` | `uuid` | `NULL UNIQUE`, `FK -> public.scan_items(id) ON DELETE SET NULL` | Chống confirm OCR tạo đúp lô |
| `name` | `text` | `NOT NULL CHECK (btrim(name) <> '')` | |
| `raw_name` | `text` | `NULL` | Chứng cứ OCR gốc |
| `fallback_category` | `text` | `NOT NULL DEFAULT 'Khác' CHECK (btrim(fallback_category) <> '')` | Dùng cho Donut Report khi `ingredient_id IS NULL` |
| `location` | `text` | `NOT NULL DEFAULT 'FRIDGE' CHECK (location IN ('FRIDGE', 'FREEZER', 'PANTRY'))` | |
| `initial_qty_display` | `numeric(14,4)` | `NOT NULL CHECK (initial_qty_display > 0)` | Cập nhật `GREATEST(initial_qty_display, new_qty)` khi `ADJUSTMENT_IN` |
| `qty_display` | `numeric(14,4)` | `NOT NULL CHECK (qty_display >= 0)` | Tồn thực theo đơn vị hiển thị |
| `unit_display` | `text` | `NOT NULL CHECK (btrim(unit_display) <> '')` | |
| `initial_qty_base` | `numeric(14,4)` | `NULL CHECK (initial_qty_base IS NULL OR initial_qty_base > 0)` | |
| `qty_base` | `numeric(14,4)` | `NULL CHECK (qty_base IS NULL OR qty_base >= 0)` | Nullable khi `UNKNOWN` |
| `base_unit` | `text` | `NULL CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs'))` | |
| `conversion_status` | `text` | `NOT NULL DEFAULT 'UNKNOWN' CHECK (conversion_status IN ('EXACT', 'ESTIMATED', 'UNKNOWN'))` | |
| `expiry_date` | `date` | `NULL` | |
| `expiry_source` | `text` | `NOT NULL DEFAULT 'NONE' CHECK (expiry_source IN ('LABEL', 'USER_INPUT', 'ESTIMATED', 'NONE'))` | |
| `purchased_at` | `timestamptz` | `NULL` | |
| `unit_price_vnd` | `bigint` | `NULL CHECK (unit_price_vnd IS NULL OR unit_price_vnd >= 0)` | |
| `price_vnd` | `bigint` | `NULL CHECK (price_vnd IS NULL OR price_vnd >= 0)` | Tổng tiền của lô |
| `settled_value_vnd` | `bigint` | `NOT NULL DEFAULT 0` | Tổng VND đã hạch toán vào `CONSUME` + `DISCARD` |
| `source_type` | `text` | `NOT NULL DEFAULT 'MANUAL' CHECK (source_type IN ('MANUAL', 'RECEIPT_OCR', 'LABEL_OCR'))` | |
| `status` | `text` | `NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'CONSUMED', 'DISCARDED'))` | `EXPIRED` tính động theo `expiry_date` |
| `created_by` | `uuid` | `NULL`, `FK -> public.profiles(id) ON DELETE SET NULL` | |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Constraints:**
  - `CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL AND base_unit IS NULL AND initial_qty_base IS NULL))`
  - `CHECK ((status = 'ACTIVE' AND qty_display > 0 AND (qty_base IS NULL OR qty_base > 0)) OR (status IN ('CONSUMED', 'DISCARDED') AND qty_display = 0 AND (qty_base IS NULL OR qty_base = 0)))`
  - `CHECK (settled_value_vnd >= 0 AND (price_vnd IS NULL OR settled_value_vnd <= price_vnd))`
- **Indexes:**
  - FEFO: `(fridge_id, expiry_date ASC NULLS LAST, created_at ASC, id ASC) WHERE status = 'ACTIVE'`
  - Lookup: `(fridge_id, status)`, `(ingredient_id, fridge_id) WHERE status = 'ACTIVE'`, `(fridge_id, purchased_at DESC)`.

#### 9) `public.scans`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `fridge_id` | `uuid` | `NOT NULL`, `FK -> public.fridges(id) ON DELETE CASCADE` | |
| `created_by` | `uuid` | `NOT NULL`, `FK -> public.profiles(id) ON DELETE RESTRICT` | |
| `confirmed_by` | `uuid` | `NULL`, `FK -> public.profiles(id) ON DELETE SET NULL` | |
| `source_type` | `text` | `NOT NULL CHECK (source_type IN ('RECEIPT', 'EXPIRY_LABEL', 'PRODUCT_LABEL'))` | |
| `bill_storage_path` | `text` | `NULL` | Path trang đầu tiên trong bucket private `receipts` (tương thích ngược) |
| `bill_storage_paths` *(v1.1 / `20261125000006`)* | `text[]` | `NOT NULL DEFAULT '{}'` (`CHECK cardinality <= 4`) | Danh sách 1–4 đường dẫn ảnh theo thứ tự cho hóa đơn dài |
| `status` | `text` | `NOT NULL DEFAULT 'UPLOADED' CHECK (status IN ('UPLOADED', 'PROCESSING', 'NEEDS_REVIEW', 'CONFIRMED', 'FAILED', 'CANCELLED'))` | |
| `merchant` | `text` | `NULL` | |
| `purchased_at` *(v1.1 / `20261125000006`)* | `timestamptz` | `NULL` | Ngày mua cấp hóa đơn trích xuất từ bill (phục vụ `ScanHistory`) |
| `receipt_subtotal_vnd`, `receipt_discount_vnd`, `receipt_line_total_vnd`, `receipt_total_vnd` | `bigint` | `NULL CHECK (... IS NULL OR ... >= 0)` | |
| `ocr_version` | `text` | `NULL` | |
| `error_message` | `text` | `NULL` | |
| `confirm_idempotency_key` | `text` | `NULL` | |
| `confirmed_at` | `timestamptz` | `NULL` | |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Constraints & Indexes:** `CHECK ((status = 'CONFIRMED') = (confirmed_at IS NOT NULL))`; `(fridge_id, created_at DESC)`, `UNIQUE (fridge_id, confirm_idempotency_key) WHERE confirm_idempotency_key IS NOT NULL`.

#### 10) `public.scan_items`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `scan_id` | `uuid` | `NOT NULL`, `FK -> public.scans(id) ON DELETE CASCADE` | |
| `line_number` | `integer` | `NOT NULL DEFAULT 1 CHECK (line_number > 0)` | |
| `ingredient_id` | `uuid` | `NULL`, `FK -> public.ingredients(id) ON DELETE SET NULL` | |
| `raw_name` | `text` | `NOT NULL` | |
| `name` | `text` | `NOT NULL CHECK (btrim(name) <> '')` | |
| `qty_display` | `numeric(14,4)` | `NULL CHECK (qty_display IS NULL OR qty_display > 0)` | |
| `unit_display` | `text` | `NULL` | |
| `qty_base` | `numeric(14,4)` | `NULL CHECK (qty_base IS NULL OR qty_base > 0)` | |
| `base_unit` | `text` | `NULL CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs'))` | |
| `conversion_status` | `text` | `NOT NULL DEFAULT 'UNKNOWN' CHECK (conversion_status IN ('EXACT', 'ESTIMATED', 'UNKNOWN'))` | |
| `expiry_date` | `date` | `NULL` | |
| `expiry_source` | `text` | `NOT NULL DEFAULT 'NONE' CHECK (expiry_source IN ('LABEL', 'USER_INPUT', 'ESTIMATED', 'NONE'))` | |
| `purchased_at` | `timestamptz` | `NULL` | |
| `location` | `text` | `NOT NULL DEFAULT 'FRIDGE' CHECK (location IN ('FRIDGE', 'FREEZER', 'PANTRY'))` | |
| `unit_price_vnd`, `price_vnd` | `bigint` | `NULL CHECK (... IS NULL OR ... >= 0)` | |
| `source_type` | `text` | `NOT NULL CHECK (source_type IN ('RECEIPT', 'EXPIRY_LABEL', 'PRODUCT_LABEL'))` | |
| `match_status` | `text` | `NOT NULL DEFAULT 'UNMATCHED' CHECK (match_status IN ('AUTO_MATCHED', 'USER_MATCHED', 'UNMATCHED'))` | |
| `review_status` | `text` | `NOT NULL DEFAULT 'PENDING' CHECK (review_status IN ('PENDING', 'APPROVED', 'SKIPPED'))` | |
| `skip_reason` *(v1.1 / `20261125000006`)* | `text` | `NULL CHECK (... IN ('NON_FOOD','BAG_OR_FEE','DISCOUNT_LINE','USER_SKIPPED'))` | Chỉ được khác `NULL` khi `review_status = 'SKIPPED'` |
| `audit_flags` *(v1.1 / `20261125000006`)* | `text[]` | `NOT NULL DEFAULT '{}'` | Cờ kiểm toán deterministic (`MATH_MISMATCH`, `MISSING_QTY`, `MISSING_UNIT`, `DECIMAL_SHIFT_*`, `OVERLAP_SUSPECT`, `RECEIPT_TOTAL_MISMATCH`, `UNMATCHED_INGREDIENT`) |
| `confidence_score` | `numeric(4,3)` | `NULL CHECK (confidence_score IS NULL OR (confidence_score >= 0 AND confidence_score <= 1))` | |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Constraints & Indexes:** `CHECK ((qty_base IS NULL) = (base_unit IS NULL))`, `CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL))`; `(scan_id, line_number)`, `(ingredient_id)`.

#### 11) `public.cooking_sessions`
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `fridge_id` | `uuid` | `NOT NULL`, `FK -> public.fridges(id) ON DELETE CASCADE` | |
| `recipe_id` | `uuid` | `NULL`, `FK -> public.recipes(id) ON DELETE SET NULL` | |
| `actor_id` | `uuid` | `NOT NULL`, `FK -> public.profiles(id) ON DELETE RESTRICT` | |
| `servings` | `integer` | `NOT NULL CHECK (servings > 0)` | |
| `idempotency_key` | `text` | `NOT NULL` | |
| `created_at` | `timestamptz` | `NOT NULL DEFAULT now()` | |

- **Constraints & Indexes:** `UNIQUE (fridge_id, idempotency_key)`, `(fridge_id, created_at DESC)`, `(recipe_id)`.

#### 12) `public.stock_events` (Ledger append-only, bất biến)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `fridge_id` | `uuid` | `NOT NULL`, `FK -> public.fridges(id) ON DELETE CASCADE` | |
| `food_id` | `uuid` | `NOT NULL`, `FK -> public.foods(id) ON DELETE CASCADE` | |
| `event_type` | `text` | `NOT NULL CHECK (event_type IN ('PURCHASE', 'CONSUME', 'DISCARD', 'ADJUSTMENT_IN', 'ADJUSTMENT_OUT'))` | |
| `delta_qty_display` | `numeric(14,4)` | `NOT NULL` | Luôn lưu biến động theo đơn vị hiển thị |
| `unit_display` | `text` | `NOT NULL CHECK (btrim(unit_display) <> '')` | |
| `delta_qty_base` | `numeric(14,4)` | `NULL` | Nullable khi lô là `UNKNOWN` |
| `base_unit` | `text` | `NULL CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs'))` | |
| `delta_value_vnd` | `bigint` | `NULL CHECK (delta_value_vnd IS NULL OR delta_value_vnd >= 0)` | Giá trị VND của event (`PURCHASE`/`CONSUME`/`DISCARD`) |
| `actor_id` | `uuid` | `NOT NULL`, `FK -> public.profiles(id) ON DELETE RESTRICT` | |
| `cooking_session_id` | `uuid` | `NULL`, `FK -> public.cooking_sessions(id) ON DELETE SET NULL` | |
| `scan_item_id` | `uuid` | `NULL`, `FK -> public.scan_items(id) ON DELETE SET NULL` | |
| `reason` | `text` | `NULL` | Ghi chú lý do bỏ/điều chỉnh |
| `idempotency_key` | `text` | `NULL` | |
| `created_at` | `timestamptz` | `NOT NULL DEFAULT now()` | |

- **Constraints & Indexes:**
  - `CHECK ((delta_qty_base IS NULL) = (base_unit IS NULL))`
  - `CHECK ((event_type IN ('PURCHASE', 'ADJUSTMENT_IN') AND delta_qty_display > 0 AND (delta_qty_base IS NULL OR delta_qty_base > 0)) OR (event_type IN ('CONSUME', 'DISCARD', 'ADJUSTMENT_OUT') AND delta_qty_display < 0 AND (delta_qty_base IS NULL OR delta_qty_base < 0)))`
  - `(fridge_id, created_at DESC)`, `(food_id, created_at DESC)`, `(fridge_id, event_type, created_at DESC)`, `(cooking_session_id) WHERE cooking_session_id IS NOT NULL`, `UNIQUE (fridge_id, idempotency_key) WHERE idempotency_key IS NOT NULL`.

---

### 3.4. Recipes & Favorites

#### 13) `public.recipes` *(đã bỏ `like_count`)*
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `name` | `text` | `NOT NULL CHECK (btrim(name) <> '')` | |
| `slug` | `text` | `NOT NULL UNIQUE CHECK (btrim(slug) <> '')` | |
| `search_text` | `text` | `NOT NULL` | Trigger `sync_search_text` |
| `description` | `text` | `NULL` | Decode HTML entities khi import |
| `image_url` | `text` | `NULL` | |
| `category` | `text` | `NOT NULL CHECK (btrim(category) <> '')` | |
| `method` | `text` | `NOT NULL CHECK (btrim(method) <> '')` | |
| `video_id` | `text` | `NULL` | Không đặt `UNIQUE` (`ANwTPxELZok` dùng chung 2 món) |
| `video_provider` | `text` | `NULL CHECK (video_provider IS NULL OR video_provider IN ('youtube'))` | `NULL` khi `video_id IS NULL` |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

- **Constraints & Indexes:** `CHECK ((video_id IS NULL AND video_provider IS NULL) OR (video_id IS NOT NULL AND video_provider IS NOT NULL))`, `GIN (search_text gin_trgm_ops)`, `(category, method)`, `(created_at DESC) WHERE video_id IS NOT NULL`.

#### 14) `public.recipe_details` (1:1 với `recipes`; đã bỏ `video_id` lặp)
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `recipe_id` | `uuid` | `NOT NULL UNIQUE`, `FK -> public.recipes(id) ON DELETE CASCADE` | 1:1 với `recipes` |
| `servings` | `integer` | `NULL CHECK (servings IS NULL OR servings > 0)` | 5 dòng `0` ở CSV chuyển `NULL` hoặc giá trị xác minh |
| `time_minutes` | `integer` | `NULL CHECK (time_minutes IS NULL OR time_minutes > 0)` | 2 dòng rỗng ở CSV chuyển `NULL` |
| `difficulty` | `text` | `NOT NULL CHECK (difficulty IN ('Dễ', 'Trung bình', 'Khó'))` | |
| `video_url` | `text` | `NULL` | Giữ URL ngoài nếu cần |
| `preparation` | `text` | `NOT NULL DEFAULT ''` | Sơ chế |
| `instructions` | `jsonb` | `NOT NULL DEFAULT '[]'::jsonb CHECK (jsonb_typeof(instructions) = 'array')` | Dạng `[{"step": 1, "text": "..."}]` |
| `serving_text` | `text` | `NOT NULL DEFAULT ''` | Cách dùng |
| `created_at`, `updated_at` | `timestamptz` | `NOT NULL DEFAULT now()` | Trigger `set_updated_at` |

#### 15) `public.recipe_ingredients` *(không đặt `UNIQUE(recipe_id, ingredient_id)`)*
| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ghi chú |
|---|---|---|---|
| `id` | `uuid` | `PRIMARY KEY DEFAULT gen_random_uuid()` | |
| `recipe_id` | `uuid` | `NOT NULL`, `FK -> public.recipes(id) ON DELETE CASCADE` | |
| `ingredient_id` | `uuid` | `NOT NULL`, `FK -> public.ingredients(id) ON DELETE RESTRICT` | |
| `name` | `text` | `NOT NULL CHECK (btrim(name) <> '')` | Giữ tên hiển thị kèm sơ chế (`"Hành tím băm"`) |
| `quantity_text` | `text` | `NULL` | Nguyên văn `"1/2"`, `"1 1/2"` |
| `quantity_num` | `numeric(14,4)` | `NULL CHECK (quantity_num IS NULL OR quantity_num > 0)` | Parse phân số/hỗn số |
| `unit_text` | `text` | `NULL` | Đơn vị nguồn |
| `qty_base` | `numeric(14,4)` | `NULL CHECK (qty_base IS NULL OR qty_base > 0)` | |
| `base_unit` | `text` | `NULL CHECK (base_unit IS NULL OR base_unit IN ('g', 'ml', 'pcs'))` | |
| `conversion_status` | `text` | `NOT NULL DEFAULT 'UNKNOWN' CHECK (conversion_status IN ('EXACT', 'ESTIMATED', 'UNKNOWN'))` | |
| `is_estimate` | `boolean` | `NOT NULL DEFAULT false` | |
| `step_group` | `text` | `NULL` | Phân biệt các công đoạn dùng cùng nguyên liệu |
| `sort_order` | `integer` | `NOT NULL DEFAULT 0` | Thứ tự hiển thị trong công thức |

- **Constraints & Indexes:**
  - `CHECK ((qty_base IS NULL) = (base_unit IS NULL))`
  - `CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL))`
  - `CHECK (NOT is_estimate OR (quantity_num IS NULL AND qty_base IS NULL))`
  - `(recipe_id, sort_order)`, `(ingredient_id)`.

#### 16) `public.favorites` (N:M `profiles` ↔ `recipes`)
- Cột: `user_id uuid NOT NULL` (`FK -> public.profiles(id) ON DELETE CASCADE`), `recipe_id uuid NOT NULL` (`FK -> public.recipes(id) ON DELETE CASCADE`), `created_at timestamptz NOT NULL DEFAULT now()`.
- **PK:** `(user_id, recipe_id)`. **Index:** `(recipe_id)`.

---

### 3.5. Hai bảng nội bộ (`private.*` — không expose qua Data API)

#### 17) `private.idempotency_records`
- Cột: `scope_id uuid NOT NULL`, `operation text NOT NULL`, `idempotency_key text NOT NULL`, `request_hash text NOT NULL`, `response_payload jsonb NOT NULL`, `created_at timestamptz NOT NULL DEFAULT now()`.
- **PK:** `(scope_id, operation, idempotency_key)`. **Index:** `(created_at)`.

#### 18) `private.invite_join_attempts`
- Cột: `id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY`, `user_id uuid NOT NULL`, `attempted_at timestamptz NOT NULL DEFAULT now()`, `success boolean NOT NULL`.
- **Index:** `(user_id, attempted_at DESC)`.

---

### 3.6. Triggers hệ thống
1. `private.set_updated_at()` (`BEFORE UPDATE`) trên `profiles`, `user_settings`, `fridges`, `ingredients`, `foods`, `scans`, `scan_items`, `recipes`, `recipe_details`.
2. `private.sync_search_text()` (`BEFORE INSERT OR UPDATE`) trên `ingredients(name)`, `ingredient_aliases(alias_name)`, `recipes(name, method)` → cập nhật `NEW.search_text := lower(extensions.unaccent(btrim(concat_ws(' ', ...))))`; phía Android chuẩn hóa truy vấn tương ứng (bao gồm `đ/Đ → d`) và không thay đổi trigger/schema.
3. `private.handle_new_user()` (`AFTER INSERT ON auth.users`, `SECURITY DEFINER SET search_path = ''`): tạo `public.profiles` + `public.user_settings`; nếu `raw_user_meta_data->>'fridge_name'` hợp lệ thì tạo luôn tủ mặc định `OWNER` và gán `active_fridge_id`.
4. `private.guard_last_owner()` (`AFTER UPDATE OR DELETE ON public.fridge_members`, `SECURITY DEFINER SET search_path = ''`): khóa hàng `public.fridges` (`FOR UPDATE`) để tuần tự hóa và chặn hạ cấp hoặc xóa `OWNER` cuối cùng (kể cả câu lệnh multi-row) khi tủ vẫn tồn tại trong `public.fridges`.
5. `private.sync_fridge_owner()` (`AFTER UPDATE OR DELETE ON public.fridge_members`, `SECURITY DEFINER SET search_path = ''`): nếu thành viên vừa rời/bị xóa hoặc bị hạ cấp khỏi `OWNER` chính là `fridges.owner_id`, tự động chuyển `fridges.owner_id` sang một `OWNER` còn lại trong `fridge_members`.

---

## 4. Ma trận RLS Policies & Storage Bucket Policy

### 4.1. Private Security Helpers (`schema private`, `REVOKE ALL` từ `PUBLIC, anon, authenticated`)
- `private.is_fridge_member(p_fridge_id uuid) RETURNS boolean` (`SECURITY DEFINER STABLE SET search_path = ''`): kiểm tra `EXISTS (SELECT 1 FROM public.fridge_members fm WHERE fm.fridge_id = p_fridge_id AND fm.user_id = (select auth.uid()))`.
- `private.has_fridge_role(p_fridge_id uuid, p_roles text[]) RETURNS boolean` (`SECURITY DEFINER STABLE SET search_path = ''`): kiểm tra `fm.role = ANY(p_roles)`.

### 4.2. Ma trận RLS (`ENABLE ROW LEVEL SECURITY` trên toàn bộ bảng `public.*`, `TO authenticated`)

| Bảng | `SELECT` | `INSERT` | `UPDATE` | `DELETE` |
|---|---|---|---|---|
| `ingredients`, `ingredient_aliases`, `unit_conversions`, `recipes`, `recipe_details`, `recipe_ingredients` | `true` | ❌ Chặn client | ❌ Chặn client | ❌ Chặn client |
| `profiles` | `(select auth.uid()) = id` *(co-member xem qua `get_fridge_members`, không lộ `email`)* | ❌ Trigger `auth.users` | `(select auth.uid()) = id` | ❌ Chặn client |
| `user_settings` | `(select auth.uid()) = user_id` | `(select auth.uid()) = user_id` | `(select auth.uid()) = user_id` + `WITH CHECK (active_fridge_id IS NULL OR private.is_fridge_member(active_fridge_id))` | ❌ Chặn client |
| `fridges` | `private.is_fridge_member(id)` *(cột `invite_code*` bị `REVOKE SELECT`)* | ❌ Qua `create_fridge` RPC | `private.has_fridge_role(id, ARRAY['OWNER'])` | `private.has_fridge_role(id, ARRAY['OWNER'])` |
| `fridge_members` | `private.is_fridge_member(fridge_id)` | ❌ Qua `create_fridge` / `join_fridge_by_invite_code` | `private.has_fridge_role(fridge_id, ARRAY['OWNER'])` | `private.has_fridge_role(fridge_id, ARRAY['OWNER']) OR user_id = (select auth.uid())` |
| `foods` | `private.is_fridge_member(fridge_id)` | ❌ Chỉ qua RPC (`add_manual_food`, `confirm_scan`) | ❌ Chỉ qua RPC (`update_food_details`, `confirm_cooking`, `mutate_food_stock`) | ❌ Không hard-delete |
| `stock_events` | `private.is_fridge_member(fridge_id)` | ❌ Chỉ qua RPC | ❌ Bất biến | ❌ Bất biến |
| `cooking_sessions` | `private.is_fridge_member(fridge_id)` | ❌ Chỉ qua `confirm_cooking` RPC | ❌ Bất biến | ❌ Bất biến |
| `scans` | `private.is_fridge_member(fridge_id)` | `OWNER`/`EDITOR` & `created_by = (select auth.uid())` + `WITH CHECK (status IN ('UPLOADED','PROCESSING','NEEDS_REVIEW'))` | `OWNER`/`EDITOR` & `status <> 'CONFIRMED'` + `WITH CHECK (status IN ('UPLOADED','PROCESSING','NEEDS_REVIEW','FAILED','CANCELLED'))` *(chặn tự set `CONFIRMED`)* | `OWNER`/`EDITOR` & `status <> 'CONFIRMED'` |
| `scan_items` | `is_fridge_member(scans.fridge_id)` | `OWNER`/`EDITOR` & `scans.status IN ('UPLOADED','PROCESSING','NEEDS_REVIEW')` | Như `INSERT` | Như `INSERT` |
| `favorites` | `(select auth.uid()) = user_id` | `(select auth.uid()) = user_id` | ❌ Không cần | `(select auth.uid()) = user_id` |
| `private.idempotency_records`, `private.invite_join_attempts` | ❌ Không expose PostgREST + RLS 0 policy | ❌ Chỉ RPC nội bộ | ❌ Chỉ RPC nội bộ | ❌ Chỉ RPC nội bộ |

### 4.3. Storage Bucket Policy (`receipts`)
- Bucket `receipts`: `public = false`, MIME cho phép `image/jpeg`, `image/png`, `image/webp`.
- Path convention: `<fridge_id>/<scan_id>/<filename>` (luôn kiểm tra `(storage.foldername(name))[1] ~* '^[0-9a-f-]{36}$'` trước khi ép `::uuid`).
- `SELECT`: `bucket_id = 'receipts'` + prefix UUID hợp lệ + `private.is_fridge_member(prefix_uuid)`.
- `INSERT` & `DELETE`: `bucket_id = 'receipts'` + prefix UUID hợp lệ + `private.has_fridge_role(prefix_uuid, ARRAY['OWNER', 'EDITOR'])`.

---

## 5. Đặc tả các RPC Atomic & Idempotent (`SECURITY DEFINER`, `SET search_path = ''`)

**Chuẩn idempotency chung:** Với mọi RPC nhận `p_idempotency_key`, tính `v_req_hash := encode(extensions.digest(..., 'sha256'), 'hex')`. Tra `private.idempotency_records(scope_id, operation, p_idempotency_key)`:
- Trùng key + khớp `request_hash` → trả lại nguyên vẹn `response_payload` cũ.
- Trùng key + khác `request_hash` → `RAISE EXCEPTION 'IDEMPOTENCY_KEY_CONFLICT'`.

| RPC Signature | Quyền gọi | Luồng xử lý & Ràng buộc chính |
|---|---|---|
| `create_fridge(p_name text, p_idempotency_key text DEFAULT NULL)` | Authenticated | Check idempotency (`scope_id = auth.uid()`); tạo `fridges` + `fridge_members('OWNER')`; cập nhật `user_settings.active_fridge_id` nếu đang NULL. |
| `ensure_default_fridge()` | Authenticated | Dùng cho OAuth lần đầu chưa có tủ nào (`COUNT(*) = 0` trong `fridge_members`); tạo tủ mặc định. |
| `join_fridge_by_invite_code(p_code text)` | Authenticated | Kiểm tra `private.invite_join_attempts` (giới hạn vd 5 lần sai / 15 phút); đối chiếu mã còn hạn; nếu đã là member trả kết quả cũ (idempotent), ngược lại thêm `role = 'EDITOR'`. Ghi log attempt không bị rollback nhầm (trả error payload có cấu trúc khi sai mã/rate limit). |
| `rotate_fridge_invite_code(p_fridge_id uuid, p_ttl_days integer DEFAULT 7)` | `OWNER` | Validate `p_ttl_days BETWEEN 1 AND 30`; sinh mã ngẫu nhiên; cập nhật `invite_code`, `invite_code_expires_at`, `invite_code_rotated_at`. |
| `get_fridge_invite_code(p_fridge_id uuid)` | `OWNER` | Đọc `invite_code`, `invite_code_expires_at` (do bảng `fridges` bị `REVOKE SELECT`). |
| `get_fridge_members(p_fridge_id uuid)` | `OWNER` / `EDITOR` / `VIEWER` | Trả `(user_id, name, avatar_url, role, joined_at)` — không lộ `email`. |
| `update_fridge_member_role(p_fridge_id uuid, p_target_user_id uuid, p_new_role text)` | `OWNER` | Đổi `EDITOR` ↔ `VIEWER` hoặc chuyển quyền `OWNER`; chịu kiểm tra của trigger `guard_last_owner`. |
| `remove_or_leave_fridge(p_fridge_id uuid, p_target_user_id uuid)` | `OWNER` hoặc chính chủ | Cho phép rời tủ hoặc xóa thành viên; trigger `guard_last_owner` chặn xóa `OWNER` cuối cùng. |
| `add_manual_food(p_fridge_id uuid, p_payload jsonb, p_idempotency_key text)` | `OWNER` / `EDITOR` | Check idempotency (`scope_id = p_fridge_id`); tra `unit_conversions` nếu có `ingredient_id` (không có rule thì để `UNKNOWN` & `qty_base = NULL`); insert `foods` + `stock_events('PURCHASE')`. |
| `update_food_details(p_food_id uuid, ..., p_price_vnd bigint)` | `OWNER` / `EDITOR` | Lock `foods FOR UPDATE`; chỉ lô `ACTIVE` (`FOOD_NOT_ACTIVE`); cho sửa `name`, `location`, `expiry_date`, `expiry_source`, `ingredient_id`, `fallback_category`, và `price_vnd` **chỉ khi `settled_value_vnd = 0`** (`PRICE_LOCKED`, F23-B — migration `20261130000001`); cấm đụng `qty_*`, `status`, `settled_value_vnd`. |
| `confirm_scan(p_scan_id uuid, p_idempotency_key text)` | `OWNER` / `EDITOR` | Lock `scans FOR UPDATE`; check idempotency (`scope_id = scan.fridge_id`); kiểm `status = 'NEEDS_REVIEW'` và 0 item `PENDING`; với mỗi item `APPROVED`, insert `foods` (`ON CONFLICT (source_scan_item_id)`) + `stock_events('PURCHASE')`; set `scans.status = 'CONFIRMED'`. |
| `confirm_cooking(p_fridge_id uuid, p_recipe_id uuid, p_servings integer, p_items jsonb, p_idempotency_key text)` | `OWNER` / `EDITOR` | Check idempotency; xác định các `foods` ứng viên và **khóa theo `ORDER BY id ASC FOR UPDATE`** (chống deadlock); sắp xếp lại theo **FEFO (`expiry_date ASC NULLS LAST, created_at ASC, id ASC`)**; re-check đủ tồn sau lock (thiếu thì rollback); trừ lô, cập nhật `settled_value_vnd` & `status = 'CONSUMED'` khi về `0`, insert `cooking_sessions` + `stock_events('CONSUME')`. |
| `mutate_food_stock(p_food_id uuid, p_action text, p_delta_qty_display numeric, p_reason text, p_idempotency_key text)` | `OWNER` / `EDITOR` | Lock `foods FOR UPDATE`; xử lý `CONSUME`, `DISCARD`, `ADJUSTMENT_IN`, `ADJUSTMENT_OUT`. Với `ADJUSTMENT_IN`, cập nhật `initial_qty_* = GREATEST(initial_qty_*, new_qty_*)` để không làm sai tỷ lệ. Với `CONSUME`/`DISCARD` đưa lô về `0`, `delta_value_vnd := remaining_vnd` để `SUM(CONSUME + DISCARD) = price_vnd`. |
| `get_fridge_analytics(p_fridge_id uuid, p_from_ts timestamptz DEFAULT NULL, p_to_ts timestamptz DEFAULT NULL)` | `OWNER` / `EDITOR` / `VIEWER` | Trả tách bạch `total_purchased_vnd`, `total_consumed_vnd`, `total_discarded_vnd` (waste), `active_expired_value_vnd` (`ACTIVE` & `expiry_date < CURRENT_DATE`), đếm lô và `category_distribution` (`COALESCE(i.category, f.fallback_category)`). |

---

## 6. Bảng kiểm tra Invariants

| Invariant (`DATA_MODEL.md` & `data/README.md`) | Cơ chế bảo đảm ở Schema / RLS / RPC |
|---|---|
| 1. Không sửa tồn kho trực tiếp từ client | RLS chặn toàn bộ `INSERT/UPDATE/DELETE` client trên `foods`, `stock_events`, `cooking_sessions`; tách `update_food_details` (metadata) khỏi `mutate_food_stock` (số lượng/trạng thái). |
| 2. Hai lần nhập khác ngày/giá/hạn là 2 lô riêng | Mỗi lần gọi `add_manual_food` hoặc mỗi item `confirm_scan` tạo 1 bản ghi `foods` độc lập (`source_scan_item_id` 1:1). |
| 3. Nấu ăn FEFO + quy đổi + kiểm đủ + concurrency | `confirm_cooking` khóa `ORDER BY id ASC FOR UPDATE`, sắp FEFO (`expiry_date ASC NULLS LAST`), re-check lượng tồn sau lock, rollback khi thiếu. |
| 4. OCR receipt không suy đoán hạn dùng | `scans.source_type = 'RECEIPT'` mặc định `expiry_date = NULL`, `expiry_source = 'NONE'`. |
| 5. `EXPIRED` ≠ `DISCARDED` | Quá hạn tính động theo `expiry_date < CURRENT_DATE` trên `status = 'ACTIVE'`; `DISCARDED` chỉ phát sinh qua `mutate_food_stock('DISCARD')`; `get_fridge_analytics` tách 2 chỉ số độc lập. |
| 6. Membership check server & chống dò `invite_code` | Private helpers `SECURITY DEFINER`, `REVOKE SELECT (invite_code)` trên `fridges`, RPC `get_fridge_invite_code` cho `OWNER`, rate-limit trong `join_fridge_by_invite_code`. |
| 7. Idempotency chống double write | `private.idempotency_records(scope_id, operation, idempotency_key)` + `request_hash` + `UNIQUE(source_scan_item_id)` + `UNIQUE(fridge_id, idempotency_key)`. |
| 8. Tính toàn vẹn hạch toán VND & đơn vị `UNKNOWN` | `stock_events` lưu `delta_qty_display` (`NOT NULL`) và `delta_qty_base` (nullable khi `UNKNOWN`); `settled_value_vnd <= price_vnd` và lấy trọn `remaining_vnd` khi lô về `0`. |
