# Testing strategy

## Local / required checks

```bash
./gradlew spotlessCheck
./gradlew lintDebug
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

**CI** chạy bốn checks này cho PR vào `develop` và `main`. Emulator workflow chạy lịch/dispatch `connectedDebugAndroidTest`; không giả định emulator chạy sẵn trên CI.

## Test pyramid

- Unit: UseCase, mapping, validation, stock math/FEFO sau khi thiết kế xong, ViewModel state transitions với fake repository.
- Integration: networking với mock HTTP, Supabase PostgreSQL schema & RLS policies, auth boundaries, conflict/retry/idempotency.
- UI instrumentation: Compose render/interaction, navigation, permission workflow, accessibility.
- Backend contract: OpenAPI validation, 401/403, shared fridge access control, OCR draft→confirm, atomic stock deduction.

Hiện `FoundationUseCaseTest` và `FoundationScreenTest` chỉ chứng minh pattern mẫu, không phải test nghiệp vụ toàn app. Unit test trong scaffold gốc vẫn còn để tương thích, sẽ được thay bằng business tests.

## Manual device checks

Android 8+ (minSdk 26), Android 12/13 (notification permission nếu triển khai), Android mới nhất; portrait, rotation, dark mode hệ thống (xác nhận app vẫn giữ Light Mode), mất mạng, token expiry; tránh ghi credentials vào screenshots/logs.

Khi test trên **thiết bị thật qua USB (ADB)** với backend local (`PORT=3000`):
- Đặt `api.baseUrl=http://127.0.0.1:3000/api/v1/` trong `local.properties` (emulator giữ mặc định `http://10.0.2.2:3000/api/v1/`).
- Chạy `adb reverse tcp:3000 tcp:3000` (hoặc `npm run adb:reverse` trong `backend/`) mỗi lần cắm lại cáp USB.

## Feature checklist — F02 Đăng ký

Contract: `docs/contracts/F02_SIGN_UP.md` (PR FW-F02-A). Bằng chứng chạy thật: [`docs/evidence/f02/REPORT.md`](evidence/f02/REPORT.md).

| Loại | Lệnh | Phủ |
|---|---|---|
| Unit (JVM) | `./gradlew testDebugUnitTest --tests "com.fridgewise.app.feature.auth.*"` | Validation V1–V9, ViewModel M1–M6, map lỗi Supabase, `SignUpUseCase` |
| UI integration (emulator) | `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.SignUpFlowTest` | 2 happy path + 6 negative/edge (E1, E6, E7, E8, form lỗi, ẩn/hiện mật khẩu) |
| Smoke dữ liệu thật | Thủ công theo contract §7.6 | Đăng ký thật, trigger tạo profile/tủ `OWNER`, E2, E7 |

- `SignUpFlowTest` dùng route/ViewModel/use case thật nhưng **thay Supabase bằng repository trong bộ nhớ**, để chạy lặp lại không tạo user trên project chung.
- Smoke test thật cần `SUPABASE_URL` và `SUPABASE_PUBLISHABLE_KEY` trong `local.properties` (gitignored) và **email của thành viên org Supabase** (SMTP mặc định chỉ gửi tới thành viên). Mỗi lần đăng ký lại cùng email sẽ làm mất hiệu lực link xác nhận cũ.
- Dọn user test: xóa `fridges` của user trước (`owner_id` là `ON DELETE RESTRICT`), rồi xóa `auth.users` — SQL mẫu trong REPORT.

## Feature checklist — F20 Danh mục món ăn

Contract: `docs/contracts/F20_RECIPE_CATEGORIES.md`. Bằng chứng: [`docs/evidence/f20/REPORT.md`](evidence/f20/REPORT.md).

