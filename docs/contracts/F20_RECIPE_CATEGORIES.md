# F20 — Danh mục món ăn: data/API & UI contract (FW-F20-A)

> **Jira:** SCRUM-13 · **Sprint:** FW-W1 – Foundation · **Phụ thuộc:** FW-PL-02 (schema/migrations), FW-PL-03 (API conventions), FW-PL-05 (Supabase setup/RLS)
>
> **Trạng thái:** Contract chờ peer review. Màn 21 trong [DATA_MODEL.md §2](../DATA_MODEL.md) ("Danh mục món ăn — chưa có ảnh"). Tài liệu này **không** thêm bảng, view, migration hay Express endpoint; chỉ chốt cách Android đọc `public.recipes` qua PostgREST.

## 1. Phạm vi

| Trong phạm vi F20 | Ngoài phạm vi |
|---|---|
| Màn **Danh mục**: lưới các `category` thật trong DB, số món, ảnh đại diện | Tìm kiếm theo tên (F15 — đã có PR #15) |
| Màn **Món theo danh mục**: danh sách món của 1 category, lọc theo `method` có thật trong category đó, phân trang | Chi tiết công thức (màn 18), Reels (màn 19), Yêu thích (màn 20 — khác với mã tính năng F20 của task này) |
| Điều hướng Danh mục → Món theo danh mục → (Chi tiết – F18) | Đối chiếu tồn kho `AVAILABLE/MISSING` (F17) |
| Loading / Content / Empty / Error, test cases & fixtures | Sửa catalog từ app (catalog read-only với client) |

## 2. Dữ liệu thật (Supabase production, đọc ngày 2026-11-20)

Nguồn: dữ liệu nhóm crawl từ monngonmoingay.com, import vào `public.recipes`.

| Chỉ số | Giá trị |
|---|---|
| Tổng số món | **218** (tất cả có `image_url` và `recipe_details`) |
| Có video (`video_id IS NOT NULL`) | 205 |
| Số cặp `(category, method)` khác nhau | 102 |
| Độ khó | Dễ: 210 · Trung bình: 8 |

**12 `category`** (đếm số món): Thịt gà 26 · Thịt heo 22 · Cá 22 · Thịt vịt 21 · Thịt bò 21 · Mực/Bạch tuộc 21 · Tôm 20 · Nấm 14 · Ốc 14 · Cà chua 13 · Củ quả 13 · Các loại rau 11.

**11 `method`**: Chiên 30 · Món xào 29 · Gỏi/Trộn 26 · Nướng 25 · Canh/Súp 24 · Kho 22 · Lẩu 22 · Hấp/Tiềm 20 · Om/Rim 14 · Hầm 3 · Quay/Rôti 3.

> ⚠️ **Không hardcode danh sách.** Giá trị chứa `/` và tiền tố ("Món xào", "Canh/Súp", "Hấp/Tiềm"). Bộ chip đang hardcode ở nhánh F15-A (`Xào`, `Hấp`, `Luộc`, `Canh`) lọc bằng `eq("method", …)` nên **trả 0 kết quả** với dữ liệu thật; `Luộc` không tồn tại trong DB.

## 3. Quyết định kỹ thuật

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Android đọc **trực tiếp PostgREST** bảng `public.recipes` bằng JWT người dùng + publishable key. Không gọi Express `/recipe-categories` (giữ *contract-only* ở PL-03). | RLS đã cho `authenticated` đọc catalog; không có nghiệp vụ server. Cùng hướng F15-A. |
| D2 | Danh mục được **suy ra** từ `recipes.category`; **không** tạo bảng `recipe_categories`. | Khớp DATA_MODEL v1 và mô tả `/recipe-categories` ở PL-03 ("không có bảng category riêng"). |
| D3 | Đếm/gom nhóm **ở client**: tải 1 lần `select=category,method,image_url,name` (218 dòng, vài chục KB), rồi nhóm trong `GetRecipeCategoriesUseCase`. | PostgREST mặc định **tắt aggregate** (`count()`/`GROUP BY`) trên Supabase; tạo view/RPC là thay đổi schema chưa cần thiết ở quy mô 218 món. **Ngưỡng nâng cấp:** khi catalog > 1.000 dòng (giới hạn `max-rows` mặc định của PostgREST) → đề xuất view `public.recipe_category_summary` qua migration riêng và ghi `DECISIONS.md`. |
| D4 | Lọc món theo danh mục bằng `eq("category", <giá trị DB nguyên văn>)` và tùy chọn `eq("method", …)`; dùng index `idx_recipes_category_method (category, method)` có sẵn. | Chính xác, có index; không so khớp mờ. |
| D5 | Chip `method` trong màn Món theo danh mục lấy **từ dữ liệu của chính category đó** (D3), sắp theo số món giảm dần; chip đầu là "Tất cả". | Không bao giờ hiện chip cho kết quả rỗng. |
| D6 | Ảnh đại diện category = `image_url` của món **đầu tiên theo `name` tăng dần** trong category có ảnh; không có → placeholder. | Ổn định giữa các lần tải (không ngẫu nhiên). |
| D7 | Sắp xếp danh mục: **số món giảm dần**, hòa thì theo tên (collation tiếng Việt, `Collator(Locale("vi"))`). | Danh mục phổ biến lên đầu; thứ tự xác định để test được. |

## 4. Luồng nghiệp vụ

### 4.1. Happy path

```mermaid
sequenceDiagram
  actor U as Người dùng
  participant C as RecipeCategoriesScreen
  participant VM as RecipeCategoriesViewModel
  participant UC as GetRecipeCategoriesUseCase
  participant R as RecipeCatalogRepository
  participant PG as PostgREST (recipes, RLS authenticated)

  U->>C: Mở tab Công thức → "Danh mục"
  C->>VM: init
  VM->>UC: invoke()
  UC->>R: getCatalogFacets()
  R->>PG: GET /recipes?select=name,category,method,image_url
  PG-->>R: 218 dòng
  R-->>UC: List<RecipeFacet>
  UC-->>VM: 12 RecipeCategory (đã gom, đếm, sắp xếp)
  VM-->>C: Content(categories)
  U->>C: Chạm "Thịt gà"
  C->>C: navigate CategoryRecipes(category = "Thịt gà")
  Note over C,PG: Màn Món theo danh mục: GET /recipes?category=eq.Thịt gà&order=name&range=0-19 (+ method=eq.… khi chọn chip)
```

1. Màn Danh mục chỉ mở khi đã đăng nhập (dùng `AuthGateRoute` của F15-A).
2. ViewModel phát `Loading` → gọi use case → `Content` (≥ 1 danh mục) hoặc `Empty`.
3. Chạm 1 danh mục → màn **Món theo danh mục** với tham số `category` (giá trị DB nguyên văn, URL-encode khi đưa vào route — có dấu `/`).
4. Màn Món theo danh mục hiển thị tối đa 20 món/trang (`order=name.asc`, `range`), chip method lấy từ `RecipeCategory.methods` (D5).
5. Chọn chip → tải lại trang 1 với `method=eq.<giá trị>`; "Tất cả" bỏ điều kiện method.
6. Cuộn gần cuối → tải trang tiếp; dừng khi số món đã tải = `count` (header `Content-Range`, `Count.EXACT` như F15).
7. Chạm 1 món → Chi tiết công thức (F18; trước khi F18 có, mở màn chi tiết tạm của F15 nếu có).

### 4.2. Edge cases

| ID | Tình huống | Hành vi mong đợi |
|---|---|---|
| E1 | Catalog rỗng (0 dòng, vd. môi trường mới chưa seed) | `Empty`: "Chưa có công thức nào." Không hiện lỗi. |
| E2 | Mất mạng / timeout khi tải danh mục | `Error("Không tải được danh mục. Thử lại.")` + nút **Thử lại** gọi lại use case. |
| E3 | Phiên hết hạn / chưa đăng nhập (PostgREST trả `401`/`42501` vì `anon` không có `GRANT SELECT`) | Không hiện lỗi chung; chuyển về màn đăng nhập (AuthGate). |
| E4 | Lỗi khi tải **trang tiếp** của Món theo danh mục | Giữ danh sách đã có, hiện hàng "Tải thêm thất bại · Thử lại" cuối danh sách (giống F15). |
| E5 | Ảnh đại diện/ảnh món lỗi hoặc `image_url` NULL | Placeholder theo design system, không làm vỡ layout. |
| E6 | Tên danh mục có ký tự đặc biệt (`Mực/Bạch tuộc`) | Route dùng `Uri.encode`; filter PostgREST dùng giá trị gốc (SDK tự encode). |
| E7 | Category có khoảng trắng thừa / khác hoa thường giữa các dòng | Use case `trim()` trước khi gom; hiển thị giá trị đã trim; filter dùng giá trị **gốc** đầu tiên gặp. (Hiện dữ liệu sạch — 12 giá trị phân biệt.) |
| E8 | Chip method vừa chọn trả 0 món (dữ liệu đổi giữa 2 lần tải) | `Empty` trong danh sách: "Không có món phù hợp." + nút **Bỏ lọc**. |
| E9 | Người dùng chạm chip liên tục | Chỉ kết quả của chip **cuối cùng** được hiển thị (bỏ response cũ — cùng cơ chế stale-request của F15). |
| E10 | Catalog > 1.000 dòng | Ngoài v1; xem D3 (nâng cấp sang view). Test hiện tại khóa giả định ≤ 1.000. |

## 5. Contract dữ liệu

### 5.1. Truy vấn PostgREST

**Danh mục (1 request):**

```http
GET {SUPABASE_URL}/rest/v1/recipes?select=name,category,method,image_url
Authorization: Bearer <user access token>
apikey: <publishable key>
```

Kotlin (supabase-kt 3.x, như F15-A):

```kotlin
client.from("recipes").select(columns = Columns.list("name", "category", "method", "image_url"))
    .decodeList<RecipeFacetDto>()
```

**Món theo danh mục (phân trang):**

```http
GET /rest/v1/recipes?select=id,name,method,description,image_url,recipe_details(time_minutes,difficulty)
    &category=eq.Thịt gà&method=eq.Chiên&order=name.asc
Range: 0-19
Prefer: count=exact
```

- Cột trả về khớp `RecipeSearchDto` của F15 (chỉ cần tập con) để **tái dùng** mapper và item UI.
- Không gửi `fridge_id`, `user_id`; RLS `recipes_select_authenticated` cho mọi user đã đăng nhập.

### 5.2. Transport DTO (package `feature/recipe/data/model`)

```kotlin
@Serializable
data class RecipeFacetDto(
    val name: String,
    val category: String,
    val method: String,
    @SerialName("image_url") val imageUrl: String? = null,
)
```

### 5.3. Domain (package `feature/recipe/domain`)

```kotlin
data class RecipeFacet(val name: String, val category: String, val method: String, val imageUrl: String?)

data class MethodCount(val method: String, val recipeCount: Int)

data class RecipeCategory(
    val name: String,              // giá trị DB đã trim, dùng làm filter
    val recipeCount: Int,
    val coverImageUrl: String?,    // D6
    val methods: List<MethodCount>, // D5, count giảm dần
)

interface RecipeCatalogRepository {
    suspend fun getCatalogFacets(): List<RecipeFacet>
    suspend fun getRecipesByCategory(category: String, method: String?, offset: Long, limit: Int): RecipePage
}

class GetRecipeCategoriesUseCase  // facets -> List<RecipeCategory> theo D3, D5, D6, D7, E7
class GetRecipesByCategoryUseCase // validate limit 1..50, offset >= 0; method "Tất cả" -> null
```

`RecipePage(recipes: List<Recipe>, total: Int)` tái dùng model `Recipe` của F15-A.

### 5.4. Lỗi

| Nguồn | Map sang |
|---|---|
| `HttpRequestException`, `IOException`, timeout | `RecipeCatalogError.Network` → E2/E4 |
| `RestException` status `401`, hoặc PostgREST code `42501`/`PGRST301` | `RecipeCatalogError.Unauthorized` → E3 |
| Còn lại | `RecipeCatalogError.Unknown` → "Đã có lỗi. Thử lại." |

Không log URL đầy đủ có token; chỉ log status/code.

## 6. UI contract

Màn 21 **chưa có ảnh mẫu** trong `assets/`. Theo quy ước nhóm, chọn tham khảo bố cục từ **Dribbble + Pinterest** (từ khóa gợi ý: *recipe category grid*, *food app categories*), rồi dựng **chỉ bằng token** trong [DESIGN_SYSTEM.md](../DESIGN_SYSTEM.md) và [`FridgeWiseCard`](../../app/src/main/kotlin/com/fridgewise/app/ui/components/FridgeWiseCard.kt). Ảnh tham khảo đã chọn đính kèm vào PR F20-B, không commit ảnh của bên thứ ba vào repo.

### 6.1. Màn Danh mục — `RecipeCategoriesRoute` / `RecipeCategoriesScreen`

- Top bar: tiêu đề "Danh mục món ăn".
- `LazyVerticalGrid(GridCells.Adaptive(minSize = 160.dp))`: mỗi ô là `FridgeWiseCard(onClick)` gồm ảnh đại diện (tỉ lệ 4:3, `shapes.medium`), tên danh mục (`titleMedium`), dòng phụ "26 món" (`bodySmall`, `onSurfaceVariant`).
- `PullToRefreshBox` để tải lại (cũng dùng cho E7 khi catalog đổi).

```kotlin
sealed interface RecipeCategoriesUiState {
    data object Loading : RecipeCategoriesUiState
    data class Content(val categories: List<RecipeCategory>, val isRefreshing: Boolean = false) : RecipeCategoriesUiState
    data object Empty : RecipeCategoriesUiState
    data class Error(val message: String) : RecipeCategoriesUiState
}
```

### 6.2. Màn Món theo danh mục — `CategoryRecipesRoute` / `CategoryRecipesScreen`

- Top bar: nút quay lại + tên danh mục + "N món".
- Hàng `FilterChip` cuộn ngang: "Tất cả" + `methods` (D5).
- Danh sách món: **tái dùng item card của F15** (ảnh, tên, phương pháp, thời gian, độ khó).

```kotlin
data class CategoryRecipesUiState(
    val category: String,
    val methods: List<MethodCount> = emptyList(),
    val selectedMethod: String? = null,     // null = "Tất cả"
    val recipes: List<Recipe> = emptyList(),
    val total: Int = 0,
    val status: ListStatus = ListStatus.Loading,
)

sealed interface ListStatus {
    data object Loading : ListStatus          // trang 1
    data object Idle : ListStatus             // đã có dữ liệu, chưa tải thêm
    data object LoadingMore : ListStatus
    data object Empty : ListStatus            // E8
    data class Error(val message: String) : ListStatus          // lỗi trang 1
    data class LoadMoreError(val message: String) : ListStatus  // E4
}
```

### 6.3. Điều hướng

| Route | Tham số | Ghi chú |
|---|---|---|
| `recipe_categories` | — | Đặt sau `AuthGateRoute` |
| `category_recipes/{category}` | `category` = `Uri.encode(name)` | E6 |

Khi nhóm chuyển sang typed routes (ARCHITECTURE.md), đổi thành `@Serializable data class CategoryRecipes(val category: String)`.

## 7. Test cases & fixtures

### 7.1. Fixtures

```kotlin
val FACETS = listOf(
    RecipeFacet("Gà chiên nước mắm", "Thịt gà", "Chiên", "https://img/ga-chien.jpg"),
    RecipeFacet("Cánh gà nướng", "Thịt gà", "Nướng", "https://img/canh-ga.jpg"),
    RecipeFacet("Gà xào sả ớt", "Thịt gà", "Món xào", null),
    RecipeFacet("Mực hấp gừng", "Mực/Bạch tuộc", "Hấp/Tiềm", "https://img/muc.jpg"),
    RecipeFacet("Bạch tuộc nướng", " Mực/Bạch tuộc ", "Nướng", "https://img/bach-tuoc.jpg"), // E7: khoảng trắng thừa
    RecipeFacet("Canh chua cá lóc", "Cá", "Canh/Súp", "https://img/canh-chua.jpg"),
)
```

### 7.2. Unit — `GetRecipeCategoriesUseCase`

| TC | Input | Kỳ vọng |
|---|---|---|
| C1 | `FACETS` | 3 danh mục: `Thịt gà` (3), `Mực/Bạch tuộc` (2), `Cá` (1) theo đúng thứ tự (D7) |
| C2 | `FACETS` | `Mực/Bạch tuộc` gom cả dòng có khoảng trắng thừa (E7) |
| C3 | `FACETS` | Ảnh `Thịt gà` = ảnh của "Cánh gà nướng" (tên nhỏ nhất theo collation vi có ảnh — D6) |
| C4 | Category mà mọi món `imageUrl = null` | `coverImageUrl = null` |
| C5 | `FACETS` | `Thịt gà.methods` = Chiên 1, Món xào 1, Nướng 1 (hòa → theo tên) |
| C6 | 2 category cùng số món | Sắp theo tên tiếng Việt (vd. "Cà chua" trước "Củ quả") |
| C7 | `emptyList()` | `emptyList()` |

### 7.3. Unit — `RecipeCategoriesViewModel` (fake repository)

| TC | Kịch bản | Trạng thái kỳ vọng |
|---|---|---|
| VM1 | Repo trả `FACETS` | `Loading → Content(3 danh mục)` |
| VM2 | Repo trả rỗng | `Loading → Empty` (E1) |
| VM3 | Repo ném `Network` | `Loading → Error`; `retry()` → `Loading → Content` (E2) |
| VM4 | Repo ném `Unauthorized` | Phát sự kiện yêu cầu đăng nhập, không `Error` (E3) |
| VM5 | `refresh()` khi đang `Content` | `isRefreshing = true` rồi `Content` mới; lỗi refresh giữ dữ liệu cũ |

### 7.4. Unit — `CategoryRecipesViewModel`

| TC | Kịch bản | Kỳ vọng |
|---|---|---|
| L1 | Mở `Thịt gà` | Gọi repo `(category="Thịt gà", method=null, offset=0, limit=20)`; `Idle` với 20 món, `total=26` |
| L2 | Cuộn cuối | Gọi `offset=20`; nối 6 món; không gọi thêm khi đủ `total` |
| L3 | Chọn chip `Chiên` | Reset danh sách, gọi `method="Chiên", offset=0` |
| L4 | Chọn "Tất cả" | `method=null` |
| L5 | Trang 2 lỗi | `LoadMoreError`, giữ 20 món; `retryLoadMore()` gọi lại `offset=20` (E4) |
| L6 | Chip A rồi chip B nhanh, A trả về sau | Chỉ hiển thị kết quả B (E9) |
| L7 | Chip trả 0 món | `Empty`; `clearFilter()` → "Tất cả" (E8) |

### 7.5. Repository/DTO

- R1: `RecipeFacetDto` decode JSON thật (có `image_url: null`) → `RecipeFacet`.
- R2: `getRecipesByCategory` truyền đúng filter `category`, `method` (bỏ khi `null`), `order=name`, `range(offset, offset+limit-1)`, `Count.EXACT` — kiểm tra qua fake remote data source như `SupabaseRecipeRepositoryImplTest` của F15.
- R3: Map lỗi theo bảng §5.4.

### 7.6. Database — RLS & index

File [`supabase/tests/f20_recipe_categories.sql`](../../supabase/tests/f20_recipe_categories.sql) (PG17 local, tự `ROLLBACK`):

| TC | Kỳ vọng |
|---|---|
| DB1 | Role `authenticated` đọc được `recipes` và truy vấn gom nhóm trả đúng số món theo category của fixture |
| DB2 | Lọc `category = 'Mực/Bạch tuộc' AND method = 'Nướng'` trả đúng 1 dòng (giá trị có `/`) |
| DB3 | Role `anon` đọc `recipes` → `insufficient_privilege` (E3) |
| DB4 | Index `idx_recipes_category_method` tồn tại |

### 7.7. Smoke test dữ liệu thật (cho FW-F20-B/C)

1. Đăng nhập app debug → mở Danh mục: thấy **12** danh mục, `Thịt gà` đứng đầu với **26** món.
2. Mở `Mực/Bạch tuộc` → 21 món; chip gồm các method thật của danh mục này.
3. Chọn từng chip → số món khớp truy vấn SQL `select method, count(*) from recipes where category = 'Mực/Bạch tuộc' group by 1`.
4. Bật chế độ máy bay → E2; đăng xuất → E3. Lưu ảnh vào `docs/evidence/f20/`.

## 8. Truy vết acceptance criteria

| Tiêu chí SCRUM-13 | Đáp ứng tại |
|---|---|
| Workflow happy-path + ≥ 2 edge cases (danh mục/phương pháp nấu, dữ liệu mẫu, ảnh, navigation) | §4.1, §4.2 (E1–E10), §6.3 |
| DTO + API contract / Supabase data access | §5 |
| Test cases/fixtures | §7, `supabase/tests/f20_recipe_categories.sql` |

## 9. Câu hỏi cần nhóm chốt

1. **Chip method ở F15-A** đang hardcode và lọc sai 4/8 chip (§2). Đề xuất F15 dùng chung `RecipeCategory.methods`/danh sách method từ DB thay vì hằng số — ai sửa (PR #15 hay F20-B)?
2. Màn Danh mục đặt ở đâu: tab riêng trên bottom bar, hay mục "Danh mục" trong màn Công thức (ảnh 07 có chip danh mục)?
3. Gom client-side (D3) có chấp nhận cho v1 không, hay nhóm muốn view `recipe_category_summary` ngay?
4. Có cần icon riêng cho từng danh mục thay vì ảnh món đại diện (D6)?
