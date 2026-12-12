# F16 — Chi tiết công thức món ăn: data/API & UI contract (FW-F16-A)

> **Sprint:** FW-W2 · **Owner:** Đặng Quang Huy (24120322) · **Phụ thuộc:** FW-PL-02 (schema), FW-PL-03 (API conventions), FW-PL-05 (Supabase/RLS)
>
> **Trạng thái:** Contract chờ peer review. FW-F16-A (data layer + RPC) và FW-F16-B (UI pantry) đã triển khai — bằng chứng: [docs/evidence/f16/REPORT.md](../evidence/f16/REPORT.md). Màn 18 trong [API_CONTRACTS.md §2](../API_CONTRACTS.md). Thêm **1 RPC đọc** (`public.get_recipe_availability`) qua migration; **không** thêm bảng, không thêm Express endpoint.

## 1. Phạm vi

| Trong phạm vi F16 | Ngoài phạm vi |
|---|---|
| Nguyên liệu có định lượng, thời gian, khẩu phần, sơ chế, từng bước (đã có từ F15/F18, giữ nguyên) | Gợi ý/xếp hạng nhiều công thức theo tủ (F17 — dùng lại RPC này) |
| **Chỉnh khẩu phần** (stepper) → scale định lượng hiển thị và lượng cần đối chiếu | Nấu & trừ kho (`confirm_cooking`, F22) |
| **Đối chiếu tủ đang dùng**: tab `Đang có` / `Cần thêm` theo [UI_REFERENCE.md](../UI_REFERENCE.md) màn Chi tiết, mục 4 | Danh sách đi chợ / CTA thêm nguyên liệu thiếu |
| Tick "đã chuẩn bị" (local) theo [RECIPES_UI_SPEC.md](../references/RECIPES_UI_SPEC.md) | Chọn tủ khác ngay trong màn chi tiết |
| Loading / Content / Error / Not found / Chưa có tủ; refresh khi quay lại màn | Sửa catalog từ app |

## 2. Dữ liệu thật liên quan

- `recipe_ingredients`: 3.059 dòng; `conversion_status` EXACT 765 / ESTIMATED 89 / **UNKNOWN 2.205**; `is_estimate = true` 1.584 dòng ([RECIPE_DATASET.md §6](../RECIPE_DATASET.md)).
  → Đa số dòng **không so được lượng**; UI phải coi "có trong tủ nhưng chưa rõ lượng" là trạng thái bình thường, không phải lỗi.
- `recipe_details.servings` NULL ở 5 món, `time_minutes` NULL ở 2 món → stepper tắt / ô thời gian hiện "—".
- `recipe_ingredients.ingredient_id` NOT NULL; `foods.ingredient_id` nullable (món nhập tay chưa khớp catalog → **không** đối chiếu được, chấp nhận).

