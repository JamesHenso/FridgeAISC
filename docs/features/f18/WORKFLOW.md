# FW-F18-A — Favorites workflow và data contract

> **Owner:** Võ Ngọc Cường (24120275) · **Sprint:** FW-W2 · **Feature:** F18
> **Trạng thái:** Chờ peer review. Tài liệu này chốt contract cho các task triển khai tiếp theo; không tạo Express endpoint, migration hay Favorites UI mới.

## 1. Mục tiêu và ranh giới

FW-F18-A phân rã nghiệp vụ thích/bỏ thích/lấy danh sách yêu thích, chốt Supabase data access, validation, quyền truy cập, UI state và chiến lược đồng bộ giữa Recipe List, Recipe Detail và Favorites.

| Trong phạm vi | Ngoài phạm vi |
|---|---|
| Audit implementation/schema/RLS hiện có | Xây toàn bộ Favorites screen |
| Contract truy vấn `favorites`, DTO/domain/state dự kiến | Thêm Express route `/favorites` |
| Luồng happy path, lỗi, retry và session isolation | Deploy migration hoặc thay đổi production |
| Test cases, fixture SQL và checklist bàn giao | Realtime cross-device (có thể bổ sung sau) |

## 2. Hiện trạng repository

| Câu hỏi | Kết luận kiểm tra |
|---|---|
| F18 đã đến đâu? | Recipe Detail đã tải trạng thái tim, optimistic update, rollback và snackbar. Bottom tab Favorites vẫn là `ComingSoon`; Recipe List chưa hiển thị/đồng bộ tim. |
| Nơi lưu? | `public.favorites(user_id, recipe_id, created_at)` là nguồn chân lý duy nhất. |
| Thêm/xóa/status? | Có trong `RecipeRepository` → `SupabaseRecipeRepositoryImpl` → `SupabaseRecipeRemoteDataSource`; thêm dùng UPSERT bỏ trùng, xóa dùng DELETE, status dùng SELECT. Chưa có list favorites. |
| State ở đâu? | `RecipeDetailViewModel` giữ state cục bộ; chưa có store dùng chung cho List/Detail/Favorites. |
| Chung nguồn dữ liệu? | Cùng DB nhưng chưa cùng state stream trong process; vì vậy quay lại màn khác có thể thấy state cũ cho tới khi reload. |
| API contract? | OpenAPI có contract-only `/favorites`, nhưng runtime Android hiện đi thẳng Supabase như F15/F20. Không có Express handler và không cần tạo. |
| Tái sử dụng? | `Recipe`, `RecipeSearchDto`, mapper, `RecipeRepository`, `AuthSessionProvider`, remote data source, state/error components và Recipe card/detail UI. |
| Còn thiếu? | Get favorites + pagination, shared favorite state, session reset, list/card heart, Favorites states/UI, stale-response protection, integration/RLS evidence. |
| Dependency/blocker? | Cần tài khoản Supabase test/emulator để smoke test thật; cần peer review trước khi triển khai shared store. |

Không thay đổi schema: bảng, FK, khóa chính kép, index và RLS hiện có đã đáp ứng nghiệp vụ.

## 3. Quyết định kỹ thuật

| ID | Quyết định | Lý do |
|---|---|---|
| D1 | Android truy cập trực tiếp Supabase PostgREST bằng publishable key + JWT user. | Kiến trúc recipe hiện tại đã dùng cách này; RLS đủ bảo vệ, không có nghiệp vụ server cần Express. |
| D2 | Dùng thao tác đặt trạng thái rõ ràng `setFavorite(recipeId, desired)`; không expose toggle ở repository. | Retry an toàn và không đảo nhầm trạng thái. |
| D3 | `INSERT ... ON CONFLICT (user_id, recipe_id) DO NOTHING` và DELETE không yêu cầu row tồn tại. | Add/remove đều idempotent. |
| D4 | `user_id` lấy từ session hiện tại và luôn bị RLS kiểm tra với `auth.uid()`; client không được chọn user khác. | Chống truy cập chéo tài khoản; service role không vào APK. |
| D5 | F18-B triển khai một singleton `FavoriteStateStore` theo session, expose `StateFlow<FavoriteSnapshot>`. | List/Detail/Favorites quan sát cùng một nguồn state trong app. |
| D6 | Optimistic update theo từng `recipeId`, serialize/coalesce mutation cho cùng ID; response cũ không được ghi đè desired state mới. | Xử lý nhấn liên tục và hai màn cùng thao tác. |
| D7 | Favorites sắp xếp `created_at DESC, recipe_id ASC`, phân trang keyset `(created_at, recipe_id)`, mặc định 20, tối đa 50. | Thứ tự ổn định; tránh lệch trang khi có mutation. |
| D8 | Logout/account switch hủy job, xóa snapshot và mutation pending trước khi nạp session mới. | Không rò favorites của tài khoản trước. |

