# FridgeWise — Database Audit & Supabase Migration Plan

> **Tài liệu tổng hợp cuộc trao đổi ngày 18/11/2026** về dữ liệu `data/`, tính đúng đắn của báo cáo audit ban đầu, định hướng thiết kế PostgreSQL/Supabase và kế hoạch trước khi import.  
> **Trạng thái:** REVIEW / DESIGN PROPOSAL — **chưa import, chưa chạy migration và chưa xác thực production**.

## 1. Mục tiêu và phạm vi

FridgeWise là ứng dụng quản lý thực phẩm/tủ lạnh, dùng OCR hóa đơn và nhãn, theo dõi số lượng và hạn sử dụng, gợi ý món ăn, ghi nhận nấu ăn, gửi nhắc hạn và báo cáo mức mua/dùng/vứt bỏ. Mục tiêu của audit là:

1. Kiểm tra lỗi thực tế trong các CSV trước khi import vào Supabase.
2. Xác định những phần còn thiếu để hỗ trợ nghiệp vụ của ứng dụng mobile.
3. Đề xuất schema PostgreSQL, các nguyên tắc về RLS, index, tìm kiếm và xử lý giao dịch atomic.
4. Đưa ra trình tự làm sạch dữ liệu, migration, import và kiểm thử.

**Nguồn dữ liệu đã có trong cuộc hội thoại:** `data.zip`, gồm 11 CSV (4 có dữ liệu, 7 chỉ có header); báo cáo đánh giá của người dùng; phần phân tích và đề xuất được thảo luận. **Giới hạn:** chưa được đối chiếu đầy đủ cả 25 màn hình với đúng phiên bản `README.md` và `docs/DATA_MODEL.md` của ứng dụng. Đánh giá về mức độ bao phủ 25 màn hình vì vậy là nhận định kiến trúc, **chưa phải chứng nhận nghiệm thu UI**.

Các khái niệm được phân biệt trong tài liệu:

- **Đã xác minh:** quan sát/đếm được trực tiếp từ CSV đính kèm, hoặc các kết quả đã báo trong cuộc hội thoại.
- **Đề xuất:** phương án thiết kế cần chốt và triển khai, không phải schema hiện đang chạy trên Supabase.
- **Cần kiểm thử:** những nhận định phải xác minh qua migration, Supabase, backend hoặc mobile.

## 2. Kiểm kê dữ liệu nguồn

| File trong `data/` | Số bản ghi | Tình trạng |
|---|---:|---|
| `Ingredients_rows.csv` | 1.409 | Có dữ liệu |
| `Recipe_rows.csv` | 218 | Có dữ liệu |
| `RecipeDetail_rows.csv` | 218 | Có dữ liệu |
| `RecipeIngredient_rows.csv` | 3.214 | Có dữ liệu |
| `profiles_rows.csv` | 0 | Chỉ có header |
| `fridges_rows.csv` | 0 | Chỉ có header |
| `fridge_members_rows.csv` | 0 | Chỉ có header |
| `foods_rows.csv` | 0 | Chỉ có header |
| `scans_rows.csv` | 0 | Chỉ có header |
| `scan_items_rows.csv` | 0 | Chỉ có header |
| `favorites_rows.csv` | 0 | Chỉ có header |

**Lưu ý:** bảy bảng nghiệp vụ trống không tự thân là lỗi. Không cần tạo dữ liệu người dùng giả để “lấp” chúng trước khi import catalog. Nên seed dữ liệu kiểm thử vào môi trường riêng và để dữ liệu production phát sinh từ Supabase Auth cùng các thao tác thực tế của app.

### 2.1. Các điểm thiết kế tốt cần giữ