## 3. Quyết định kỹ thuật

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Chi tiết công thức vẫn đọc **PostgREST** như F15 (`recipes` + `recipe_details` + `recipe_ingredients` + `ingredients(image_url)`). | Catalog read-only, RLS `authenticated` đã cho đọc; không có nghiệp vụ server. |
| D2 | Đối chiếu tủ bằng **RPC `public.get_recipe_availability`**, `SECURITY INVOKER`, `STABLE`. | Một round-trip; RLS `foods_select_member` tự áp dụng; F17 dùng lại cùng luật; không cần Express. |
| D3 | RPC **tự lấy tủ đang dùng** từ `user_settings.active_fridge_id` khi `p_fridge_id` NULL. | Android không phải gọi Express `/settings` trước; cùng nguồn sự thật với Dashboard F05. |
| D4 | Khớp theo **`ingredient_id`**; so lượng chỉ khi cả hai phía cùng `base_unit` và có `qty_base`. | Giống `confirm_cooking`; không tự quy đổi `pcs ↔ g` (tránh kết luận sai). |
| D5 | Lô hợp lệ: `status = 'ACTIVE'`, `qty_display > 0`, `expiry_date IS NULL OR expiry_date >= hôm nay` (theo `user_settings.timezone`). Lô **hết hạn không tính là đã có**. | Quyết định của owner F16. |
| D6 | Khẩu phần: `factor = servings_chọn / recipe_details.servings`; scale `qty_base` (đối chiếu, ở RPC) và `quantity_num` (hiển thị, ở Android). `quantity_text` không có `quantity_num` → hiển thị nguyên văn, không scale. | `quantity_text` là chữ tự do ("1/2 muỗng", "1 ít"). |
| D7 | Thêm giá trị `INSUFFICIENT` vào enum availability (OpenAPI cũ chỉ có 3 giá trị). | Phân biệt "biết chắc thiếu lượng" với "không có" để hiện "Có X, cần thêm Y". |
| D8 | Lỗi đối chiếu **không chặn** màn chi tiết: công thức vẫn hiển thị, card Nguyên liệu báo lỗi + Thử lại. | Đối chiếu là thông tin phụ; F15 đã hiển thị được công thức khi không có tủ. |
| D9 | Chỉ nguyên liệu ở tab `Cần thêm` được tick "đã chuẩn bị"; tab `Đang có` chỉ hiển thị (theo quyết định owner F16, thay cho tick toàn bộ của RECIPES_UI_SPEC). Khi pantry chưa sẵn (Loading/NoActiveFridge/Error) mọi dòng vẫn tick được; tiến độ chuẩn bị đếm `ticked NEED / needCount`. | Tick dùng để theo dõi phần còn phải mua/chuẩn bị; đánh dấu món đã có sẵn trong tủ là vô nghĩa. |

## 4. Luật đối chiếu (nguồn sự thật cho RPC và test)

Với mỗi dòng `ri` của công thức, gọi `lots` = các lô hợp lệ (D5) trong tủ, cùng `ingredient_id`:

- `need` = `round(ri.qty_base * factor, 4)` (NULL nếu `ri.qty_base` NULL).
- `have_same_unit` = tổng `qty_base` của `lots` có `base_unit = ri.base_unit` và `qty_base IS NOT NULL`.
- `has_unmeasured` = tồn tại lô trong `lots` có `qty_base IS NULL` hoặc `base_unit <> ri.base_unit`.

| Điều kiện (xét từ trên xuống) | `availability` | Tab |
|---|---|---|
| `lots` rỗng | `MISSING` | Cần thêm |
| `ri.is_estimate = true` ("vừa đủ/tùy ý") | `AVAILABLE` | Đang có |
| `need` NULL (dòng `UNKNOWN`) | `POSSIBLY_AVAILABLE` | Đang có, ghi chú **"Chưa rõ định lượng"** |
| `have_same_unit >= need` | `AVAILABLE` | Đang có |
| `has_unmeasured` | `POSSIBLY_AVAILABLE` | Đang có, ghi chú **"Chưa rõ định lượng"** |
| còn lại (`0 <= have_same_unit < need`) | `INSUFFICIENT` | Cần thêm, "Có {have}, cần thêm {need − have}" |

`expired_in_fridge = true` khi dòng `MISSING` nhưng tủ có lô ACTIVE cùng `ingredient_id` đã quá hạn → ghi chú **"Có trong tủ nhưng đã hết hạn"**.

## 5. Contract RPC

```sql
public.get_recipe_availability(
  p_recipe_id uuid,
  p_servings  integer DEFAULT NULL,   -- NULL = khẩu phần gốc
  p_fridge_id uuid    DEFAULT NULL    -- NULL = user_settings.active_fridge_id
) RETURNS jsonb
```

Android: `postgrest.rpc("get_recipe_availability", {"p_recipe_id": ..., "p_servings": ...})`.

### 5.1. Response `200`