## 4. Workflow

### 4.1 Thích/bỏ thích

```mermaid
sequenceDiagram
  actor U as User
  participant UI as List / Detail / Favorites
  participant VM as ViewModel
  participant Store as FavoriteStateStore
  participant Repo as RecipeRepository
  participant PG as Supabase PostgREST + RLS

  U->>UI: Chọn trạng thái tim mong muốn
  UI->>VM: setFavorite(recipeId, desired)
  VM->>Store: mutate(recipeId, desired)
  Store-->>UI: Optimistic snapshot + pending[recipeId]
  Store->>Repo: setFavorite(recipeId, desired)
  alt desired = true
    Repo->>PG: UPSERT favorites(user_id, recipe_id), ignore duplicate
  else desired = false
    Repo->>PG: DELETE own favorite
  end
  PG-->>Repo: success / error (JWT + RLS)
  alt thành công và đây là generation mới nhất
    Store-->>UI: confirmed snapshot, clear pending
  else lỗi xác định
    Store-->>UI: rollback confirmed state + effect lỗi
  else timeout/kết quả không xác định
    Store->>Repo: refresh status/list
    Store-->>UI: authoritative snapshot
  end
```

**Preconditions:** session hợp lệ; `recipeId` là UUID không rỗng; recipe còn tồn tại.

**Trigger:** user nhấn tim trên List/Detail hoặc bỏ tim ở Favorites.

**Main flow:** UI gửi desired state → store optimistic → repository UPSERT/DELETE → xác nhận → ba màn nhận cùng snapshot.

**Alternative:** add trùng hoặc remove row không tồn tại vẫn thành công và giữ desired state.

**Error:** unauthorized yêu cầu đăng nhập lại; network/5xx rollback hoặc refresh; FK/recipe không tồn tại map `NOT_FOUND`; invalid UUID map `VALIDATION`.

**Postcondition:** DB và snapshot có cùng trạng thái; Favorites thêm/xóa item tương ứng.

**Quyền:** chỉ `authenticated`; RLS buộc `auth.uid() = user_id` cho SELECT/INSERT/DELETE.

### 4.2 Lấy danh sách yêu thích

```mermaid
flowchart TD
  A[Mở tab Favorites] --> B{Có session?}
  B -- Không --> U[Unauthenticated / Auth Gate]
  B -- Có --> L[Loading]
  L --> Q[SELECT favorites + recipes\norder created_at desc, recipe_id asc]
  Q -->|dữ liệu| C[Content + next cursor]
  Q -->|0 row| E[Empty]
  Q -->|lỗi| X[Error + Retry]
  X -->|Retry| L
  C -->|Load more| M[LoadingMore, giữ list cũ]
  M -->|lỗi| P[PaginationError, giữ list cũ]
```

**Preconditions:** session hiện tại đã xác thực.

**Trigger:** mở tab, pull-to-refresh, retry, restart hoặc session thay đổi.

**Main flow:** query chỉ rows của current user qua RLS, join recipe card, map DTO → domain, cập nhật store.

**Empty:** `data=[]`, không coi là lỗi.

**Error:** giữ dữ liệu đã xác nhận khi refresh/load-more lỗi; trang đầu lỗi hiển thị retry.

**Postcondition:** snapshot chứa ordered recipes + favorite ID set của đúng session.

## 5. Supabase data access contract

### 5.1 Authentication và validation chung

- Bắt buộc Supabase Auth session; publishable/anon key không tự cấp quyền nếu thiếu JWT.
- `recipe_id`: required, UUID hợp lệ, không blank. Recipe phải tồn tại; FK từ `favorites.recipe_id` bảo vệ ở DB.
- Không có request field `user_id` ở presentation/domain API. Data adapter lấy current user để tạo row; RLS là lớp quyết định cuối cùng.
- `limit`: 1..50, mặc định 20. Cursor opaque do adapter encode từ `(created_at, recipe_id)`; cursor sai → validation error.
- `created_at` chỉ do DB tạo, RFC 3339 UTC khi decode.