| Loại | Lệnh | Phủ |
|---|---|---|
| Unit (JVM) | `./gradlew testDebugUnitTest --tests "com.fridgewise.app.feature.recipe.*"` | Gom danh mục, phân trang, ViewModel chọn danh mục/cách nấu |
| UI integration (emulator) | `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.RecipeCategoriesFlowTest` | Thanh danh mục trong tab Công thức: happy path, E2, E6/E7, E8, bỏ danh mục giữ cách nấu |
| Smoke dữ liệu thật | Thủ công, cần đăng nhập tài khoản test | 218 món / 12 danh mục, lọc kết hợp danh mục + cách nấu |

- `connectedDebugAndroidTest` gỡ app sau khi chạy (mất phiên đăng nhập trên emulator): chụp ảnh smoke test trước rồi mới chạy test UI.

## Feature checklist — FW-Q2-01 Nhập thực phẩm

Contract [FW-Q2-01](contracts/FW_Q2_01_FOOD_INPUT.md). Kết quả chạy trong [báo cáo kiểm thử](evidence/q2-01/REPORT.md).

| Loại | Kiểm tra |
|---|---|
| Unit (JVM) | `FoodInputValidationTest` kiểm tra chuẩn hóa, ngày nhuận, ngày không rõ thứ tự, giá 0 và tràn `bigint`. `InventoryViewModelTest` kiểm tra form lỗi, quyền và retry cùng idempotency key. |
| UI integration (emulator) | Chạy `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.feature.inventory.ManualFoodFlowTest`. Test dùng Inventory route và ViewModel thật với repository trong bộ nhớ. |
| Smoke PostgreSQL cục bộ | Trên DB tạm đã áp dụng shim và migrations, chạy `psql -X -f supabase/tests/q2_01_manual_food_smoke.sql`. Kiểm tra lô, sự kiện `PURCHASE` và idempotency, rồi rollback dữ liệu test. |
| Smoke Supabase | Đăng nhập tài khoản test có quyền `OWNER` hoặc `EDITOR` trên tủ test. Nhập ngày `31/02/2028` và xác nhận form hiện lỗi. Sửa thành `29/02/2028`, nhập đơn vị ` KG ` và giá `25.000 đ`, rồi lưu. Tải lại kho và kiểm tra lô mới có đơn vị `kg`. Đối chiếu `expiry_date` là `2028-02-29`, `price_vnd` là `25000` và có một sự kiện `PURCHASE`. |

## Feature checklist — FW-Q3-03 API smoke scripts

Script smoke chạy lại được, không phá hủy dữ liệu, trong `backend/scripts/smoke/`. Hướng dẫn đầy đủ: [scripts/smoke/README.md](../backend/scripts/smoke/README.md). Log chạy thật: [`docs/evidence/q3-03/SMOKE_LOG.md`](evidence/q3-03/SMOKE_LOG.md).

| Loại | Kiểm tra |
|---|---|
| Unit (tsc/eslint/prettier) | Nằm trong `npm run check` của backend vì `scripts/**/*.ts` đã được đưa vào `tsconfig.json`. |
| Tái sử dụng | `test/live/f06.live.test.ts` import `signIn`/`postgrest` từ `backend/scripts/smoke/lib/` thay cho bản cục bộ. |
| Smoke API thật | `cd backend; npm run smoke` (cần backend `npm run dev` đang chạy và `SMOKE_EMAIL`/`SMOKE_PASSWORD` trong `backend/.env`). 6 scenario: `health`, `auth`, `fridges-settings`, `ingredients`, `recipes-dataset`, `scans`. Không phá hủy dữ liệu — write duy nhất là `PATCH /settings` no-op gửi lại giá trị hiện tại. Lọc scenario bằng `npm run smoke -- --only=ingredients`. |
| Log | Console + `docs/evidence/q3-03/SMOKE_LOG.md` (email đã mask, không log token/anon key/mật khẩu; mỗi step có request id để đối chiếu log backend). |


## Feature checklist — F04 Hồ sơ cá nhân & Đăng xuất