```json
{
  "recipe_id": "46208a76-3c4a-4ec3-b547-134815b53126",
  "fridge_status": "OK",
  "fridge_id": "b1f7c0de-0000-4000-8000-000000000001",
  "evaluated_on": "2026-11-30",
  "base_servings": 2,
  "servings": 4,
  "servings_scalable": true,
  "summary": { "total": 4, "available": 1, "possibly_available": 1, "insufficient": 1, "missing": 1 },
  "items": [
    { "recipe_ingredient_id": "1111…", "ingredient_id": "acbb…", "availability": "AVAILABLE",
      "required_qty_base": 400, "available_qty_base": 500, "missing_qty_base": 0, "base_unit": "g", "expired_in_fridge": false },
    { "recipe_ingredient_id": "2222…", "ingredient_id": "739b…", "availability": "POSSIBLY_AVAILABLE",
      "required_qty_base": null, "available_qty_base": null, "missing_qty_base": null, "base_unit": null, "expired_in_fridge": false },
    { "recipe_ingredient_id": "3333…", "ingredient_id": "5c1d…", "availability": "INSUFFICIENT",
      "required_qty_base": 300, "available_qty_base": 100, "missing_qty_base": 200, "base_unit": "g", "expired_in_fridge": false },
    { "recipe_ingredient_id": "4444…", "ingredient_id": "9e0a…", "availability": "MISSING",
      "required_qty_base": 2, "available_qty_base": 0, "missing_qty_base": 2, "base_unit": "pcs", "expired_in_fridge": true }
  ]
}
```

- `items` theo `sort_order` của `recipe_ingredients`, đủ **mọi** dòng của công thức; Android ghép với chi tiết bằng `recipe_ingredient_id`.
- `available_qty_base` / `missing_qty_base`: chỉ có số khi `required_qty_base` có số; `MISSING` → `available = 0`, `missing = required`.
- `servings_scalable = false` khi `base_servings` NULL; khi đó `servings = base_servings = null`, `p_servings` bị bỏ qua.
- **Chưa có tủ:** `fridge_status = "NO_ACTIVE_FRIDGE"`, `fridge_id = null`, `summary` toàn 0, `items = []`. Xảy ra khi `active_fridge_id` NULL **hoặc** trỏ tới tủ user không còn là thành viên (đã rời tủ).

### 5.2. Lỗi (`RAISE EXCEPTION` → PostgREST `400`, Android đọc `message`)

| `message` | Khi nào | Android hiển thị |
|---|---|---|
| `UNAUTHORIZED` | `auth.uid()` NULL | Phiên hết hạn → về màn đăng nhập |
| `RECIPE_NOT_FOUND` | Không có `recipes.id = p_recipe_id` | Empty state "Không tìm thấy công thức" (màn chi tiết cũng 404) |
| `INVALID_SERVINGS` | `p_servings` không NULL và ngoài `1..50` | Không xảy ra từ UI (stepper giới hạn 1..20); log + giữ giá trị cũ |
| `FORBIDDEN` | `p_fridge_id` truyền tường minh mà user không là thành viên | Không dùng ở F16 (Android không truyền `p_fridge_id`); dành cho F17 |

JWT hết hạn/thiếu → PostgREST `401` (`PGRST301`/`PGRST303`) → như `UNAUTHORIZED`. Lỗi mạng (`IOException`, `HttpRequestException`) → inline "Không thể đối chiếu tủ lạnh" + Thử lại.

### 5.3. Quyền

- `REVOKE ALL … FROM PUBLIC, anon`; `GRANT EXECUTE … TO authenticated`.
- `SECURITY INVOKER` → đọc `foods` qua RLS `foods_select_member`; membership kiểm tra tường minh bằng `private.is_fridge_member` để phân biệt "không có đồ" với "không có quyền" (tránh trả `MISSING` sai cho người ngoài tủ).
- Không dùng `service_role` ở client hay backend cho luồng này.

## 6. DTO Android