### 5.2 Get favorites

```http
GET /rest/v1/favorites
  ?select=recipe_id,created_at,recipes(id,name,category,method,description,image_url,video_id,recipe_details(servings,time_minutes,difficulty,video_url))
  &order=created_at.desc,recipe_id.asc
  &limit=20
Authorization: Bearer <user JWT>
apikey: <publishable key>
```

RLS tự giới hạn `user_id = auth.uid()`; không gửi filter user của tài khoản khác. Trang sau thêm điều kiện keyset từ cursor. Response là mảng; rỗng là `[]`.

DTO dự kiến cho F18-B (không làm rò transport model sang UI):

```kotlin
@Serializable
data class FavoriteRowDto(
    @SerialName("recipe_id") val recipeId: String,
    @SerialName("created_at") val createdAt: String,
    val recipes: RecipeSearchDto,
)

data class FavoritePage(
    val recipes: List<Recipe>,
    val favoriteIds: Set<String>,
    val nextCursor: String?,
)
```

Required: `recipe_id`, `created_at`, `recipes`. Nullable chỉ theo `RecipeSearchDto` hiện có (`description`, `image_url`, detail fields...). Row có recipe null là dữ liệu lỗi vì FK `ON DELETE CASCADE` phải loại orphan.

### 5.3 Get status

```http
GET /rest/v1/favorites?select=recipe_id&recipe_id=eq.<uuid>&limit=1
```

`[]` → false, một row → true. Không cần endpoint status riêng. Sau khi shared store đã hydrated, ưu tiên đọc ID set trong store; chỉ query riêng khi mở deep link trước lần hydrate hoặc cần reconcile.

### 5.4 Add favorite (desired = true)

SDK hiện tại:

```kotlin
client.from("favorites").upsert(
    FavoriteRowDto(userId = currentSessionUserId, recipeId = recipeId)
) {
    onConflict = "user_id,recipe_id"
    ignoreDuplicates = true
}
```

- Idempotent: gọi lặp không tạo row thứ hai nhờ PK `(user_id, recipe_id)`.
- Recipe không tồn tại → FK error, map `NOT_FOUND`/`RECIPE_NOT_FOUND` ở app layer.
- Session thiếu/hết hạn hoặc RLS từ chối → `UNAUTHORIZED`/`FORBIDDEN` tương ứng.

### 5.5 Remove favorite (desired = false)

```http
DELETE /rest/v1/favorites?user_id=eq.<current uid>&recipe_id=eq.<uuid>
```

Delete zero row vẫn là success vì desired state đã đạt. RLS ngăn xóa row của user khác. Không xóa recipe.

### 5.6 Error mapping

| Nguồn | App error | UI |
|---|---|---|
| UUID/cursor/limit sai | `Validation` | Không gửi request; thông báo an toàn |
| Thiếu/hết session, HTTP 401 | `Unauthenticated` | Auth Gate; clear store |
| PostgreSQL `42501` / RLS | `Forbidden` | Không đổi confirmed state; ghi log không chứa token |
| FK `23503` | `RecipeNotFound` | Rollback, loại recipe stale khi refresh |
| Network/timeout | `Network` hoặc `UnknownCommit` | Rollback nếu chắc chắn chưa commit; nếu không chắc thì reconcile |
| 5xx/PostgREST khác | `Service` | Rollback + retry |
| Decode/schema mismatch | `Data` | Error + telemetry không PII |

## 6. Database và RLS

Schema hiện có:

```sql
CREATE TABLE public.favorites (
  user_id uuid NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  recipe_id uuid NOT NULL REFERENCES public.recipes(id) ON DELETE CASCADE,
  created_at timestamptz NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, recipe_id)
);
CREATE INDEX idx_favorites_recipe ON public.favorites (recipe_id);
```

- PK phục vụ list theo user và chống trùng; index `recipe_id` phục vụ reverse lookup/cascade.
- Xóa user/profile hoặc recipe tự xóa favorite.
- `GRANT SELECT, INSERT, DELETE` cho `authenticated`; không grant UPDATE.
- Policies `favorites_select_own`, `favorites_insert_own`, `favorites_delete_own` đều so `auth.uid()` với `user_id`.
- Không cần migration/RPC/Realtime publication mới trong F18-A.