- Các liên kết catalog không có bản ghi mồ côi theo kết quả audit: `recipe_details.recipeId → recipes.id` **218/218**; `recipe_ingredients.recipeId → recipes.id` **3.214/3.214**; `recipe_ingredients.ingredientId → ingredients.id` **3.214/3.214**.
- Phân biệt giá trị người dùng đọc (`qty_display`, `unit_display`) với giá trị máy tính toán (`qty_base`, `base_unit`) ở `foods` và `scan_items` là đúng hướng. Tuy nhiên hai CSV này đang trống, nên chưa thể khẳng định quy đổi chạy đúng với dữ liệu thực tế.
- Có `raw_name`, `price_vnd`, `unit_price_vnd`, `source_type` giúp lưu chứng cứ OCR thay vì chỉ lưu kết quả suy đoán.
- Tên nguyên liệu dùng trong công thức có thể chứa cách sơ chế/trình bày (ví dụ “Hành tím băm”, “Gừng cắt sợi”), còn `ingredientId` trỏ đến nguyên liệu chuẩn. Phải giữ hai lớp thông tin này.
- Theo đánh giá đã thảo luận, **1.093/3.214** dòng tên nguyên liệu trong công thức mang diễn đạt khác tên nguyên liệu chuẩn; nên giữ tên gốc để hiển thị.

## 3. Các vấn đề dữ liệu xác nhận từ audit

### 3.1. Đơn vị và định lượng — **P0: nghiêm trọng**

| Kiểm tra | Kết quả | Hậu quả |
|---|---:|---|
| `ingredients.base_unit = 'pcs'` | 1.409/1.409 | Gán đơn vị đếm cho cả thịt, dầu, sữa, gia vị… |
| `ingredients.pcs_to_gram` rỗng | 100% | Không có căn cứ để quy đổi đơn vị đếm sang gram |
| `recipe_ingredients.qty_base` rỗng | 3.214/3.214 | Không thể đối chiếu định lượng với kho |
| `recipe_ingredients.base_unit` rỗng | 3.214/3.214 | Không xác định chiều đo chuẩn |
| `recipe_ingredients.is_estimate = true` | 1.737/3.214 (~54,0%) | Hơn nửa dòng không thể tính lượng theo phép so sánh số học trực tiếp |
| Có định lượng nguồn | 1.477/3.214 (~46,0%) | Vẫn cần parse và kiểm tra đơn vị |
| Số kiểu đơn vị khác rỗng | 24 | Alias/cách viết không thống nhất |
| Chuỗi phân số/hỗn số | 116 dòng theo lượt audit | Import trực tiếp vào `numeric` có thể lỗi |

Ví dụ biểu diễn lượng: `1/2`, `1 1/2`, `1 3/4`, `2/3`. Các kiểu unit đã được nêu trong cuộc hội thoại: `g`/`gr`, `l`/`lít`/`lit`, `M`/`muỗng canh`, `m`, `củ`/`Củ`, `chén`, `bó`, `nhánh`, `tai`, `tép`.

**Quyết định thiết kế:**

- Giữ **`quantity_text`** (nguyên văn) và thêm **`quantity_num`** (`numeric`, parse được phân số/hỗn số; `NULL` nếu không xác định).
- Chia ba chiều đo chính: **MASS → g**, **VOLUME → ml**, **COUNT → pcs**.
- **Không** áp dụng mặc định `1 pcs = X g` cho mọi nguyên liệu.
- Đơn vị theo ngữ cảnh như `củ`, `bó`, `nhánh`, `chén`, `muỗng`, `tép` cần quy tắc có nguồn; việc quy đổi giữa COUNT và MASS thường phải phụ thuộc nguyên liệu.
- Chỉ coi `M = 15 ml`, `m = 5 ml` khi quy ước dữ liệu nguồn thực sự xác nhận cách hiểu đó; cần ghi rõ quy tắc và độ tin cậy. Đối với muối/đường/bột, thể tích không tương đương trực tiếp khối lượng.
- Lưu **`conversion_status`** hoặc thông tin tương đương (`EXACT`/`ESTIMATED`/`UNKNOWN`); khi chưa quy đổi được, `qty_base = NULL`, không điền 0.
- Các dòng `is_estimate = true` xử lý theo sự hiện diện, độ tin cậy hoặc sự xác nhận của người dùng thay vì giả định “đủ số lượng”.