```kotlin
// Chi tiết (PostgREST) — bổ sung vào DETAIL_COLUMNS hiện có:
// recipe_ingredients(id,ingredient_id,name,quantity_text,quantity_num,unit_text,is_estimate,sort_order,ingredients(image_url))

@Serializable data class RecipeAvailabilityDto(
  @SerialName("recipe_id") val recipeId: String,
  @SerialName("fridge_status") val fridgeStatus: String,          // OK | NO_ACTIVE_FRIDGE
  @SerialName("fridge_id") val fridgeId: String? = null,
  @SerialName("evaluated_on") val evaluatedOn: String,
  @SerialName("base_servings") val baseServings: Int? = null,
  val servings: Int? = null,
  @SerialName("servings_scalable") val servingsScalable: Boolean,
  val items: List<RecipeIngredientAvailabilityDto> = emptyList(),
)

@Serializable data class RecipeIngredientAvailabilityDto(
  @SerialName("recipe_ingredient_id") val recipeIngredientId: String,
  @SerialName("ingredient_id") val ingredientId: String,
  val availability: String,                                       // AVAILABLE | POSSIBLY_AVAILABLE | INSUFFICIENT | MISSING
  @SerialName("required_qty_base") val requiredQtyBase: Double? = null,
  @SerialName("available_qty_base") val availableQtyBase: Double? = null,
  @SerialName("missing_qty_base") val missingQtyBase: Double? = null,
  @SerialName("base_unit") val baseUnit: String? = null,
  @SerialName("expired_in_fridge") val expiredInFridge: Boolean = false,
)
```

Domain: `IngredientAvailability` enum (giá trị lạ → `POSSIBLY_AVAILABLE`, không crash), `RecipeAvailability` sealed (`Matched(items, servings…)`, `NoActiveFridge`). Repository: `getRecipeAvailability(recipeId, servings: Int?)`, ném `RecipeDetailException(RecipeDetailError.{Network, Unauthorized, NotFound, Unknown})`.

## 7. Trạng thái UI

```
RecipeDetailUiState
├─ Loading
├─ NotFound                                  // RECIPE_NOT_FOUND / chi tiết rỗng
├─ Error(message)                            // mạng / không xác định, có Thử lại
└─ Content(recipe, servings, isFavorite…, checkedIngredientIds, completedStepIndices,
           pantry: PantryState, selectedTab: HAVE | NEED)

PantryState = Loading | NoActiveFridge | Error(message) | Ready(itemsById, haveCount, needCount)
```

- Stepper khẩu phần: `1..20`, tắt khi `servings_scalable = false`; đổi giá trị → scale hiển thị ngay, gọi lại RPC sau debounce 300 ms (hủy request cũ).
- Refresh: gọi lại RPC khi màn `ON_RESUME` (quay lại từ tab Tủ lạnh) và sau Thử lại; tick/khẩu phần giữ nguyên.
- Tab mặc định: `Cần thêm` nếu `needCount > 0`, ngược lại `Đang có`. Tab rỗng: "Tủ đã có đủ nguyên liệu" / "Tủ chưa có nguyên liệu nào của món này".
- `NoActiveFridge`: ẩn tab, hiện danh sách nguyên liệu thường + dòng "Chọn tủ lạnh để đối chiếu nguyên liệu".
- Counter header card Nguyên liệu: khi `Ready` hiển thị "Tủ đã có `haveCount/total`" (số nguyên liệu tủ đã có / tổng số dòng); khi pantry chưa sẵn hiển thị "Đã chuẩn bị `ticked/total`". Khi `Ready` và tab `Cần thêm` được chọn, dòng nhỏ "Đã chuẩn bị `ticked NEED/needCount`" nằm dưới segmented tabs, ngay trên danh sách (ẩn khi `needCount = 0`).
- Dòng nguyên liệu: ảnh `ingredients.image_url` (fallback icon `ic_recipe_ingredients`), tên, định lượng căn phải, ghi chú trạng thái (§4), nút tick tròn "đã chuẩn bị" — chỉ ở tab `Cần thêm` (D9); dòng tab `Đang có` không tick, không clickable.
- Mỗi section (Nguyên liệu / Sơ chế / Hướng dẫn / Thưởng thức) là card có chevron thu gọn/mở rộng, mặc định mở.

## 8. Luồng nghiệp vụ

### 8.1. Happy path

