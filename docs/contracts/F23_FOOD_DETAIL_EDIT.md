# F23 — Chi tiết và chỉnh sửa thực phẩm: data/API & UI contract (FW-F23-A)

> **Jira:** SCRUM-34 · **Sprint:** FW-W2 · **Phụ thuộc:** FW-PL-02 (schema/migrations), FW-PL-03 (API conventions), FW-PL-05 (Supabase setup/RLS)
>
> **Trạng thái:** Đã review (PR #35); F23-B triển khai theo contract này và chốt §9. Ứng với **màn 10 — Chi tiết / Sửa / Bỏ đi lô** trong [DATA_MODEL.md §2](../DATA_MODEL.md) (chưa có ảnh mẫu). Tài liệu này **không** thêm bảng, migration hay Express endpoint. Android đọc `foods`/`stock_events` qua PostgREST và ghi qua 2 RPC **đã có** trong [`20261118000004_atomic_rpcs.sql`](../../supabase/migrations/20261118000004_atomic_rpcs.sql): `update_food_details` và `mutate_food_stock`.
>
> **Nguồn đối chiếu:** migration trong repo (đọc ngày 2026-11-27). Chưa đối chiếu được với Supabase production trong lần viết này — FW-F23-B phải chạy lại mục 7.6 trên DB thật trước khi demo.

## 1. Phạm vi

| Trong phạm vi F23 | Ngoài phạm vi |
|---|---|
| Màn **Chi tiết lô**: tên, nhóm, vị trí, lượng còn/ban đầu, HSD + nguồn HSD, giá, ngày nhập, lịch sử biến động | Danh sách/Dashboard tồn kho, thẻ thống kê (F05 — màn 5) |
| **Sửa metadata**: tên, vị trí, HSD (đặt/xóa), nhóm dự phòng | Thêm lô mới thủ công (F09), quét hóa đơn/nhãn (F10, F11) |
| **Đổi lượng**: ghi nhận "Đã dùng" (`CONSUME`), sửa sai số (`ADJUSTMENT_IN/OUT`) | Nấu ăn trừ kho FEFO nhiều lô (F22 — `confirm_cooking`) |
| **Bỏ đi có lý do** (`DISCARD` toàn bộ lượng còn lại) | Xóa cứng lô hoặc ledger (không tồn tại trong v1) |
| Phân quyền theo vai trò tủ, trạng thái Loading/Content/Error, test cases & fixtures | **Sửa giá** — schema/RPC hiện chưa hỗ trợ, xem §9 Q1 |

## 2. Nguồn dữ liệu có sẵn

**Bảng `public.foods`** (một dòng = một lô): `name`, `fallback_category` (mặc định `Khác`), `location ∈ {FRIDGE, FREEZER, PANTRY}`, `initial_qty_display`, `qty_display`, `unit_display`, `expiry_date` (nullable), `expiry_source ∈ {LABEL, USER_INPUT, ESTIMATED, NONE}`, `purchased_at`, `price_vnd`, `settled_value_vnd`, `source_type`, `status ∈ {ACTIVE, CONSUMED, DISCARDED}`, `updated_at` (trigger tự cập nhật).

- Invariant: `ACTIVE ⇔ qty_display > 0`; `CONSUMED/DISCARDED ⇔ qty_display = 0`. `EXPIRED` **không** phải status — tính động từ `expiry_date`.
- RLS: thành viên tủ được `SELECT`; **mọi ghi** chỉ qua RPC `SECURITY DEFINER`.

**Bảng `public.stock_events`** (ledger append-only): `event_type ∈ {PURCHASE, CONSUME, DISCARD, ADJUSTMENT_IN, ADJUSTMENT_OUT}`, `delta_qty_display` (dương với `PURCHASE/ADJUSTMENT_IN`, âm với 3 loại còn lại), `unit_display`, `delta_value_vnd`, `actor_id`, `reason`, `created_at`. Index `idx_stock_events_food_created (food_id, created_at DESC)` phục vụ đúng truy vấn lịch sử của màn này.

**RPC `update_food_details(p_food_id, p_name, p_location, p_expiry_date, p_clear_expiry, p_expiry_source, p_ingredient_id, p_clear_ingredient, p_fallback_category)`** — `OWNER`/`EDITOR`; tham số `NULL`/rỗng = giữ nguyên; trả `{food_id, name, location, expiry_date, expiry_source, ingredient_id, fallback_category, status, qty_display}`.

**RPC `mutate_food_stock(p_food_id, p_action, p_delta_qty_display, p_reason, p_idempotency_key)`** — `OWNER`/`EDITOR`; khóa lô `FOR UPDATE`, kiểm idempotency, cập nhật `foods` + ghi 1 `stock_events` trong cùng transaction; trả `{food_id, status, qty_display, qty_base, stock_event_id, delta_value_vnd}`.

## 3. Quyết định kỹ thuật

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Android gọi **trực tiếp** PostgREST/RPC bằng JWT người dùng + publishable key (supabase-kt `postgrest`). Không gọi Express `/fridges/{id}/inventory/{item_id}*` — các path này giữ *contract-only* trong OpenAPI. | Toàn bộ nghiệp vụ (role check, khóa, ledger, idempotency) đã nằm trong RPC; thêm Express chỉ là lớp chuyển tiếp. Cùng hướng F15-A/F20 và lệnh gọi `ensure_default_fridge` của F01. |
| D2 | **Tách 2 luồng sửa** đúng như 2 RPC: sheet *Thông tin* → `update_food_details`; sheet *Số lượng* và *Bỏ đi* → `mutate_food_stock`. Không có form "Lưu tất cả". | Khớp invariant DATA_MODEL #1 (không sửa `qty_*`/`status` qua metadata); mỗi thao tác là 1 transaction rõ ràng, lỗi của thao tác này không làm mất thay đổi của thao tác kia. |
| D3 | Sheet *Số lượng* có 2 chế độ: **Đã dùng** (nhập lượng vừa dùng → `CONSUME`) và **Sửa số lượng** (nhập lượng đúng hiện có → client tính `delta = mới − cũ`; dương → `ADJUSTMENT_IN`, âm → `ADJUSTMENT_OUT`). | `CONSUME` hạch toán giá trị VND đã dùng; `ADJUSTMENT_*` chỉ sửa sai số đếm, `delta_value_vnd = 0`. Người dùng không phải hiểu tên event. |
| D4 | **Không cho "Sửa số lượng" về 0.** Muốn hết lô thì dùng *Đã dùng hết* (`CONSUME` toàn bộ) hoặc *Bỏ đi*. | `ADJUSTMENT_OUT` về 0 đổi lô sang `CONSUMED` với `delta_value_vnd = 0` ⇒ `settled_value_vnd < price_vnd` vĩnh viễn, lệch báo cáo F25. |
| D5 | **Bỏ đi = `DISCARD` toàn bộ `qty_display` còn lại**, bắt buộc chọn lý do (chip: *Hỏng/mốc*, *Hết hạn*, *Không dùng nữa*, *Khác* + ô ghi chú). Gửi `p_reason` dạng `"<MÃ>: <ghi chú>"`, ví dụ `"SPOILED"` hoặc `"OTHER: Rơi vỡ"`. | Khớp mô tả DATA_MODEL ("đưa lô về 0", `delta_value_vnd := remaining_vnd`). RPC cho `p_reason` NULL nên ràng buộc "có lý do" do client đảm bảo (§9 Q3). |
| D6 | **Idempotency key** = UUID v4 sinh **khi người dùng bấm xác nhận lần đầu** cho 1 payload; giữ trong state của ViewModel; retry sau lỗi mạng/timeout **dùng lại** key; đổi giá trị trong sheet hoặc thành công ⇒ bỏ key. | Đúng quy ước API_CONTRACTS §7: retry không trừ kho 2 lần; cùng key khác payload ⇒ `IDEMPOTENCY_KEY_CONFLICT`. |
| D7 | Quyền sửa lấy từ `Fridge.role` của tủ đang dùng (đã có trong `FridgeWorkspace` của F06). `VIEWER` ⇒ màn chỉ xem. Server vẫn là nguồn quyết định (`FORBIDDEN` ⇒ tải lại role). | Không thêm request; tránh UI cho bấm rồi mới báo lỗi. |
| D8 | Lô **không `ACTIVE`** (`CONSUMED`/`DISCARDED`) chỉ xem: ẩn mọi nút sửa, hiện banner trạng thái. | `mutate_food_stock` từ chối lô không active (`FOOD_NOT_ACTIVE`), còn `update_food_details` **không** chặn — client chặn để tránh sửa lô đã đóng (§9 Q2). |
| D9 | Trạng thái HSD tính ở domain bằng `LocalDate.now(zone)` của thiết bị: `< 0` ngày → *Hết hạn*, `0` → *Dùng hôm nay*, `1..3` → *Sắp hết hạn* (ngưỡng **cố định 3 ngày**, dùng chung hằng số `INVENTORY_EXPIRY_THRESHOLD_DAYS` của F05 — PR #38; không phụ thuộc `reminder_lead_days`), còn lại → *Còn hạn*, `expiry_date = NULL` → *Chưa có HSD*. | Khớp 4 nhóm `InventorySummary` (`expired`, `use_today`, `expiring_soon`, `stock_ok`) của OpenAPI; một nguồn tính để dashboard và chi tiết không lệch nhau (§9 Q4). |
| D10 | Sau mỗi RPC thành công: cập nhật state từ payload trả về **rồi** tải lại lô + 20 event mới nhất; phát sự kiện `InventoryChanged(fridgeId)` qua repository để F05 làm mới danh sách khi quay lại. Không dùng Realtime ở v1. | Giữ dashboard và event log nhất quán mà không cần thêm hạ tầng Realtime. |

## 4. Luồng nghiệp vụ

### 4.1. Happy path

```mermaid
sequenceDiagram
  actor U as Người dùng (EDITOR)
  participant S as FoodDetailScreen
  participant VM as FoodDetailViewModel
  participant UC as Use cases
  participant R as FoodRepository
  participant PG as PostgREST / RPC

  U->>S: Chạm 1 lô ở Dashboard (F05)
  S->>VM: init(foodId)
  VM->>UC: GetFoodDetailUseCase(foodId)
  UC->>R: getFood(foodId) + getStockEvents(foodId, 20) + getMembers(fridgeId)
  R->>PG: GET foods?id=eq.… · GET stock_events?food_id=eq.…&order=created_at.desc&limit=20 · rpc get_fridge_members
  PG-->>VM: Content(food, events, canEdit = true)
  U->>S: Sửa HSD → chọn ngày → Lưu
  VM->>UC: UpdateFoodDetailsUseCase(expiryDate, source = USER_INPUT)
  UC->>R: rpc update_food_details
  R-->>VM: FoodMetadataUpdate → Content mới + tải lại
  U->>S: Số lượng → "Đã dùng" 1 hộp → Xác nhận
  VM->>UC: ChangeFoodStockUseCase(CONSUME, 1, key = K1)
  UC->>R: rpc mutate_food_stock(…, K1)
  R-->>VM: StockMutation(qty = 1, ACTIVE) → Content mới + event mới ở đầu lịch sử
```

1. **Xem**: mở từ Dashboard với tham số `foodId`. Hiện hero card (tên, nhóm, chip HSD, thanh *còn X/Y đơn vị*), các dòng thông tin, lịch sử.
2. **Sửa thông tin** (mỗi dòng có icon bút → `ModalBottomSheet` riêng):
   - *Tên* — ô nhập, 1–255 ký tự sau `trim()`.
   - *Vị trí* — 3 chip `Tủ lạnh/Tủ đông/Tủ bếp` ↔ `FRIDGE/FREEZER/PANTRY`.
   - *HSD* — `DatePicker` M3; nút **Xóa HSD** gửi `p_clear_expiry = true` (server đặt `expiry_source = NONE`). Đặt ngày mới luôn gửi `p_expiry_source = USER_INPUT`.
   - *Nhóm* — chọn trong danh sách `fallback_category` chuẩn (§9 Q5); không đổi `ingredient_id` ở v1.
   - Chỉ gửi trường đã đổi; các tham số còn lại để `NULL`.
3. **Đổi lượng** (sheet *Số lượng*, D3/D4): nhập số (bàn phím số + nút `−`/`+` bước 1), xem trước "Còn lại sau thao tác: …", bấm **Xác nhận**.
4. **Bỏ đi** (D5): nút đỏ cuối màn → sheet chọn lý do → `AlertDialog` "Bỏ đi toàn bộ 2 hộp Sữa chua? Không hoàn tác được." → `DISCARD`. Thành công ⇒ banner *Đã bỏ đi*, màn chuyển sang chỉ xem; quay lại Dashboard thì lô biến mất khỏi danh sách active.

### 4.2. Edge cases

| ID | Tình huống | Hành vi mong đợi |
|---|---|---|
| E1 | Người dùng là `VIEWER` | Ẩn icon bút, nút *Số lượng*, *Bỏ đi*; hiện ghi chú "Bạn chỉ có quyền xem tủ này". Nếu role đổi giữa chừng và RPC trả `FORBIDDEN` → snackbar "Bạn không còn quyền sửa tủ này", tải lại workspace, chuyển chỉ xem. |
| E2 | Lô `CONSUMED`/`DISCARDED` (mở từ lịch sử hoặc vừa bỏ đi) | Chỉ xem (D8); banner `secondaryContainer` "Đã dùng hết" hoặc `errorContainer` "Đã bỏ đi · <lý do>". |
| E3 | "Đã dùng" nhiều hơn lượng còn (client chặn) **hoặc** người khác vừa dùng bớt nên server trả `INSUFFICIENT_STOCK` | Client: lỗi dưới ô "Chỉ còn 2 hộp", khóa nút. Server: snackbar "Lượng trong tủ vừa thay đổi", tải lại lô, giữ sheet mở với giá trị mới. |
| E4 | Mất mạng/timeout sau khi bấm Xác nhận ở thao tác đổi lượng | Nút về trạng thái thường, hiện "Chưa lưu được · Thử lại". **Thử lại dùng lại idempotency key** (D6) ⇒ nếu lần đầu thực ra đã ghi, server trả kết quả cũ, không trừ 2 lần. |
| E5 | Bấm Xác nhận 2 lần liên tiếp | Nút bị khóa ngay khi gửi (`isSubmitting`); cùng key nên lần gửi trùng (nếu lọt) cũng chỉ tạo 1 event. |
| E6 | Người dùng bị mời ra khỏi tủ / không còn quyền xem lô (v1 không xóa cứng lô; PostgREST trả 0 dòng do RLS) | `Error("Không tìm thấy thực phẩm này.")` + nút **Về danh sách**. RPC trả `FOOD_NOT_FOUND`/`FORBIDDEN` xử lý tương tự. |
| E7 | "Sửa số lượng" về 0 | Không cho xác nhận; gợi ý "Dùng *Đã dùng hết* hoặc *Bỏ đi*" (D4). |
| E8 | Nhập số âm, 0, quá 4 chữ số thập phân, hoặc trùng lượng hiện tại | Khóa nút Xác nhận, **không làm tròn** giá trị người dùng nhập (khớp `numeric(14,4)`): quá 4 chữ số thập phân ⇒ "Tối đa 4 chữ số thập phân"; trùng lượng ⇒ "Không có thay đổi". |
| E9 | Tên để trống/toàn khoảng trắng | Lỗi dưới ô "Tên không được để trống"; **không** gửi RPC (RPC sẽ âm thầm giữ tên cũ). |
| E10 | HSD trong quá khứ | Cho phép (ghi nhận hàng đã quá hạn) nhưng hiện cảnh báo "Ngày này đã qua — lô sẽ hiển thị *Hết hạn*". |
| E11 | Phiên hết hạn (`401` / `UNAUTHORIZED`) | Không hiện lỗi chung; về AuthGate như F15/F20. |
| E12 | `actor_id` trong lịch sử không còn là thành viên tủ | Hiện "Thành viên cũ" (không có trong `get_fridge_members`). |
| E13 | `price_vnd` NULL | Dòng *Giá* hiện "Chưa có giá"; không hiện "Giá trị còn lại". |
| E14 | `unit_display` là đơn vị ngữ cảnh (`bó`, `củ`) và `conversion_status = UNKNOWN` | Hiện nguyên đơn vị hiển thị; không quy đổi; bước `−`/`+` vẫn là 1. |

## 5. Contract dữ liệu

### 5.1. Đọc (PostgREST)

**Chi tiết lô:**

```http
GET {SUPABASE_URL}/rest/v1/foods?id=eq.<food_id>
    &select=id,fridge_id,ingredient_id,name,fallback_category,location,initial_qty_display,qty_display,
            unit_display,conversion_status,expiry_date,expiry_source,purchased_at,price_vnd,settled_value_vnd,
            source_type,status,created_at,updated_at
Authorization: Bearer <user access token>
apikey: <publishable key>
```

**Lịch sử (20 event mới nhất):**

```http
GET /rest/v1/stock_events?food_id=eq.<food_id>
    &select=id,event_type,delta_qty_display,unit_display,delta_value_vnd,actor_id,reason,created_at
    &order=created_at.desc&limit=20
```

**Tên người thao tác:** `rpc("get_fridge_members", {p_fridge_id})` → map `user_id → name` (không đọc `profiles` trực tiếp vì RLS chỉ cho đọc hồ sơ của chính mình).

Kotlin (supabase-kt 3.5):

```kotlin
client.from("foods").select(Columns.raw(FOOD_COLUMNS)) { filter { eq("id", foodId) } }
    .decodeSingleOrNull<FoodDto>()
client.from("stock_events").select(Columns.raw(EVENT_COLUMNS)) {
    filter { eq("food_id", foodId) }
    order("created_at", Order.DESCENDING)
    limit(20)
}.decodeList<StockEventDto>()
```

### 5.2. Ghi (RPC)

```kotlin
client.postgrest.rpc(
    "update_food_details",
    buildJsonObject {
        put("p_food_id", foodId)
        // chỉ put các khóa đã đổi; khóa vắng mặt = NULL = giữ nguyên
        put("p_expiry_date", "2026-12-05")
        put("p_expiry_source", "USER_INPUT")
    },
).decodeAs<FoodMetadataUpdateDto>()

client.postgrest.rpc(
    "mutate_food_stock",
    buildJsonObject {
        put("p_food_id", foodId)
        put("p_action", "CONSUME") // CONSUME | DISCARD | ADJUSTMENT_IN | ADJUSTMENT_OUT
        put("p_delta_qty_display", 1)
        put("p_reason", JsonNull) // bắt buộc với DISCARD theo D5
        put("p_idempotency_key", idempotencyKey)
    },
).decodeAs<StockMutationDto>()
```

| Thao tác UI | `p_action` | `p_delta_qty_display` | `p_reason` |
|---|---|---|---|
| Đã dùng *x* | `CONSUME` | `x` (0 < x ≤ còn lại) | `NULL` |
| Đã dùng hết | `CONSUME` | `qty_display` | `NULL` |
| Sửa số lượng lên *y* (> còn lại) | `ADJUSTMENT_IN` | `y − qty_display` | `"RECOUNT"` |
| Sửa số lượng xuống *y* (0 < y < còn lại) | `ADJUSTMENT_OUT` | `qty_display − y` | `"RECOUNT"` |
| Bỏ đi | `DISCARD` | `qty_display` | `"SPOILED"`, `"EXPIRED"`, `"UNUSED"` hoặc `"OTHER: <ghi chú ≤ 200 ký tự>"` |

### 5.3. Transport DTO (package `feature/inventory/data/model`)

```kotlin
@Serializable
data class FoodDto(
    val id: String,
    @SerialName("fridge_id") val fridgeId: String,
    @SerialName("ingredient_id") val ingredientId: String? = null,
    val name: String,
    @SerialName("fallback_category") val fallbackCategory: String,
    val location: String,
    @SerialName("initial_qty_display") val initialQtyDisplay: Double,
    @SerialName("qty_display") val qtyDisplay: Double,
    @SerialName("unit_display") val unitDisplay: String,
    @SerialName("conversion_status") val conversionStatus: String,
    @SerialName("expiry_date") val expiryDate: String? = null,
    @SerialName("expiry_source") val expirySource: String,
    @SerialName("purchased_at") val purchasedAt: String? = null,
    @SerialName("price_vnd") val priceVnd: Long? = null,
    @SerialName("settled_value_vnd") val settledValueVnd: Long,
    @SerialName("source_type") val sourceType: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
)

@Serializable
data class StockEventDto(
    val id: String,
    @SerialName("event_type") val eventType: String,
    @SerialName("delta_qty_display") val deltaQtyDisplay: Double,
    @SerialName("unit_display") val unitDisplay: String,
    @SerialName("delta_value_vnd") val deltaValueVnd: Long? = null,
    @SerialName("actor_id") val actorId: String,
    val reason: String? = null,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class FoodMetadataUpdateDto(
    @SerialName("food_id") val foodId: String,
    val name: String,
    val location: String,
    @SerialName("expiry_date") val expiryDate: String? = null,
    @SerialName("expiry_source") val expirySource: String,
    @SerialName("fallback_category") val fallbackCategory: String,
    val status: String,
    @SerialName("qty_display") val qtyDisplay: Double,
)

@Serializable
data class StockMutationDto(
    @SerialName("food_id") val foodId: String,
    val status: String,
    @SerialName("qty_display") val qtyDisplay: Double,
    @SerialName("stock_event_id") val stockEventId: String,
    @SerialName("delta_value_vnd") val deltaValueVnd: Long? = null,
)
```

> Số lượng là `numeric(14,4)`; PostgREST trả JSON number. Domain dùng `BigDecimal` (scale 4) để tránh sai số khi trừ; DTO giữ `Double` cho đơn giản và chuyển bằng `toBigDecimal().setScale(4, HALF_UP)` trong mapper.

### 5.4. Domain (package `domain`, dùng chung với F05/F22)

```kotlin
enum class FoodLocation { FRIDGE, FREEZER, PANTRY }
enum class FoodStatus { ACTIVE, CONSUMED, DISCARDED }
enum class ExpirySource { LABEL, USER_INPUT, ESTIMATED, NONE }
enum class ConversionStatus { EXACT, ESTIMATED, UNKNOWN }
enum class StockEventType { PURCHASE, CONSUME, DISCARD, ADJUSTMENT_IN, ADJUSTMENT_OUT }
enum class DiscardReason(val code: String) { SPOILED("SPOILED"), EXPIRED("EXPIRED"), UNUSED("UNUSED"), OTHER("OTHER") }

sealed interface ExpiryStatus {
    data object NoDate : ExpiryStatus
    data class Expired(val daysAgo: Int) : ExpiryStatus
    data object UseToday : ExpiryStatus
    data class ExpiringSoon(val daysLeft: Int) : ExpiryStatus
    data class Fresh(val daysLeft: Int) : ExpiryStatus
}

data class FoodLot(
    val id: String,
    val fridgeId: String,
    val name: String,
    val category: String,
    val location: FoodLocation,
    val initialQty: BigDecimal,
    val qty: BigDecimal,
    val unit: String,
    val conversionStatus: ConversionStatus, // UNKNOWN ⇒ chỉ hiện đơn vị hiển thị, không quy đổi (E14)
    val expiryDate: LocalDate?,
    val expirySource: ExpirySource,
    val purchasedAt: Instant?,
    val priceVnd: Long?,
    val remainingValueVnd: Long?, // priceVnd - settledValueVnd, null khi chưa có giá
    val status: FoodStatus,
    val updatedAt: Instant,
)

data class StockEvent(
    val id: String,
    val type: StockEventType,
    val deltaQty: BigDecimal,
    val unit: String,
    val actorName: String?, // null = "Thành viên cũ"
    val reason: String?,
    val createdAt: Instant,
)

sealed interface FoodEdit {
    data class Rename(val name: String) : FoodEdit
    data class Move(val location: FoodLocation) : FoodEdit
    data class SetExpiry(val date: LocalDate) : FoodEdit // luôn kèm USER_INPUT
    data object ClearExpiry : FoodEdit
    data class SetCategory(val category: String) : FoodEdit
}

sealed interface StockChange {
    data class Consume(val amount: BigDecimal) : StockChange
    data class Recount(val newQty: BigDecimal) : StockChange // → ADJUSTMENT_IN/OUT
    data class Discard(val reason: DiscardReason, val note: String?) : StockChange
}
```

- Repository interface `FoodRepository` (`domain/repository`): `getFood`, `getStockEvents`, `updateDetails(foodId, FoodEdit)`, `changeStock(foodId, StockChange, idempotencyKey)`, `inventoryChanges: Flow<String>` (D10).
- Use cases: `GetFoodDetailUseCase`, `UpdateFoodDetailsUseCase`, `ChangeFoodStockUseCase`, `CalculateExpiryStatusUseCase` (thuần, test được, F05 dùng lại).

### 5.5. Lỗi

`supabase-kt` ném `PostgrestRestException`; `RAISE EXCEPTION '<MÃ>'` trong RPC trả về `code = P0001`, `message = <MÃ>`. Repository map sang `FoodError` trước khi lên ViewModel:

| Nguồn | `FoodError` | Thông điệp UI (tiếng Việt) |
|---|---|---|
| HTTP 401 / `UNAUTHORIZED` | `Unauthorized` | — (về AuthGate) |
| `FORBIDDEN` | `Forbidden` | "Bạn không có quyền sửa tủ này." |
| 0 dòng / `FOOD_NOT_FOUND` | `NotFound` | "Không tìm thấy thực phẩm này." |
| `FOOD_NOT_ACTIVE`, `CANNOT_ADJUST_DISCARDED_LOT` | `NotActive` | "Lô này đã dùng hết hoặc đã bỏ đi." (tải lại) |
| `INSUFFICIENT_STOCK` | `InsufficientStock` | "Lượng trong tủ vừa thay đổi." (tải lại) |
| `IDEMPOTENCY_KEY_CONFLICT` | `Conflict` | "Thao tác bị trùng, vui lòng thử lại." (sinh key mới) |
| `INVALID_STOCK_ACTION`, `INVALID_DELTA_QUANTITY`, `IDEMPOTENCY_KEY_REQUIRED`, `23514` (vi phạm CHECK, vd. `location` sai) | `Validation` | "Dữ liệu không hợp lệ." — là lỗi lập trình nếu client đã validate đúng; log lại |
| `IOException` / timeout | `Network` | "Không có kết nối. Thử lại." |
| Khác | `Unknown` | "Đã có lỗi xảy ra." |

## 6. UI contract

Tham khảo bố cục: card "Detected" và badge số ngày của shot Dribbble [Kept — Smart Grocery & Food Waste Tracker](https://dribbble.com/shots/27737541-Kept-Smart-Grocery-Food-Waste-Tracker). **Chỉ lấy bố cục**; màu, chữ, bo góc theo [DESIGN_SYSTEM.md](../DESIGN_SYSTEM.md); không đưa ảnh/icon từ shot vào `res/`.

### 6.1. `FoodDetailRoute` / `FoodDetailScreen`

```kotlin
sealed interface FoodDetailUiState {
    data object Loading : FoodDetailUiState
    data class Content(
        val food: FoodLot,
        val expiry: ExpiryStatus,
        val events: List<StockEvent>,
        val canEdit: Boolean, // role OWNER/EDITOR && status == ACTIVE
        val readOnlyReason: ReadOnlyReason?, // VIEWER | CONSUMED | DISCARDED
        val activeSheet: FoodSheet?, // Name | Location | Expiry | Category | Stock | Discard
        val submit: SubmitState, // Idle | Submitting | Failed(message, retryKey)
    ) : FoodDetailUiState
    data class Error(val message: String, val canRetry: Boolean) : FoodDetailUiState
}
```

Bố cục (từ trên xuống, padding ngang `16.dp`, khoảng cách section `12.dp`):

1. **TopAppBar**: nút back, tiêu đề "Chi tiết thực phẩm".
2. **Hero card** (`FridgeWiseCard`, `shapes.large`): tên (`headlineSmall`), nhóm · vị trí (`bodyMedium`, `onSurfaceVariant`), chip HSD bên phải:
   - *Hết hạn* — `errorContainer`/`onErrorContainer`
   - *Dùng hôm nay*, *Còn N ngày* (sắp hết hạn) — `tertiaryContainer`/`onTertiaryContainer`
   - *Còn N ngày* (còn hạn) — `secondaryContainer`/`onSecondaryContainer`
   - *Chưa có HSD* — `surfaceContainer`/`onSurfaceVariant`
   
   Dưới cùng: `LinearProgressIndicator` (`primary` trên track `surfaceContainer`) + nhãn "Còn 2 / 4 hộp".
3. **Card Thông tin** (`FridgeWiseCard`): các dòng `ListItem` — *Vị trí*, *Hạn sử dụng* (kèm nguồn: "Từ nhãn" / "Tự nhập" / "Ước tính"), *Nhóm*, *Giá* ("45.000 ₫ · còn lại 22.500 ₫"), *Ngày nhập*, *Cập nhật lần cuối*. Dòng sửa được có icon bút ở cuối (vùng chạm ≥ 48dp); *Giá*, *Ngày nhập* không có bút (§9 Q1).
4. **Hàng nút**: `Button` "Cập nhật số lượng" (pill, `primary`) — mở sheet *Số lượng*.
5. **Card Lịch sử**: tối đa 20 dòng, mỗi dòng: icon theo loại, "Đã dùng 1 hộp" / "Bỏ đi 2 hộp · Hỏng/mốc" / "Nhập 4 hộp" / "Sửa số lượng +1 hộp", người thao tác, thời gian tương đối. Rỗng ⇒ "Chưa có thay đổi nào."
6. **Nút Bỏ đi**: `TextButton` màu `error` ở cuối màn, chỉ khi `canEdit`.

Ánh xạ `FoodLocation` → nhãn: `FRIDGE` "Tủ lạnh", `FREEZER` "Tủ đông", `PANTRY` "Tủ bếp". Mọi chuỗi đặt trong `res/values/strings.xml`.

### 6.2. Bottom sheets

| Sheet | Nội dung | Nút chính |
|---|---|---|
| Tên | `OutlinedTextField`, đếm ký tự /255 | "Lưu" — khóa khi rỗng hoặc không đổi |
| Vị trí | 3 `FilterChip` | "Lưu" |
| HSD | `DatePicker` M3 + `TextButton` "Xóa HSD" | "Lưu" |
| Nhóm | danh sách radio các nhóm chuẩn | "Lưu" |
| Số lượng | `SegmentedPillTabs` *Đã dùng* / *Sửa số lượng*; ô số + `−`/`+`; dòng xem trước "Còn lại: 1 hộp"; link "Đã dùng hết" | "Xác nhận" |
| Bỏ đi | 4 chip lý do, ô ghi chú (bắt buộc khi *Khác*); sau đó `AlertDialog` xác nhận | "Bỏ đi" (`error`) |

Trong lúc `Submitting`: nút chính hiện `CircularProgressIndicator` cỡ nhỏ, sheet không đóng được bằng vuốt.

### 6.3. Điều hướng

- Route typed `FoodDetail(foodId: String)` thuộc graph tab **Inventory**; mở từ item của Dashboard (F05).
- Back trả về Dashboard; F05 lắng nghe `inventoryChanges` để làm mới (D10).
- Trước khi F05 có danh sách thật, F23-B **không** tự tạo màn danh sách thay F05; demo bằng cách thống nhất với chủ F05 (§9 Q6).

## 7. Test cases & fixtures

### 7.1. Fixtures (`app/src/test/.../inventory/FoodFixtures.kt`)

| Tên | Mô tả |
|---|---|
| `yogurtActive` | Sữa chua, 2/4 hộp, FRIDGE, HSD = hôm nay + 2, `USER_INPUT`, giá 45.000, settled 22.500 |
| `spinachExpired` | Rau chân vịt, 1/1 bó, `conversion_status = UNKNOWN`, HSD = hôm nay − 1 |
| `riceNoExpiry` | Gạo, 2.5/5 kg, PANTRY, HSD NULL, giá NULL |
| `milkDiscarded` | Sữa tươi, 0/1 hộp, `DISCARDED`, event `DISCARD` lý do `EXPIRED` |
| `eventsYogurt` | `PURCHASE +4`, `CONSUME −1`, `CONSUME −1` (actor là thành viên cũ ở event cuối) |

### 7.2. Unit — `CalculateExpiryStatusUseCase`

- HSD NULL → `NoDate`; hôm qua → `Expired(1)`; hôm nay → `UseToday`; hôm nay + 3 → `ExpiringSoon(3)` (ranh giới, giống F05); hôm nay + 4 → `Fresh(4)`.
- Ranh giới múi giờ: 23:30 ngày D tại `Asia/Ho_Chi_Minh` vẫn tính theo ngày D.

### 7.3. Unit — `ChangeFoodStockUseCase` (ánh xạ D3–D5)

- `Consume(1)` trên 2 → `CONSUME 1`; `Consume(3)` trên 2 → lỗi `Validation`, không gọi repository.
- `Recount(3)` trên 2 → `ADJUSTMENT_IN 1`; `Recount(1)` → `ADJUSTMENT_OUT 1`; `Recount(0)` → bị chặn (E7); `Recount(2)` → "Không có thay đổi".
- `Discard(SPOILED)` → `DISCARD 2`, reason `"SPOILED"`; `Discard(OTHER, "  ")` → lỗi; `Discard(OTHER, "Rơi vỡ")` → `"OTHER: Rơi vỡ"`.
- Số thập phân (E8): `Consume(0.1235)` → `CONSUME 0.1235`; `Consume(0.12345)` → lỗi `Validation`, không gọi repository.

### 7.4. Unit — `FoodDetailViewModel` (fake repository)

- Tải thành công → `Content`, `canEdit = true` với EDITOR + ACTIVE.
- VIEWER → `canEdit = false`, `readOnlyReason = VIEWER` (E1).
- `milkDiscarded` → `canEdit = false`, `readOnlyReason = DISCARDED` (E2).
- Lỗi mạng khi đổi lượng → `submit = Failed(retryKey = K1)`; bấm Thử lại → repository nhận **cùng K1** (E4).
- Sửa giá trị trong sheet sau khi lỗi → key mới (D6).
- `INSUFFICIENT_STOCK` → snackbar + tải lại lô (E3).
- Thành công → state cập nhật từ payload và `inventoryChanges` phát `fridgeId` (D10).

### 7.5. Repository / DTO

- Decode JSON mẫu của `foods`, `stock_events`, 2 RPC (bao gồm `expiry_date: null`, `price_vnd: null`, số dạng `2.5`).
- `update_food_details` chỉ gửi khóa đã đổi (kiểm JSON body không có khóa thừa).
- Map lỗi: `P0001 FORBIDDEN` → `Forbidden`; `P0001 INSUFFICIENT_STOCK` → `InsufficientStock`; `23514` → `Validation`.

### 7.6. Database (chạy trên Supabase thật, cho F23-B/C)

1. `SELECT proname, pg_get_function_identity_arguments(oid) FROM pg_proc WHERE proname IN ('update_food_details','mutate_food_stock');` khớp chữ ký ở §2.
2. VIEWER gọi `mutate_food_stock` → `FORBIDDEN`; EDITOR gọi được.
3. Gọi `mutate_food_stock` 2 lần cùng key, cùng payload → 1 dòng `stock_events`; cùng key khác `delta` → `IDEMPOTENCY_KEY_CONFLICT`.
4. `DISCARD` toàn bộ lô có giá → `settled_value_vnd = price_vnd`, `status = DISCARDED`.
5. Client `UPDATE foods SET qty_display = 0` trực tiếp → bị RLS chặn.

### 7.7. Smoke test dữ liệu thật (cho FW-F23-B/C)

Tài khoản EDITOR trên tủ test: tạo 1 lô bằng `add_manual_food` → mở chi tiết → sửa HSD → *Đã dùng* 1 → *Sửa số lượng* +1 → *Bỏ đi* lý do *Hết hạn* → kiểm tra 4 event trong lịch sử và lô biến khỏi danh sách active. Chụp ảnh từng bước vào `docs/evidence/f23/`.

## 8. Truy vết acceptance criteria (SCRUM-34)

| AC | Đáp ứng tại |
|---|---|
| Workflow happy-path | §4.1 (xem → sửa thông tin → đổi lượng → bỏ đi) |
| Ít nhất 2 edge cases | §4.2 E1–E14 (trọng tâm: E1 quyền, E3 tồn kho đổi đồng thời, E4 retry idempotent) |
| DTO + API contract / Supabase data access được peer review | §5.1–5.5; chờ review trên PR |
| Test cases / fixture chuẩn bị cho triển khai | §7 |
| Sửa quantity/HSD/vị trí theo lot, xóa có lý do | §4.1, D2–D5 |
| Sửa **giá** theo lot | §9 Q1 — chỉ khi lô chưa bị dùng/bỏ phần nào |
| Nhất quán dashboard & event log | D9, D10, §6.1 mục 5 |

## 9. Câu hỏi đã chốt (FW-F23-B, 2026-11-30)

Nhóm giao cho người làm F23 tự chọn phương án hợp lý nhất cho các câu còn mở; lý do ghi ở [DECISIONS.md](../DECISIONS.md).

1. **Sửa giá (`price_vnd`)** — **Làm.** Migration [`20261130000001_food_detail_price_and_status_guard.sql`](../../supabase/migrations/20261130000001_food_detail_price_and_status_guard.sql) thêm `p_price_vnd bigint DEFAULT NULL` vào `update_food_details`; chỉ cho sửa khi `settled_value_vnd = 0`, ngược lại báo `PRICE_LOCKED`; giá âm báo `INVALID_PRICE`. RPC trả thêm `price_vnd`. Android chỉ hiện nút sửa giá khi lô còn nguyên; nếu server chưa chạy migration (PostgREST trả `PGRST202`) thì báo "Máy chủ chưa hỗ trợ sửa giá", các thao tác khác vẫn chạy.
2. **Chặn lô không `ACTIVE` phía server** — **Làm**, cùng migration: `update_food_details` báo `FOOD_NOT_ACTIVE` khi `status <> 'ACTIVE'`, khớp `mutate_food_stock`. Client vẫn chặn trước (D8).
3. **Lý do bỏ đi** — **Bắt buộc ở client, không đổi `mutate_food_stock`.** Hàm này dài và đang được F22 dùng; sửa để thêm một kiểm tra không đáng rủi ro. Mã lý do giữ dạng `SPOILED` / `EXPIRED` / `UNUSED` / `OTHER: <ghi chú>` để F25 tách được bằng phần trước dấu `:`.
4. ~~**Ngưỡng "Sắp hết hạn"**~~ — **Đã chốt:** cố định 3 ngày, theo F05 (PR #38, `INVENTORY_EXPIRY_THRESHOLD_DAYS = 3`). Xem D9.
5. **Danh sách nhóm `fallback_category`** — **Lấy từ `ingredients.category`** (catalog đang có 25 nhóm, đọc qua PostgREST, cache trong phiên) + `Khác` ở cuối. Không thêm bảng mới.
6. **Điểm vào màn** — **F23-B tự thêm**: chạm một thẻ thực phẩm trên Dashboard F05 mở `FoodDetailDestination(foodId)`. Quay lại Dashboard thì F05 tự tải lại nhờ `ON_RESUME` (đáp ứng D10, không cần lắng nghe `inventoryChanges`).

Ghi chú F23-C (2026-12-02): §7.6 (2)–(4) và §7.7 đã tự động hóa trong `FoodDetailLiveTest` (chạy trên Supabase thật, tủ tạm tự xóa). Test phát hiện 3 lỗi UI và đã sửa: sheet số lượng khóa nút và báo lỗi ngay khi gõ (E3/E7/E8), thẻ tóm tắt cộng từ ledger thay cho `initial − qty`, lô không ACTIVE đổi chip trạng thái và chip xám. Chi tiết: [F23_C_CHECKLIST.md](../features/f23/F23_C_CHECKLIST.md).

Ghi chú UI: sau review PR #46, màn được thiết kế lại (bản V2) theo Cooklist, Potto, NeatEat — ảnh món lớn + tấm nội dung, chip màu, vòng tròn còn lại, tab Thông tin/Lịch sử, thanh thao tác cố định; sheet số lượng có thanh trượt; sheet bỏ đi dạng dòng chọn. Bố cục §6.1 vẫn đúng về nội dung, chỉ đổi cách trình bày; chi tiết ở `docs/evidence/f23/REPORT.md`. Nhãn vị trí dùng chung với Dashboard F05 (`Tủ lạnh` / `Ngăn đông` / `Tủ khô`) thay cho nhãn ở §4.1 để hai màn không lệch nhau.