### 3.2. Chất lượng catalog và khóa ngoại

- **33** nguyên liệu có `category = 'Cần rà soát'`. Trong đó **27/33** được ít nhất một dòng công thức tham chiếu, tổng **32 tham chiếu** theo lượt audit. **Không xóa đồng loạt.** Phân nhóm thành nguyên liệu hợp lệ, ghi chú, vật dụng, hoặc nhóm nhiều nguyên liệu; sửa tham chiếu rồi mới loại bỏ nếu phù hợp.
- `Hạt nêm` có **2 UUID**, được tham chiếu lần lượt **100** và **33** lần. Chỉ gộp sau khi kiểm tra ý nghĩa và cập nhật toàn bộ FK; lập bảng ánh xạ UUID cũ → mới.
- **189** dòng `recipe_ingredients` trùng cặp `(recipeId, ingredientId)` với dòng đã xuất hiện, nằm trong **181 nhóm**, tổng **370 dòng** thuộc các nhóm trùng theo lượt audit. Có thể hợp lệ nếu một nguyên liệu dùng ở nhiều công đoạn. **Không thêm `UNIQUE(recipe_id, ingredient_id)` một cách máy móc.**
- **601/1.409** nguyên liệu được công thức tham chiếu; **808** nguyên liệu chưa có công thức sử dụng. Không tự động xóa 808 nguyên liệu vì vẫn hữu ích cho quản lý tủ và OCR.
- **5** dòng `recipe_details.servings = 0`: sửa thành `NULL` khi không rõ, hoặc số dương khi có bằng chứng; thêm `CHECK (servings > 0)` (constraint vẫn cho phép `NULL` nếu cột nullable).
- **2** công thức thiếu `time`, **2** thiếu `description`; nên chấp nhận `NULL` và xử lý fallback trên UI, không tự bịa dữ liệu.
- Một `video_id = ANwTPxELZok` được dùng ở hai món: `Miến gà trộn` và `Miến măng trộn`. Cần kiểm tra nội dung video, không mặc định video ID phải unique nếu một video có thể mô tả nhiều món.

### 3.3. Ảnh và tài nguyên

- `ingredients.image_url`: **1.032** đường dẫn tương đối `/assets/*.webp` và **377** dòng trống.
- `recipes.image_url`: **218** URL ảnh bên ngoài theo lượt audit; phụ thuộc độ ổn định và quyền sử dụng nguồn ngoài.
- Các đường dẫn tương đối chủ yếu tái sử dụng tập ảnh đại diện nhóm thực phẩm, không nhất thiết là 1.032 ảnh khác nhau. **Không upload bản sao theo từng dòng.**
- Đề xuất upload từng asset thực tế vào Supabase Storage hoặc đóng gói asset nội bộ trong Android, đồng thời lưu `storage_path`/URL có thể resolve được; thiết lập fallback khi ảnh trống.
- `data.zip` không chứa file ảnh `.webp` thực tế; chưa xác nhận các ảnh tồn tại/hiển thị hay quyền mirror ảnh nguồn.

## 4. Các lỗ hổng nghiệp vụ so với app

### 4.1. Thiếu lịch sử tồn kho (`stock_events`) — **P0**

`foods` chỉ phản ánh trạng thái/số lượng hiện tại, không đủ để phân biệt: đã mua, đã nấu/dùng, đã vứt bỏ, được điều chỉnh thủ công. Cần sổ cái event append-only. **Hết hạn (EXPIRED) ≠ đã vứt (DISCARDED)**; không suy luận lượng vứt từ `expiry_date`.

### 4.2. Thiếu cấu hình và lịch sử thông báo — **P1**

Thêm `user_settings` (timezone, thời điểm nhắc, giờ yên lặng, khoảng nhắc) và `notifications` (người nhận, loại, trạng thái đọc, dedup, thời gian tạo). Việc gửi push cần một backend job/Edge Function và thiết kế retry; hai bảng không tự gửi notification.