```mermaid
sequenceDiagram
  actor U as Người dùng
  participant S as RecipeDetailScreen
  participant VM as RecipeDetailViewModel
  participant R as RecipeRepository
  participant PG as PostgREST
  participant RPC as get_recipe_availability

  U->>S: Chạm thẻ món (F15/F20/F18)
  S->>VM: init(recipeId)
  par
    VM->>R: getRecipeDetail(id)
    R->>PG: GET recipes?id=eq.{id}&select=…
  and
    VM->>R: getRecipeAvailability(id, null)
    R->>RPC: rpc(p_recipe_id)
  end
  RPC-->>VM: fridge_status OK, items
  VM-->>S: Content + PantryState.Ready (tab Cần thêm nếu có thiếu)
  U->>S: Tăng khẩu phần 2 → 4
  S->>VM: setServings(4)
  VM-->>S: định lượng hiển thị ×2 ngay
  VM->>RPC: (debounce 300 ms) rpc(p_recipe_id, p_servings=4)
  RPC-->>S: cập nhật Đang có / Cần thêm
```

### 8.2. Edge cases

| # | Tình huống | Kỳ vọng |
|---|---|---|
| E1 | User chưa có tủ đang dùng / đã rời tủ đang dùng | `NO_ACTIVE_FRIDGE`; công thức hiển thị đủ, không tab, có gợi ý chọn tủ |
| E2 | Món có trong tủ nhưng **hết hạn** | `MISSING` + "Có trong tủ nhưng đã hết hạn" ở tab Cần thêm |
| E3 | Dòng `UNKNOWN` (vd "1 bó") và tủ có hàng | `POSSIBLY_AVAILABLE`, tab Đang có, "Chưa rõ định lượng" |
| E4 | Tủ có 100 g, công thức cần 150 g cho 2 người, chọn 4 người | `INSUFFICIENT`, "Có 100 g, cần thêm 200 g" |
| E5 | `servings` NULL | Stepper tắt; đối chiếu theo lượng gốc |
| E6 | `recipeId` không tồn tại / đã xóa | Màn NotFound, không retry vô hạn |
| E7 | Mất mạng khi đối chiếu (chi tiết đã tải) | Công thức vẫn hiển thị; card Nguyên liệu lỗi inline + Thử lại |
| E8 | JWT hết hạn | Về đăng nhập; đăng nhập lại mở lại màn → số liệu đúng với DB |
| E9 | Thành viên khác vừa dùng hết món trong tủ | Quay lại màn (`ON_RESUME`) → dòng chuyển sang Cần thêm |

## 9. Test cases & fixtures

### 9.1. SQL — `supabase/tests/f16_recipe_availability.sql` (PostgreSQL 17 local, rollback cuối file)

Fixture: 1 công thức `servings = 2` với 6 dòng: (a) EXACT 150 g, (b) EXACT 2 pcs, (c) UNKNOWN "1 bó", (d) `is_estimate`, (e) EXACT 100 ml, (f) EXACT 50 g. User A (OWNER tủ T1, active = T1), user B (không thuộc T1, không có active fridge).
Tồn T1: (a) 100 g + 200 g (2 lô) · (b) 1 pcs · (c) 1 lô qty UNKNOWN · (d) 1 lô · (e) 1 lô **hết hạn hôm qua** · (f) 1 lô `CONSUMED`.

| # | Gọi | Kỳ vọng |
|---|---|---|
| T1 | A, servings NULL | a AVAILABLE (300 ≥ 150) · b INSUFFICIENT (1/2) · c POSSIBLY · d AVAILABLE · e MISSING + expired · f MISSING |
| T2 | A, servings 4 | a AVAILABLE (300 ≥ 300) · b INSUFFICIENT missing 3 |
| T3 | A, servings 6 | a INSUFFICIENT (300/450, missing 150) |
| T4 | B | `NO_ACTIVE_FRIDGE`, `items = []` |
| T5 | B, `p_fridge_id = T1` | `FORBIDDEN` |
| T6 | A, recipe id ngẫu nhiên | `RECIPE_NOT_FOUND` |
| T7 | A, servings 0 / 51 | `INVALID_SERVINGS` |
| T8 | anon (không JWT) | `permission denied` (không có EXECUTE) |
| T9 | Công thức `servings` NULL, A, servings 4 | `servings_scalable = false`, lượng theo gốc |
| T10 | A rời T1 (active vẫn = T1) | `NO_ACTIVE_FRIDGE` |
| T11 | A, timezone không hợp lệ | fallback `Asia/Ho_Chi_Minh`, không lỗi |

