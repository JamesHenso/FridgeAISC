# F11 — Quét nhãn sản phẩm: data/API & UI contract (FW-F11-A)

> **Jira:** SCRUM-57 · **Sprint:** FW-W3 · **Phụ thuộc:** FW-PL-02 (schema), FW-PL-03 (API conventions), FW-PL-05 (Supabase/RLS) — đều có trong repo.
>
> **Trạng thái:** Chờ review. Tài liệu này **bổ sung phần riêng cho nhãn** vào OCR pha 1 đã merge (PR #55): [PRD F11–F15](../features/F11-F15-ocr-intake-prd.md), [design spec](../superpowers/specs/2026-11-25-ocr-intake-design.md), [`backend/openapi.yaml`](../../backend/openapi.yaml). Không lặp lại luồng hóa đơn, không đổi hợp đồng hóa đơn. Chỉ một quyết định cần migration (§3 D3, chờ duyệt); phần còn lại dùng route/RPC đã có.
>
> **Nguồn đối chiếu:** code trên `develop` tại `bec9724` (đọc ngày 2026-12-02). Câu hỏi còn mở ở §9.

## 1. Phạm vi

F11 có hai chế độ dùng chung pipeline `scans` → `scan_items`:

| Chế độ | Khi nào dùng | Kết quả |
|---|---|---|
| `PRODUCT_LABEL` — nhãn sản phẩm / tem cân | Mua lẻ một món có tem (MEATDeli, WinMart, GO!, bao bì in NSX/HSD) | **Tạo lô mới** qua `confirm_scan` (giống hóa đơn, 1 ảnh) |
| `EXPIRY_LABEL` — tem hạn dùng | Món **đã có trong tủ** nhưng chưa có / sai HSD | **Ghi HSD vào lô có sẵn** (`update_food_details`), không tạo lô |

| Đã có trên `develop` (PR #55) | F11-B phải làm thêm |
|---|---|
| Chọn chế độ *Nhãn sản phẩm*, chụp 1 ảnh, upload Storage, `POST /scans/{id}/process` | Hiện **NSX** và nhãn nguồn HSD ("Từ nhãn") ở bước rà soát (§5.2) |
| Gemini đọc `expiry_date` + `manufactured_at`; audit đặt `expiry_source = LABEL` khi có HSD | **Lưu NSX** (§3 D3) — hiện bị bỏ ở bước audit |
| Rà soát, sửa nhanh từng dòng (có HSD), `confirm_scan` idempotent | Luồng **quét tem HSD cho lô có sẵn** từ màn Chi tiết lô F23 (§4.2) |
| Lỗi `403/409/429/503` → `ScanFailure` | Nút **Nhập tay** khi quét thất bại (§4.3) |
| Enum `EXPIRY_LABEL` ở DB, backend, Android domain | Lối vào UI cho `EXPIRY_LABEL` (chưa có ở bất kỳ màn nào) |

**Ngoài phạm vi:** quét mã vạch cân `20/21/22`, chip ước tính HSD `+2/+4/+7` (PRD pha 2), suy HSD từ NSX + hạn dùng in sẵn kiểu "12 tháng kể từ NSX" (§9 Q3), thay đổi luồng hóa đơn.

## 2. Dữ liệu và route có sẵn

- **`scans`**: `source_type ∈ {RECEIPT, EXPIRY_LABEL, PRODUCT_LABEL}`, `status ∈ {UPLOADED, PROCESSING, NEEDS_REVIEW, CONFIRMED, FAILED, CANCELLED}`, `bill_storage_paths text[]` (nhãn: đúng 1 ảnh). Quota `OCR_DAILY_QUOTA_PER_FRIDGE` (mặc định 20 lượt/tủ trong 24 giờ) đếm cả scan nhãn.
- **`scan_items`**: `expiry_date date`, `expiry_source ∈ {LABEL, USER_INPUT, ESTIMATED, NONE}`, `qty_display/unit_display` (khối lượng tịnh hoặc số gói), `unit_price_vnd`, `price_vnd`, `review_status`, `audit_flags`. **Không có cột NSX.**
- **Route Express** (đều yêu cầu JWT, `OWNER`/`EDITOR` để ghi): `POST /fridges/{fridge_id}/scans`, `POST /scans/{scan_id}/process`, `GET /scans/{scan_id}`, `PATCH /scans/{scan_id}/items/{item_id}`, `POST /scans/{scan_id}/confirm` (bắt buộc `Idempotency-Key`), `POST /scans/{scan_id}/cancel`.
- **RPC `update_food_details`** (F23, migration `20261130000001`): nhận `p_expiry_date` + `p_expiry_source` (`LABEL` hợp lệ theo CHECK), chặn lô không `ACTIVE` bằng `FOOD_NOT_ACTIVE`.
- **Backend khi thiếu `GEMINI_API_KEY`**: server vẫn chạy, `POST /scans/{id}/process` trả `503 SERVICE_UNAVAILABLE` → Android `ScanFailure.ProviderUnavailable`.

## 3. Quyết định kỹ thuật

| # | Quyết định | Lý do |
|---|---|---|
| D1 | `PRODUCT_LABEL` giữ nguyên pipeline PR #55: 1 ảnh → `process` → rà soát → `confirm_scan`. F11 chỉ thêm hiển thị và trường dữ liệu. | Không tạo luồng song song; `confirm_scan` đã idempotent và ghi `PURCHASE`. |
| D2 | `EXPIRY_LABEL` **không gọi `confirm_scan`**. Sau `process`, app lấy HSD từ dòng đầu tiên có `expiry_date`, cho người dùng xác nhận, gọi `update_food_details(p_food_id, p_expiry_date, p_expiry_source = 'LABEL')`, rồi `POST /scans/{id}/cancel` để scan không treo ở `NEEDS_REVIEW`. | Dùng RPC có sẵn (đã kiểm quyền, chặn lô không ACTIVE); **không cần migration** hay route mới. `confirm_scan` luôn tạo lô mới nên không dùng được. Scan bị hủy vẫn nằm trong lịch sử nhưng không ảnh hưởng tồn kho. |
| D3 | **NSX (`manufactured_at`)**: đề xuất migration thêm `scan_items.manufactured_at date NULL` (+ `CHECK manufactured_at <= expiry_date` khi cả hai có), audit ghi giá trị Gemini đọc được, `GET /scans/{id}` trả thêm `manufactured_at`. **Không** thêm cột vào `foods` ở F11. | Không lưu thì NSX mất sau khi tải lại bản nháp (vi phạm AC "state nhất quán sau refresh"). Chỉ cần cho bước rà soát nên giữ ở `scan_items`. **Cần Khánh duyệt** — xem §9 Q1; nếu không duyệt, F11-B bỏ hiển thị NSX. |
| D4 | **Khối lượng tịnh** đi vào `qty_display/unit_display` như hiện tại (prompt Gemini đã tách `purchase_*`/`pack_*`); không thêm trường riêng. | Tránh hai nguồn số lượng cho cùng một lô. |
| D5 | **Không suy HSD.** Nhãn chỉ có NSX ⇒ `expiry_date = NULL`, `expiry_source = NONE`, dòng ở trạng thái cần kiểm tra; người dùng tự nhập (sửa nhanh → `USER_INPUT`) hoặc để trống. | Đúng nguyên tắc PRD "không tự bịa ngày hết hạn"; ước tính HSD là pha 2. |
| D6 | **HSD đã qua** vẫn cho lưu (giống F23 E10), hiện cảnh báo *"Nhãn ghi đã hết hạn"*. | Người dùng có thể đang nhập món sắp bỏ; chặn sẽ làm mất dữ liệu. |
| D7 | **Nhập tay là lối thoát bắt buộc** ở mọi lỗi quét: `PRODUCT_LABEL` → mở form *Thêm thực phẩm* (FW-Q2-01 `ManualFoodForm`, RPC `add_manual_food`), điền sẵn tên nếu OCR đọc được; `EXPIRY_LABEL` → mở sheet HSD của F23 cho đúng lô. | Thiếu Gemini key, hết quota hay ảnh xấu đều không được chặn người dùng ghi dữ liệu. |
| D8 | Quét tem HSD chỉ hiện ở màn Chi tiết lô khi `canEdit` (role `OWNER`/`EDITOR` **và** lô `ACTIVE`, F23 D7/D8). | Server vẫn chặn (`FORBIDDEN`, `FOOD_NOT_ACTIVE`); client ẩn để không cho bấm rồi mới báo lỗi. |

## 4. Luồng nghiệp vụ

### 4.1. Happy path — nhãn sản phẩm (`PRODUCT_LABEL`)

```mermaid
sequenceDiagram
  actor U as Người dùng (EDITOR)
  participant A as Android (feature/intake)
  participant S as Storage receipts
  participant E as Express /scans
  participant G as Gemini
  participant DB as Postgres

  U->>A: Tab Quét → chọn "Nhãn sản phẩm" → chụp 1 ảnh
  A->>E: POST /fridges/{id}/scans {source_type: PRODUCT_LABEL}
  A->>S: upload <fridge>/<scan>/label.jpg
  A->>E: POST /scans/{id}/process
  E->>G: extract (prompt nhãn: NSX + HSD + khối lượng)
  E->>DB: scan_items (expiry_source = LABEL, manufactured_at*)
  E-->>A: NEEDS_REVIEW + items
  U->>A: Kiểm tra tên, khối lượng, HSD "Từ nhãn", NSX → Xác nhận
  A->>E: POST /scans/{id}/confirm (Idempotency-Key)
  E->>DB: confirm_scan → foods + stock_events(PURCHASE)
  A-->>U: Lô mới trong tủ, HSD nguồn "Từ nhãn"
```
\* `manufactured_at` chỉ có sau migration D3.

### 4.2. Happy path — tem HSD cho lô có sẵn (`EXPIRY_LABEL`)

1. Màn **Chi tiết lô** (F23) → dòng *Hạn sử dụng* → nút **Quét tem HSD** (chỉ khi `canEdit`).
2. Chụp 1 ảnh → `POST /fridges/{fridge_id}/scans {source_type: EXPIRY_LABEL}` → upload → `process`.
3. App lấy dòng đầu tiên có `expiry_date`; nếu nhiều dòng có ngày khác nhau, cho chọn (§4.4 L4).
4. Sheet xác nhận: *"HSD đọc được: 10/12/2026 (từ nhãn)"*, tên lô, cảnh báo D6 nếu đã qua → **Lưu**.
5. `update_food_details(p_food_id, p_expiry_date, p_expiry_source = 'LABEL')` → `POST /scans/{id}/cancel` (lỗi cancel không làm hỏng việc lưu HSD; chỉ log).
6. Màn Chi tiết tải lại: HSD mới, nguồn *"Từ nhãn"*, chip HSD tính lại (F23 D9). Dashboard F05 tự làm mới khi quay lại.

### 4.3. Lối nhập tay (D7)

| Tình huống | `PRODUCT_LABEL` | `EXPIRY_LABEL` |
|---|---|---|
| `ProviderUnavailable` (503/504, thiếu key, Gemini lỗi) | "Chưa đọc được nhãn lúc này" + **Thử lại** + **Nhập tay** | như bên trái; **Nhập tay** mở sheet HSD F23 |
| `NoItemsDetected` (ảnh không phải nhãn, mờ) | "Không đọc được nhãn. Chụp rõ, đủ sáng" + **Chụp lại** + **Nhập tay** | như bên trái |
| `QuotaExceeded` (429) | "Tủ đã dùng hết lượt quét trong 24 giờ" + **Nhập tay** (không có Thử lại) | như bên trái |
| Nhãn đọc được nhưng không có HSD | Rà soát bình thường, dòng HSD trống + gợi ý "Nhập HSD" | Không có gì để lưu ⇒ "Nhãn không có HSD" + **Nhập tay** |

**Nhập tay** `PRODUCT_LABEL` mở form *Thêm thực phẩm* của tủ đang quét, điền sẵn `name` (và `qty/unit` nếu có) từ dòng OCR đầu tiên; scan được `cancel`. Form và lỗi của nó theo [FW_Q2_01_FOOD_INPUT.md](FW_Q2_01_FOOD_INPUT.md).

### 4.4. Edge cases riêng cho nhãn

Đánh số `L*` để không trùng `EC-*` của PRD (EC-11..EC-18 vẫn áp dụng cho nhãn: double-tap process, fallback model, quota, confirm 2 lần, VIEWER, thoát giữa chừng).

| ID | Tình huống | Hành vi mong đợi |
|---|---|---|
| L1 | Nhãn chỉ có NSX, không có HSD | `expiry_date = NULL`, `expiry_source = NONE`, dòng `PENDING` (không auto-approve); hiện NSX + gợi ý "Nhập HSD". Không suy HSD (D5). |
| L2 | HSD trên nhãn đã qua | Cho lưu; cảnh báo *"Nhãn ghi đã hết hạn"*; sau khi nhập, lô hiện *Hết hạn* (D6). |
| L3 | Ngày mơ hồ (`03/04/27`: dd/mm hay mm/dd; năm 2 chữ số) | Backend chuẩn hóa theo dd/mm (quy ước VN, prompt mục 7). Nếu ngày ra **không hợp lệ** (vd `31/02`) ⇒ `expiry_date = NULL`. Rà soát luôn hiện ngày dạng `dd/MM/yyyy` để người dùng tự kiểm. |
| L4 | Nhãn in nhiều ngày (NSX, HSD, ngày đóng gói) / `EXPIRY_LABEL` đọc ra nhiều dòng có ngày khác nhau | Gemini được dặn tách NSX/HSD (prompt mục 8). `EXPIRY_LABEL`: nhiều ngày khác nhau ⇒ cho người dùng chọn, không tự lấy. |
| L5 | NSX sau HSD (đọc nhầm hai ngày) | Audit bỏ `manufactured_at` (giữ HSD), gắn cờ cần kiểm tra; DB `CHECK` của D3 chặn lưu sai. |
| L6 | Quét tem HSD cho lô vừa bị dùng hết / bỏ đi (người khác thao tác) | `update_food_details` trả `FOOD_NOT_ACTIVE` ⇒ "Lô này đã dùng hết hoặc đã bỏ đi", tải lại lô, `cancel` scan. |
| L7 | Role đổi thành `VIEWER` giữa chừng | `403 FORBIDDEN` ở `process`/`confirm`/`update_food_details` ⇒ "Bạn không còn quyền sửa tủ này", về chế độ chỉ xem. |
| L8 | `PRODUCT_LABEL` đọc ra > 1 dòng (tem gộp nhiều món) | Chấp nhận như hóa đơn: mỗi dòng một lô, rà soát bình thường. |
| L9 | Mất mạng sau khi bấm Lưu HSD (`EXPIRY_LABEL`) | `update_food_details` là ghi đè giá trị ⇒ gửi lại an toàn, không cần idempotency key; nút *Thử lại* gửi đúng payload cũ. |

## 5. Contract dữ liệu

### 5.1. Tạo và xử lý scan (không đổi)

```http
POST /api/v1/fridges/{fridge_id}/scans
{ "source_type": "PRODUCT_LABEL" }   // hoặc "EXPIRY_LABEL"
```

Android đã kiểm tra nhãn chỉ nhận đúng 1 ảnh (`ScanUseCases`: "Chế độ nhãn sản phẩm chỉ nhận đúng 1 ảnh."). Upload và `process` giống hóa đơn.

### 5.2. `ScanItem` — trường F11 đọc

| Trường | Đã có | F11 dùng để |
|---|---|---|
| `expiry_date`, `expiry_source` | ✅ | Hiện HSD + nhãn nguồn: `LABEL` → "Từ nhãn", `USER_INPUT` → "Tự nhập", `NONE` → "Chưa có HSD" |
| `qty_display`, `unit_display` | ✅ | Khối lượng tịnh / số gói (D4) |
| `unit_price_vnd`, `price_vnd` | ✅ | Đơn giá/thành tiền trên tem cân |
| `manufactured_at` | ❌ — **thêm theo D3** | Hiện "NSX dd/MM/yyyy" (chỉ đọc) |

OpenAPI bổ sung (sau khi D3 được duyệt):

```yaml
ScanItem:
  properties:
    manufactured_at: { type: [string, 'null'], format: date }
```

`ScanItemReviewInput` **không** nhận `manufactured_at` (NSX chỉ đọc từ nhãn; v1 không cho sửa).

### 5.3. Ghi HSD cho lô có sẵn (`EXPIRY_LABEL`)

```kotlin
client.postgrest.rpc(
    "update_food_details",
    buildJsonObject {
        put("p_food_id", foodId)
        put("p_expiry_date", "2026-12-10")
        put("p_expiry_source", "LABEL")
    },
)
```

Domain F23 cần thêm biến thể `FoodEdit.SetExpiry(date, source = ExpirySource.LABEL)` (hiện luôn gửi `USER_INPUT`). Lỗi map theo bảng F23 §5.5 (`FORBIDDEN`, `FOOD_NOT_ACTIVE`, `FOOD_NOT_FOUND`, mạng).

### 5.4. Migration đề xuất (D3, **chờ duyệt — chưa tạo file**)

```sql
-- 2026120X000001_scan_items_manufactured_at.sql (đề xuất)
ALTER TABLE public.scan_items
  ADD COLUMN IF NOT EXISTS manufactured_at date;

ALTER TABLE public.scan_items
  ADD CONSTRAINT chk_scan_items_manufactured_before_expiry
  CHECK (manufactured_at IS NULL OR expiry_date IS NULL OR manufactured_at <= expiry_date);
```

Không đổi RLS (cột thuộc bảng đã có policy) và không đổi `confirm_scan` (NSX không sang `foods`).

### 5.5. Lỗi

| Nguồn | Android | Thông điệp (tiếng Việt) | Hành động |
|---|---|---|---|
| `503`/`504`, `SERVICE_UNAVAILABLE` | `ProviderUnavailable` | "Chưa đọc được nhãn lúc này." | Thử lại · Nhập tay |
| `process` trả scan `FAILED`, `error_message = NO_ITEMS_DETECTED` | `NoItemsDetected` | "Không đọc được nhãn. Hãy chụp rõ, đủ sáng." | Chụp lại · Nhập tay |
| `429`, `reason = SCAN_DAILY_QUOTA_EXCEEDED` (cửa sổ 24 giờ) | `QuotaExceeded` | "Tủ đã dùng hết lượt quét trong 24 giờ." | Nhập tay |
| `403 FORBIDDEN` | `Forbidden` | "Bạn không có quyền quét cho tủ này." | Về chỉ xem |
| `401` | `Unauthorized` | — | Về AuthGate |
| `FOOD_NOT_ACTIVE` (`EXPIRY_LABEL`) | `FoodError.NotActive` | "Lô này đã dùng hết hoặc đã bỏ đi." | Tải lại lô |
| Mạng | `Network` | "Không có kết nối. Thử lại." | Thử lại |

## 6. UI contract (chi tiết hình ảnh làm ở FW-F11-B, có design duyệt trước)

| Màn | Thay đổi |
|---|---|
| Chọn chế độ (`ScanModeChooserSheet`) | Giữ 2 chế độ hiện có; `EXPIRY_LABEL` **không** thêm ở đây (vào từ Chi tiết lô). |
| Rà soát (`ScanBridgeConfirmScreen`, sheet sửa nhanh) | Dòng nhãn hiện: tên, khối lượng tịnh, HSD + nhãn nguồn, **NSX** (chỉ đọc), cảnh báo L2; dòng thiếu HSD có gợi ý "Nhập HSD". |
| Lỗi quét (`ScanProcessingScreen`) | Thêm nút **Nhập tay** theo §4.3. |
| Chi tiết lô F23 | Dòng *Hạn sử dụng* thêm hành động **Quét tem HSD** (khi `canEdit`) → camera 1 ảnh → sheet xác nhận HSD → Lưu. |

Chuỗi mới đặt trong `res/values/strings.xml`. Không dùng ảnh/icon của app khác.

## 7. Test cases & fixtures

### 7.1. Fixtures

- **Kết quả OCR giả lập** — [`backend/test/fixtures/ocr/label-cases.json`](../../backend/test/fixtures/ocr/label-cases.json): mỗi case có `providerResult` (dạng `OcrExtractionResult`, ngày cố định) và `expected` (giá trị `scan_items` sau audit). Dùng chung cho test backend (`ocrAudit`, `scan.service`) và làm nguồn dữ liệu cho fixture Android.
- **Dữ liệu thật không cần Gemini** — [`supabase/tests/f11_label_seed.sql`](../../supabase/tests/f11_label_seed.sql): tạo sẵn 3 scan `NEEDS_REVIEW` (nhãn có HSD, nhãn chỉ có NSX, tem HSD) trong tủ của một tài khoản test, để smoke luồng rà soát → xác nhận → lô trong tủ trên Supabase thật. Có khối dọn dẹp ở cuối.

| Case | Mô tả | Mong đợi sau audit |
|---|---|---|
| `meatdeli-full` | Tem cân MEATDeli: tên, 0,412 kg, đơn giá, thành tiền, NSX, HSD | `expiry_source = LABEL`, `qty_display = 0.412 kg`, `price_vnd` đúng |
| `nsx-only` | Bao bì chỉ in NSX (L1) | `expiry_date = null`, `expiry_source = NONE`, `review_status = PENDING` |
| `expired-label` | HSD trước ngày quét (L2) | Giữ nguyên HSD, `expiry_source = LABEL` |
| `dates-swapped` | NSX đọc sau HSD (L5) | Giữ HSD, bỏ `manufactured_at` |
| `invalid-date` | HSD `2026-02-31` (L3) | `expiry_date = null`, `expiry_source = NONE` |
| `expiry-only-tag` | Tem HSD `EXPIRY_LABEL`, 1 dòng chỉ có ngày | `expiry_date` có, dùng cho §4.2 |
| `empty` | Ảnh không phải nhãn | `lines = []` ⇒ `NO_ITEMS_DETECTED` |

### 7.2. Backend (vitest, OCR giả lập)

- Audit `PRODUCT_LABEL` giữ HSD + đặt `LABEL`; `RECEIPT` vẫn bỏ HSD (hồi quy).
- L1, L3, L5 theo bảng trên.
- `process` khi provider ném lỗi khả dụng ⇒ `503 SERVICE_UNAVAILABLE`, scan không sang `NEEDS_REVIEW`.
- Sau D3: `GET /scans/{id}` trả `manufactured_at`; vi phạm CHECK không làm hỏng cả scan (audit đã bỏ trước).

### 7.3. Android (JVM + Compose, repository giả)

- Rà soát nhãn hiện HSD "Từ nhãn", NSX, cảnh báo L2, gợi ý "Nhập HSD" cho L1.
- `ProviderUnavailable` / `NoItemsDetected` / `QuotaExceeded` hiện đúng nút theo §4.3; **Nhập tay** mở form với tên điền sẵn và `cancel` scan.
- `EXPIRY_LABEL`: lưu gọi `update_food_details` với `LABEL`; nhiều ngày ⇒ phải chọn (L4); `FOOD_NOT_ACTIVE` ⇒ tải lại (L6); mất mạng ⇒ Thử lại cùng payload (L9).
- Nút **Quét tem HSD** ẩn với `VIEWER` và lô không `ACTIVE` (D8).

### 7.4. Smoke dữ liệu thật (FW-F11-B)

- **Không cần Gemini:** chạy `f11_label_seed.sql` → mở bản nháp trên app → xác nhận → lô xuất hiện với HSD "Từ nhãn" → làm mới / đăng nhập lại vẫn đúng. Backend không có key ⇒ quét thật ra màn lỗi 503 và **Nhập tay** lưu được lô.
- **Cần `GEMINI_API_KEY`:** 3–5 nhãn thật (MEATDeli/WinMart/bao bì) → kiểm tra NSX/HSD/khối lượng đọc đúng. Ảnh tự chụp, che thông tin cá nhân; **không commit ảnh hóa đơn thật**.

## 8. Truy vết acceptance criteria (SCRUM-57)

| AC | Đáp ứng tại |
|---|---|
| Workflow happy-path | §4.1 (`PRODUCT_LABEL`), §4.2 (`EXPIRY_LABEL`) |
| Ít nhất 2 edge cases của F11 | §4.4 L1–L9 (trọng tâm: L1 thiếu HSD, L2 HSD đã qua, L6 lô không còn ACTIVE), §4.3 lối nhập tay |
| DTO + API contract / Supabase data access được peer review | §5.1–5.5; chờ review trên PR |
| Test cases / fixture chuẩn bị cho triển khai | §7, `label-cases.json`, `f11_label_seed.sql` |
| Capture, trích xuất NSX/HSD/trọng lượng | §4.1, D3, D4, §5.2 |
| Map đúng lô | D2, §4.2 (giả định — §9 Q2) |
| Fallback nhập tay | D7, §4.3 |

## 9. Câu hỏi mở (cần chốt trước khi code FW-F11-B)

1. **Q1 — Lưu NSX?** Đề xuất D3: migration thêm `scan_items.manufactured_at`. Cần Khánh (owner DB) duyệt. Không duyệt ⇒ F11-B không hiện NSX.
2. **Q2 — "Map đúng lô" nghĩa là gì?** Giả định trong tài liệu này: gắn HSD đọc từ tem vào **lô đã có** (`EXPIRY_LABEL`, §4.2). Nếu nhóm muốn hiểu là "nhãn sản phẩm khớp đúng nguyên liệu catalog" thì phần đó đã có ở PR #55 (`ocrCatalogMatcher`) và §4.2 bỏ đi.
3. **Q3 — HSD dạng "12 tháng kể từ NSX"?** Đề xuất để pha 2 cùng chip ước tính HSD; F11 chỉ lưu ngày in sẵn.
4. **Q4 — `GEMINI_API_KEY` cho smoke F11-B.** Ai cấp key dùng ở backend local (không đưa vào client)?