### 4.3. Thiếu nguồn hạn dùng và vòng đời lô — **P0/P1**

`foods` và `scan_items` cần `expiry_source`, ví dụ `LABEL`, `USER_INPUT`, `ESTIMATED`, `NONE`. `foods` nên lưu trạng thái đời sống lô (`ACTIVE`, `CONSUMED`, `DISCARDED`); trạng thái “quá hạn” nên **được tính từ ngày**, không đồng nhất với discard. Không hard-delete lô nếu còn dùng cho thống kê/lịch sử.

### 4.4. Lượt thích và favorites — **P2**

`favorites` là quan hệ người dùng–công thức; `recipes.like_count` có nguy cơ lệch nếu được cập nhật độc lập. Chưa nhất thiết cần trigger ngay ở quy mô 218 recipe: có thể truy vấn count từ `favorites`, hoặc dùng view. Nếu cột `like_count` trong CSV là chỉ số từ nguồn ngoài, **không được tự đồng nhất** nó với lượng favorite nội bộ. Cần định nghĩa hai chỉ số trước khi đồng bộ.

### 4.5. Join fridge qua invite code — **P0 bảo mật**

Thêm `UNIQUE` cho `invite_code` (hoặc ưu tiên lưu hash code), expiration/rotate và rate limiting. Không cấp client quyền dò toàn bộ bảng `fridges` thông qua RLS chỉ để tìm code. Dùng RPC có xác thực `join_fridge_by_invite_code(code)` với kiểm tra quyền, thời hạn và giới hạn thao tác.

## 5. Schema mục tiêu — 17 bảng cốt lõi (đề xuất)

Giữ 11 bảng hiện tại, thêm 6 bảng. Đây là **baseline kiến trúc**; có thể bổ sung bảng nếu đối chiếu 25 màn hình cho thấy cần thiết, không phải một migration đã thi hành.

| Nhóm | Bảng | Nguồn | Vai trò |
|---|---|---|---|
| Auth | `profiles` | Có | Hồ sơ gắn với `auth.users` |
| Auth | `user_settings` | **Thêm** | Cấu hình nhắc hạn/timezone |
| Shared fridge | `fridges` | Có | Tủ lạnh và mã mời |
| Shared fridge | `fridge_members` | Có | Membership và vai trò |
| Catalog | `ingredients` | Có | Nguyên liệu chuẩn |
| Catalog | `ingredient_aliases` | **Thêm** | Alias, tên OCR, tìm kiếm |
| Catalog | `unit_conversions` | **Thêm** | Quy tắc đổi đơn vị có ngữ cảnh |
| Inventory | `foods` | Có | Các lô thực phẩm/tồn kho |
| Inventory | `stock_events` | **Thêm** | Ledger biến động tồn kho |
| OCR | `scans` | Có | Lần quét hóa đơn/nhãn |
| OCR | `scan_items` | Có | Dòng OCR, review, mapping |
| Recipe | `recipes` | Có | Thông tin món ăn |
| Recipe | `recipe_details` | Có | Thời gian, khẩu phần, hướng dẫn |
| Recipe | `recipe_ingredients` | Có | Thành phần và lượng nguồn |
| Recipe | `favorites` | Có | Món yêu thích theo user |
| Cooking | `cooking_sessions` | **Thêm** | Một lần nấu và idempotency |
| Notification | `notifications` | **Thêm** | Thông báo và trạng thái đọc |

**Các nguyên tắc chuẩn hóa:**