Contract: [F04_PROFILE_LOGOUT.md](contracts/F04_PROFILE_LOGOUT.md). Bằng chứng: [docs/evidence/f04c/REPORT.md](evidence/f04c/REPORT.md).

| Loại | Lệnh | Phủ |
|---|---|---|
| Unit (JVM) | ./gradlew testDebugUnitTest --tests "com.fridgewise.app.feature.profile.*" | T1–T7, T9: signOut offline/500/401, validate tên, repo map lỗi, ViewModel Tài khoản/Sửa/Đổi mật khẩu, AvatarInitials |
| Screenshot (Roborazzi) | .\gradlew.bat :app:recordRoborazziDebug --tests "*F04ScreenshotTest*" | T10: 8 trạng thái UI |
| Live test (emulator, opt-in) | ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.feature.profile.ProfileLiveTest -Pandroid.testInstrumentationRunnerArguments.f04Email=<email> -Pandroid.testInstrumentationRunnerArguments.f04Password=<password> | L1–L7 trên Supabase thật: hồ sơ, đổi tên + restore, đổi mật khẩu round trip + restore, sai mật khẩu hiện tại, trùng mật khẩu, đăng xuất offline (EC-2), getProfile sau đăng xuất → Unauthorized |
| Smoke API thật | cd backend; npm run smoke -- --only=profile | P1–P5: đọc profiles của mình, RLS, PATCH 
ame round trip + restore, PATCH email bị từ chối 403/42501, PATCH uuid lạ 0 dòng |

- ProfileLiveTest dùng repository Supabase thật và tự đăng nhập; thiếu args 04Email/04Password thì skip (Assume). Mọi thay đổi (tên, mật khẩu) khôi phục trong inally.
- connectedDebugAndroidTest gỡ app sau khi chạy — chụp ảnh demo trước hoặc cài lại app sau.
## Feature checklist — F16 Chi tiết công thức & đối chiếu tủ

Contract: [F16_RECIPE_DETAIL.md](contracts/F16_RECIPE_DETAIL.md). Bằng chứng: [docs/evidence/f16/c/REPORT.md](evidence/f16/c/REPORT.md).

| Loại | Lệnh | Phủ |
|---|---|---|
| Unit (JVM) | .\gradlew.bat testDebugUnitTest --tests "com.fridgewise.app.feature.recipe.detail.*" | PantryBucketing, scaler, ViewModel, error mapping |
| Live test (emulator, opt-in) | .\gradlew.bat installDebug installDebugAndroidTest; adb shell am instrument -w -e f16Live true -e class com.fridgewise.app.feature.recipe.detail.RecipeDetailLiveTest com.fridgewise.app.test/androidx.test.runner.AndroidJUnitRunner | H1–H3 + E1–E6 + UI pantry trên Supabase thật (tủ tạm tạo/xóa trong finally) |
| Smoke API thật | cd backend; npm run smoke -- --only=recipe-detail | D1–D5: recipe detail rows, scale ×2 qua RPC, INVALID_SERVINGS, RECIPE_NOT_FOUND |

- RecipeDetailLiveTest cần thiết bị **đã đăng nhập** tài khoản test và backend `npm run dev` chạy ở host (createFridge qua Express `10.0.2.2:3000`); thiếu arg `f16Live` thì skip (Assume).
- **Không dùng `connectedDebugAndroidTest`** cho test này: task đó gỡ app và mất session đăng nhập. Dùng `installDebug` + `am instrument` như lệnh trên, hoặc đăng nhập lại sau khi gỡ.
- `connectedDebugAndroidTest` variant: `.\gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=…RecipeDetailLiveTest -Pandroid.testInstrumentationRunnerArguments.f16Live=true` chỉ chạy được nếu app tự đăng nhập lại — hiện không, nên ưu tiên `am instrument`.
- Các testTag trong row nguyên liệu nằm trong unmerged semantics tree (`useUnmergedTree = true`).