### 9.2. Android unit test

- `RecipeAvailabilityDtoTest`: parse fixture §5.1, giá trị enum lạ, `NO_ACTIVE_FRIDGE`.
- `IngredientQuantityScalerTest`: `quantity_num` 1.5 × 2 = "3"; 0.5 × 3 = "1,5"; không `quantity_num` → nguyên văn; `is_estimate` → "Vừa đủ".
- `RecipeDetailViewModelTest`: chi tiết OK + RPC lỗi mạng → Content + `PantryState.Error`; Thử lại → Ready; `NoActiveFridge`; NotFound; debounce khẩu phần (2 lần đổi nhanh → 1 lần gọi RPC); tab mặc định; tick giữ nguyên sau refresh.
- Repository: map `RECIPE_NOT_FOUND`/`UNAUTHORIZED`/`PGRST301`/`IOException` → `RecipeDetailError`.

### 9.3. Smoke test dữ liệu thật (F16-B)

Tài khoản test có tủ: thêm 1 nguyên liệu khớp catalog của 1 món → mở chi tiết → thấy ở Đang có; đổi khẩu phần → chuyển Cần thêm khi thiếu; dùng hết món ở tab Tủ → quay lại thấy cập nhật; tắt mạng → lỗi inline; đăng xuất/đăng nhập lại → số liệu giữ đúng DB. Ảnh lưu ở `docs/evidence/f16/`.

## 10. Checklist peer review

- [x] Luật §4 khớp với cách `confirm_cooking` chọn lô (cùng `ingredient_id` + `base_unit`).
- [x] RPC là `SECURITY INVOKER`, không lộ dữ liệu tủ người khác (T5, T10).
- [x] Hết hạn tính theo `user_settings.timezone`.
- [x] OpenAPI `RecipeDetail.ingredients[].availability` cập nhật thêm `INSUFFICIENT` và ghi chú RPC.
- [x] Không hardcode secret / `service_role`.

## 11. FW-F16-C — tests, edge cases & demo (2026-12-04)

- [x] Live instrumentation `RecipeDetailLiveTest` (opt-in `f16Live=true`) trên Supabase thật: H1–H3 (tủ rỗng all-MISSING + detail khớp DB; AVAILABLE/INSUFFICIENT với `missing_qty_base` chính xác; scale ×2), E1–E6 (hết hạn loại khỏi "có" + `expired_in_fridge`; đơn vị không quy đổi → POSSIBLY_AVAILABLE; dùng hết → MISSING; `INVALID_SERVINGS`/`RECIPE_NOT_FOUND`/`FORBIDDEN` mapping; cách ly tủ khác; nhập tay không `ingredient_id` không khớp) — [evidence/f16/c/LIVE_TEST.txt](../evidence/f16/c/LIVE_TEST.txt).
- [x] UI pantry (tab Đang có/Cần thêm, stepper, tick chỉ ở NEED, ghi chú hết hạn/thiếu/không rõ định lượng) kiểm chứng trong cùng test + screenshots [evidence/f16/c/](../evidence/f16/c/).
- [x] Smoke `recipe-detail` (read-only): row + details + 12 dòng, scale ×2 qua RPC, `INVALID_SERVINGS`, `RECIPE_NOT_FOUND` — [SMOKE_RECIPE_DETAIL.md](../evidence/f16/c/SMOKE_RECIPE_DETAIL.md).
- [x] Demo offline: lỗi toàn trang + Thử lại; lỗi pantry inline khi nội dung vẫn hiển thị; phục hồi sau Thử lại.
- Giới hạn đã biết (không sửa): món nhập tay không `ingredient_id` không bao giờ khớp recipe line (khớp theo `ingredient_id`); đã kiểm chứng trong E6.