- UUID cho các khóa (thường `DEFAULT gen_random_uuid()`), `timestamptz` cho mốc thời gian, `date` cho hạn dùng, `bigint` cho VND, `numeric` cho số lượng.
- `CHECK` cho các enum-like và số không âm. Nếu số lượng không có dữ liệu đáng tin, dùng `NULL` đúng nghĩa, không ép 0.
- FK theo đúng cardinality, tránh unique constraint làm mất công đoạn nấu hoặc tham chiếu cần thiết.
- Giữ raw OCR/raw quantity để có thể debug, sửa mapping và tái xử lý.
- `updated_at` trigger cho bảng mutable (`profiles`, `fridges`, `foods`…), trigger tạo `profiles` từ `auth.users` phải có chính sách lỗi/transaction rõ ràng.
- Không cho client cập nhật trực tiếp những trường làm thay đổi kho mà không ghi ledger.

### 5.1. `foods` — tồn kho theo lô

Một nguyên liệu mua hai lần có hạn dùng khác nhau phải là **hai lô**. Dashboard có thể aggregate; nghiệp vụ FEFO cần giữ từng lô.

Các cột mục tiêu quan trọng: `id`, `fridge_id`, `ingredient_id` (nullable khi chưa match), `name`, `raw_name`, `qty_display`, `unit_display`, `qty_base`, `base_unit`, `conversion_status`, `expiry_date`, `expiry_source`, `status`, `price_vnd`, `source_scan_item_id`, `created_at`, `updated_at`. Có thể giữ các cột cũ hữu ích như `location`, `purchased_at`, `source_type`, `unit_price_vnd`.

- `ACTIVE`, `CONSUMED`, `DISCARDED` là ví dụ giá trị vòng đời; cần ràng buộc nghiệp vụ cụ thể khi quantity về 0.
- `EXPIRED` được tính theo `expiry_date` và ngày hiện tại, **không** phải bằng chứng vứt bỏ.
- Đơn vị không tương thích thì không tính phép trừ và không tự báo “đủ”.

### 5.2. `stock_events` — lịch sử biến động

Cột tối thiểu: `id`, `fridge_id`, `food_id`, `event_type`, `delta_qty_base`, `base_unit`, `actor_id`, `cooking_session_id` (nullable), `scan_item_id` (nullable), `idempotency_key`, `created_at`.

Các event đề xuất: `PURCHASE`, `CONSUME`, `DISCARD`, `ADJUSTMENT_IN`, `ADJUSTMENT_OUT`.

**Invariant:** thay đổi `foods.qty_base` và insert `stock_events` phải trong **cùng transaction**; ledger không cho sửa/xóa tùy ý. Báo cáo mua, dùng, bỏ phải được suy ra từ đúng loại event, không chỉ từ tồn hiện tại. Cần thống nhất cách tính tiền tiêu hao theo phần lô và cách xử lý hoàn tiền/điều chỉnh nếu app hỗ trợ.

### 5.3. `recipe_ingredients` — nguồn + số chuẩn hóa

Giữ `name`, `quantity`, `unit` gốc (hoặc migrate sang `quantity_text` nhưng phải giữ nguyên dữ liệu nguồn). Thêm `quantity_num`, `qty_base`, `base_unit`, `conversion_status`, vẫn giữ `is_estimate`. Không áp dụng `UNIQUE(recipe_id, ingredient_id)` khi chưa giải quyết trường hợp cùng nguyên liệu ở nhiều bước.

### 5.4. `scans` / `scan_items` — OCR có thể kiểm chứng

- `scans`: giữ các thông tin hóa đơn, trạng thái; cân nhắc `confirmed_at`, `confirmed_by`, `error_message`, `ocr_version`.
- `scan_items`: giữ `raw_name`, kết quả parse và match; cân nhắc `line_number`, `review_status`, `expiry_source`, `conversion_status`, `confidence_score`.
- OCR hóa đơn không mặc nhiên biết hạn dùng. Nếu chưa có nhãn hoặc user xác nhận, để nguồn hạn dùng `NONE`/chưa xác định.

### 5.5. `ingredient_aliases` / `unit_conversions`