## 7. UI state và đồng bộ

Contract đề xuất cho F18-B:

```kotlin
sealed interface FavoritesUiState {
    data object Initial : FavoritesUiState
    data object Loading : FavoritesUiState
    data class Content(val recipes: List<Recipe>, val canLoadMore: Boolean) : FavoritesUiState
    data object Empty : FavoritesUiState
    data class Error(val message: UiText, val requiresSignIn: Boolean = false) : FavoritesUiState
    data class LoadingMore(val recipes: List<Recipe>) : FavoritesUiState
    data class PaginationError(val recipes: List<Recipe>, val message: UiText) : FavoritesUiState
}

data class FavoriteSnapshot(
    val sessionId: String?,
    val confirmedIds: Set<String>,
    val desiredIds: Set<String>,
    val pendingRecipeIds: Set<String>,
    val generation: Long,
)
```

Nguyên tắc mutation:

1. Mỗi `recipeId` chỉ có một worker tuần tự; click mới cập nhật `desired` và coalesce request kế tiếp.
2. UI render `desiredIds`; Favorites list loại item optimistic nhưng giữ đủ dữ liệu để rollback.
3. Mỗi response mang `sessionId + generation`; response cũ hoặc của session cũ bị bỏ.
4. Thành công cập nhật `confirmedIds`; lỗi xác định rollback về confirmed; timeout không xác định gọi status/list để reconcile.
5. App foreground/restart tải lại từ DB. Không coi cache process là authoritative.
6. Logout/account switch clear store ngay trước khi tải user mới.

## 8. Edge cases

| Tình huống | Hành vi bắt buộc |
|---|---|
| Add nhiều lần | Một row; UI settled true; không snackbar lỗi. |
| Nhấn liên tục | Coalesce theo desired cuối; response cũ không thắng response mới. |
| Chưa đăng nhập/session hết hạn | Không mutation; clear state và mở Auth Gate. |
| ID sai/recipe bị xóa | Không tạo row; rollback; refresh loại item stale. |
| Mất mạng/5xx | Không crash; rollback/reconcile; cho retry. |
| Hai màn cùng thao tác | Cùng store nên cùng pending/desired; serialize theo recipe ID. |
| User A truy cập B | RLS trả 0 row hoặc từ chối write/delete; không cho client chọn B. |
| Favorites rỗng | `Empty`, không phải Error. |
| Logout → login tài khoản khác | Cancel generation cũ, clear snapshot, tải snapshot mới. |
| Restart | Tải lại từ Supabase; không dựa vào state cũ trong RAM. |

## 9. Bàn giao triển khai

- **F18-B (data/state):** thêm list query + DTO/mapper, `FavoriteStateStore`, repository contract không có default no-op, session observer, error mapper và unit/integration tests.
- **F18-C (UI/integration):** Favorites route/screen, heart trên Recipe List/card, bind Detail vào shared store, loading/empty/error/retry, UI tests và accessibility.
- **QA/owner:** chạy SQL RLS test local, smoke với hai tài khoản thật, chụp evidence; peer review contract trước khi đánh dấu hoàn tất.

## 10. Quyết định khi triển khai FW-F18-B

FW-F18-B tích hợp List, Detail và tab Favorites trong cùng một ViewModel. Khi đổi phiên, ViewModel hủy công việc cũ và bỏ response thuộc phiên cũ. So với thiết kế ban đầu ở mục 7, UI dùng xác nhận từ server, theo dõi ghi theo từng recipe và đọc lại trạng thái recipe đó khi mất phản hồi ghi.

Tab Favorites giữ danh sách trang và cursor riêng. Tập ID của phiên cung cấp trạng thái tim và tổng số món. Tab tải trang đầu khi mở lần đầu và gọi Supabase khi người dùng bấm Xem thêm. Kéo làm mới đọc trang đầu và tập ID. Lỗi trang chỉ hiện trong Favorites, lỗi ghi được gửi về màn đã phát sinh thao tác khi màn đó còn hoạt động. Xem [hợp đồng runtime](../../API_CONTRACTS.md#fw-f18-b--tích-hợp-android) và [checklist triển khai](F18_B_CHECKLIST.md).
