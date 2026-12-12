# Kiến trúc Android FridgeWise

**Trạng thái:** Quy ước nền tảng có vertical slice mẫu; hệ thống nghiệp vụ 25 màn hình, API, database, auth chưa triển khai. Không đánh đồng `FoundationRepositoryImpl` với backend thật.

## Stack hiện đã cấu hình

- Kotlin, Compose Material 3, single-activity, MVVM + UDF, `StateFlow`, coroutines.
- Hilt (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, repository `@Binds`).
- Navigation Compose với một demo destination; chưa chốt graph đăng nhập và màn hình chính.
- Gradle Kotlin DSL, version catalog, Java 21, Spotless/ktlint.
- Unit test và một Compose UI test mẫu.

## Dependency direction

```mermaid
flowchart TD
  UI[Compose Screen] --> VM[ViewModel / UiState]
  VM --> UC[Use Case]
  UC --> RI[Repository Interface]
  IMPL[Repository Implementation] --> RI
  IMPL --> SUPABASE[Supabase - PostgreSQL/Storage/Realtime]
  IMPL --> REMOTE[Backend API - proposed]
```

- Presentation chỉ nhận `UiState`, dispatch user actions; **không** gọi `Retrofit`/Supabase trực tiếp từ composable.
- Domain models không tham chiếu Android UI/transport DTO.
- Repository interface đặt ở domain, data implementation phụ thuộc domain; không phụ thuộc ngược.
- Hilt quản lý wiring. Không sử dụng `Context` trong ViewModel nếu không cần thiết.
- `Foundation*` chỉ là ví dụ sử dụng fake in-memory repository, sẽ thay/loại bỏ khi có feature thật.

## Package/module strategy

Hiện chỉ có Gradle module `:app`; tách theo **feature packages** khi phát triển: `feature/auth`, `feature/inventory`, `feature/intake`, `feature/recipe`, `feature/analytics`, `feature/settings`, `feature/family`. Chỉ tách Gradle modules thực tế nếu compile/dependency ownership có lợi, không tạo module rỗng hàng loạt.

## Android data integration (planned, NOT implemented)

- Supabase Auth (Email/Google); service-role key tuyệt đối không vào APK.
- Node/Express/TypeScript backend làm server-side authorization và nghiệp vụ tồn kho, OCR, báo cáo.
- Supabase PostgreSQL, Storage, Realtime; cần RLS, quyền cho tủ chia sẻ, cơ chế chống cập nhật trùng.
- Không dùng database local (Room/SQLite) trên Android; toàn bộ dữ liệu nghiệp vụ và lưu trữ dùng trực tiếp Supabase (PostgreSQL, Auth, Storage, Realtime).
- Retrofit/OkHttp + kotlinx.serialization, Supabase SDK, WorkManager reminders chỉ được tích hợp sau khi ký duyệt contracts. Không đưa SDK hay fake endpoints vào app cho đủ danh sách.

## State convention

Mỗi screen có `UiState` immutable, tối thiểu Loading / Content / Empty / Error theo nhu cầu, ViewModel expose `StateFlow`; collect với `collectAsStateWithLifecycle()`. One-off effects dùng cơ chế rõ ràng khi triển khai navigation/snackbar.

## Navigational decisions

**FW-PL-04 (typed routes, Navigation Compose 2.10)** — `navigation/`:

- `FridgeWiseNavHost` là root: phiên Supabase (`AuthViewModel.uiState`) quyết định graph. `Loading` → `FridgeWiseLoadingState`; `SignedOut` → `AuthNavHost` (`SignInDestination` → `SignUpDestination`); `Authenticated` → `MainScaffold`. Đăng nhập/đăng xuất **đổi graph**, nên Back không quay lại màn auth.
- `MainScaffold`: top bar `FridgeWiseWordmark` + "Đăng xuất", `FridgeWiseBottomBar` 5 tab (`TopLevelDestination`), mỗi tab giữ back stack riêng (`saveState`/`restoreState`). Tab Công thức là nested graph `RecipesGraph`; màn con của tab (vd. F20 Danh mục) thêm qua tham số `recipesGraph` để tab vẫn được chọn.
- Tab chưa có feature hiển thị trạng thái "Sắp ra mắt" (không dữ liệu giả). Khi feature merge, thay `composable<XxxDestination>` tương ứng.
- Đặt tên: object điều hướng là `XxxDestination`/`XxxGraph`; `XxxRoute` vẫn là composable nối Hilt.
- Insets: `MainActivity` không bọc `Scaffold`; main dùng `Scaffold` (`innerPadding` + `consumeWindowInsets`), auth dùng `safeDrawingPadding`.
- Deep link: chưa có (chờ chốt Site URL/redirect của Supabase Auth). Không tạo global NavController trong repo/data layers.

## Quy ước API & security

- All per-user/fridge operations cần xác thực và server-side membership checks; JWT không thay quyền truy cập dữ liệu.
- API lỗi phải có error code ổn định, không log access token/image OCR hoặc dữ liệu cá nhân.
- Dev và production dùng HTTPS (ngoại lệ localhost emulator chỉ khi có cấu hình debug riêng được duyệt).
- Không lưu secrets trong BuildConfig, resources, README hoặc screenshot.

## Decision log

Xem [DECISIONS.md](DECISIONS.md), [DATA_MODEL.md](DATA_MODEL.md), [API_CONTRACTS.md](API_CONTRACTS.md), [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md).