- Alias: tên nguồn, tên normalized, `ingredient_id`, loại alias, mức tin cậy, nguồn và trạng thái duyệt. Cần ngăn alias quá rộng dẫn đến match sai (`bò Úc` và `thịt bò` có thể có ngữ cảnh thương mại khác nhau).
- Conversion: từ đơn vị → đơn vị, chiều đo, hệ số, tùy chọn `ingredient_id`, nguồn quy tắc và confidence. Chỉ cho phép đổi khi có quy tắc hợp lệ; không biến COUNT thành MASS theo con số chung.

### 5.6. Recommendation theo độ chắc chắn

Ba trạng thái:

1. `AVAILABLE`: nguyên liệu có và **đủ** với định lượng quy đổi hợp lệ.
2. `POSSIBLY_AVAILABLE`: có nguyên liệu nhưng lượng chưa rõ/không quy đổi được, hoặc dữ liệu recipe chỉ là ước lượng.
3. `MISSING`: không có hoặc chắc chắn không đủ.

Đầu ra UI có thể chia `Nấu được`, `Có thể nấu`, `Thiếu nguyên liệu`; không tuyên bố chắc chắn “nấu được” chỉ vì trùng tên.

## 6. Thiết kế Supabase/PostgreSQL

### 6.1. RLS và bảo mật

- Bật RLS cho các bảng được truy cập qua `public`; các catalog `ingredients`, `recipes`, `recipe_details`, `recipe_ingredients` chỉ cho client đọc nếu đó là chính sách sản phẩm.
- Mọi nghiệp vụ thuộc fridge phải kiểm tra membership, không chỉ dựa vào `fridge_id` do Android gửi.
- Dùng `TO authenticated`, và trong policy dùng `(select auth.uid())` khi phù hợp để giảm đánh giá lặp per-row.
- Tránh đệ quy RLS trên `fridge_members`: helper `SECURITY DEFINER`, `STABLE` nếu phù hợp, `SET search_path = ''`, truy cập bảng với tên schema đầy đủ; quản lý `REVOKE`/`GRANT` chặt. Ưu tiên helper trong schema `private` **không expose qua Data API**; xác minh chính sách thực tế bằng test.
- RPC join fridge thông qua code phải có validate, expiry, giới hạn brute-force và không để lộ danh sách fridge.
- Android sử dụng **publishable key** (hoặc legacy anon key nếu dự án cũ) và session JWT; **không bao giờ** nhúng service-role/secret key vào APK.

### 6.2. Indexing theo truy vấn thực tế

Ví dụ (chỉ thực thi sau khi các bảng/cột/constraint đã tồn tại):

```sql
CREATE INDEX idx_foods_active_expiry
  ON public.foods (fridge_id, expiry_date)
  WHERE status = 'ACTIVE';

CREATE INDEX idx_scans_fridge_created
  ON public.scans (fridge_id, created_at DESC);

CREATE INDEX idx_stock_events_fridge_created
  ON public.stock_events (fridge_id, created_at DESC);

CREATE INDEX idx_recipe_ingredients_ingredient
  ON public.recipe_ingredients (ingredient_id);
```

Bổ sung index cho các FK chưa được PK/composite index bao phủ: `fridge_members(user_id/fridge_id)`, `foods(ingredient_id)`, `scan_items(scan_id)`, `recipe_ingredients(recipe_id)`, `stock_events(food_id)`… Thực tế cần kiểm `EXPLAIN ANALYZE`, Supabase Advisors và index trùng trước khi chốt.

### 6.3. Tìm kiếm tiếng Việt

- Khởi đầu bằng `unaccent` + `pg_trgm` và GIN trigram index cho tên nguyên liệu/món, kết hợp `ingredient_aliases` và xử lý chuẩn hóa `search_text`.
- **Không dùng trực tiếp `unaccent()` STABLE trong stored generated column/index expression đòi IMMUTABLE.** Có thể dùng wrapper IMMUTABLE với quy tắc dictionary được kiểm soát nhưng cần chính sách reindex khi dictionary thay đổi.
- Phương án ưu tiên lúc đầu: **cột `search_text` thông thường**, được cập nhật bởi import pipeline/trigger và có test, dễ audit hơn việc giả định `unaccent` luôn bất biến.
- Chưa cần Elasticsearch cho catalog khoảng 1.409 nguyên liệu, 218 công thức.

### 6.4. `recipes.like_count`

Không vội tạo trigger chỉ vì có cột này. Trước tiên cần xác định `like_count` có phải số từ nguồn recipe ngoài hay count `favorites` nội bộ. Ở quy mô nhỏ có thể `COUNT(*)`/view theo `favorites`; chỉ cache/trigger khi có nhu cầu và đã định nghĩa semantics.

## 7. RPC atomic và tính đúng đắn dưới concurrent requests

### 7.1. `confirm_scan`

Quy trình trong **một transaction**:

1. Xác thực JWT, quyền ghi vào fridge.
2. Lock bản ghi scan, kiểm tra trạng thái; nếu đã confirm với idempotency key hợp lệ, trả về kết quả cũ.
3. Validate tất cả `scan_items` đã được review, số lượng/unit, source hạn dùng và mapping.
4. Insert lô `foods`, tạo `stock_events` tương ứng.
5. Chuyển `scans.status` sang confirmed; lưu actor và thời gian; commit nguyên tử.

Không để việc mạng yếu/retry sinh hai lô từ một hóa đơn.

### 7.2. `confirm_cooking`

Quy trình trong **một transaction**:

1. Kiểm tra user, fridge, idempotency key và `cooking_sessions`.
2. Tính lượng tiêu hao theo khẩu phần; phân loại các nguyên liệu không định lượng/không chuyển đổi được.
3. Lựa chọn các lô theo FEFO (`expiry_date ASC NULLS LAST`).
4. Khóa các lô cần thay đổi bằng `FOR UPDATE` theo thứ tự nhất quán; **kiểm tra lại lượng tồn sau khi có lock**.
5. Nếu đủ, trừ kho và tạo các event `CONSUME`; hoàn tất session.
6. Nếu không đủ, rollback an toàn; không có tình trạng số lượng âm hoặc ghi lịch sử một phần.

**Test bắt buộc:** hai thành viên cùng xác nhận dùng một lô vào cùng thời điểm; tổng lượng tiêu hao không vượt quá tồn ban đầu, dù hai request đến gần nhau. Cả hai RPC cần xử lý retry theo **idempotency key có scope rõ ràng**, tốt nhất lưu kết quả nghiệp vụ để trả lại nhất quán.

## 8. Kế hoạch triển khai và thứ tự ưu tiên

| Phase | Việc cần làm | Deliverable/gate |
|---|---|---|
| **1 — Làm sạch dữ liệu (P0)** | Parse phân số; chuẩn unit; xử lý `is_estimate`; sửa `servings=0`; phân loại 33 dòng; gộp alias/UUID có kiểm soát; kiểm ảnh | CSV sạch/staging, mapping cũ→mới, báo cáo dòng thay đổi/không chắc chắn |
| **2 — Schema & migration (P0)** | 17 bảng mục tiêu, FK, CHECK, RLS, indexes, triggers, RPC, helper membership, policies | SQL migration chạy được trên Supabase local; test security và concurrency |
| **3 — Catalog import (P0)** | Import qua staging; thứ tự `ingredients` & `recipes` → `recipe_details` & `recipe_ingredients`; kiểm integrity; kiểm ảnh | Báo cáo đối soát row counts, FK, checksum/lineage, Supabase Advisors |
| **4 — App integration (P1)** | Auth, shared fridge, OCR review, tồn kho, FEFO, cooking, discard, favorites, notification, analytics | E2E test và screenshot/log evidence từ thao tác thật |

**Không import thẳng CSV bẩn vào production rồi sửa tại chỗ.** Giữ nguyên dữ liệu gốc và phiên bản script chuyển đổi; mỗi quy tắc sửa cần có report hoặc bảng mapping để có thể tái lập kết quả.

### Acceptance criteria đề nghị

- [ ] Không có orphan FK sau import; mỗi bản ghi bị gộp/loại đều có lý do và mapping truy vết.
- [ ] Không có `servings = 0`; giá trị không chắc chắn không bị thay thành số giả định.
- [ ] Không có `qty_base` quy đổi sai chiều đo hoặc không có căn cứ; `UNKNOWN` phải được biểu diễn rõ.
- [ ] RLS không cho phép user A xem/sửa dữ liệu fridge mà họ không thuộc về; không dò được invite code qua API public.
- [ ] OCR confirmation lặp không nhân đôi foods/events.
- [ ] Cooking đồng thời không tạo số tồn âm, không ghi lệch ledger.
- [ ] Tất cả biến động tồn kho hợp lệ đều có event; không tính quá hạn như discard.
- [ ] App Android tải được ảnh hoặc sử dụng fallback; không phụ thuộc đường dẫn `/assets` không tồn tại trên mobile.
- [ ] Supabase Advisors không có vấn đề security nghiêm trọng; cảnh báo performance được xem xét và ghi rõ quyết định.
- [ ] Đối chiếu luồng thật của 25 màn hình trước khi chốt phạm vi production.

## 9. Các điểm chưa xác minh và quyết định còn mở

1. **25 màn hình:** cần phiên bản chính xác của README/proposal và `docs/DATA_MODEL.md` để mapping từng màn hình → API → bảng/RPC, tránh thiết kế thừa hoặc thiếu (ví dụ shopping lists, notification delivery, device tokens).
2. **Đơn vị:** cần phê duyệt dictionary/semantics của `M`, `m`, `chén`, `củ`, `bó`…; không lấy quy tắc nấu ăn phổ thông thay cho dữ liệu nguồn khi có rủi ro sai.
3. **33 dòng cần rà soát, 2 UUID `Hạt nêm`, 189 dòng lặp cặp recipe–ingredient:** cần xuất báo cáo row-level và quyết định sửa từng trường hợp trước khi migration.
4. **Ảnh:** cần các asset gốc, kiểm tra quyền sử dụng ảnh ngoại và chiến lược Storage/CDN.
5. **Authentication/notification:** cần chọn luồng push thực tế và thời gian gửi phù hợp múi giờ người dùng.
6. **Analytics:** cần đặc tả cách tính giá trị thực phẩm đã dùng/vứt so với tiền mua, đặc biệt phần dùng dở, chiết khấu và điều chỉnh.
7. **Production:** chưa có bằng chứng database Supabase đã chạy migration, RLS/policy đã test, query plan đã đo hay mobile E2E đã pass.

## 10. Kết luận

**Dữ liệu chưa sẵn sàng import production**, dù cấu trúc liên kết giữa bốn bảng catalog nhìn chung tốt. Những việc có tác động lớn nhất là:

1. **Chuẩn hóa định lượng có căn cứ**, giữ `quantity_text`, ba chiều đo g/ml/pcs, và tình trạng conversion không chắc chắn.
2. **Bổ sung stock ledger và atomic RPC** để giữ đúng tồn kho trong môi trường dùng chung, không nhầm hết hạn với vứt bỏ.
3. **Làm sạch bằng staging, không xóa tùy tiện**, vì các dòng cần rà soát vẫn được recipe tham chiếu.
4. **Bảo mật Supabase từ thiết kế**, đặc biệt membership RLS, invite codes, key Android và quyền RPC.

**17 bảng là đề xuất xuất phát**, không phải số lượng bắt buộc cuối cùng. Chỉ chốt migration sau khi kiểm tra chức năng app, quy tắc đơn vị, dữ liệu bất thường và test nghiệp vụ đồng thời.

---

*README này tổng hợp nội dung và kết luận trong cuộc hội thoại; không phải chứng nhận đã triển khai hoặc kiểm định trên dự án Supabase đang hoạt động.*
