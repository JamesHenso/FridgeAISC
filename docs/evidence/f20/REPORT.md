# FW-F20-B — Bằng chứng (Danh mục món ăn)

- **Ngày:** 2026-11-20 · **Thiết bị:** Android Emulator `Medium_Phone_API_37.0`
- **Supabase:** project FridgeWise (production), chỉ đọc bằng `SELECT`.

## 1. Dữ liệu thật khớp contract (SQL Editor, chỉ đọc)

Gom `btrim(category)` trên `public.recipes` — đúng logic của `GetRecipeCategoriesUseCase`:

| Danh mục | Số món | | Danh mục | Số món |
|---|---:|---|---|---:|
| Thịt gà | 26 | | Tôm | 20 |
| Cá | 22 | | Nấm | 14 |
| Thịt heo | 22 | | Ốc | 14 |
| Mực/Bạch tuộc | 21 | | Cà chua | 13 |
| Thịt bò | 21 | | Củ quả | 13 |
| Thịt vịt | 21 | | Các loại rau | 11 |

Tổng 218 món / 12 danh mục / 11 cách nấu — khớp `docs/contracts/F20_RECIPE_CATEGORIES.md` §2.

## 2. Ảnh

| # | Nội dung | Nguồn | Ảnh |
|---|---|---|---|
| 1 | Lưới danh mục với **ảnh thật** (`recipes.image_url`, tải bằng Coil trên emulator); Tôm/Nấm minh họa placeholder khi không có ảnh (E5) | `RecipeCategoriesScreen` thật, số liệu từ mục 1 | [01](01-categories-grid-real-images.png) |
| 2 | Món theo danh mục: chip method kèm số món, chip đang chọn, lỗi tải trang sau + Thử lại (E4) | `CategoryRecipesScreen` thật, **dữ liệu mẫu** | [02](02-category-recipes-chips.png) |
| 3 | Lỗi tải danh mục + Thử lại (E2) | `FridgeWiseErrorState` qua `RecipeCategoriesScreen` | [03](03-categories-error.png) |

Ảnh món ăn thuộc nguồn crawl monngonmoingay.com; chỉ dùng làm minh chứng trong repo private, không đưa vào `res/`.

## 3. Test tự động

| Lệnh | Kết quả |
|---|---|
| `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` | ✅ PASS — unit **69/69** (23 mới: C1–C7, VM1–VM5, L1–L7, R1–R3, E6) |
| `./gradlew connectedDebugAndroidTest` | ✅ **19/19** (4 mới: `RecipeCategoriesScreenTest`) |

## 4. Chưa kiểm chứng

- **Luồng end-to-end khi đã đăng nhập thật** (Android → PostgREST với JWT user → hiển thị 12 danh mục → lọc → phân trang → refresh/relogin). Lý do: mình chưa có tài khoản test đã xác nhận email; RLS chỉ cho `authenticated` đọc `recipes`. Logic truy vấn được kiểm bằng unit test + SQL ở mục 1, nhưng **chưa có ảnh chạy thật sau đăng nhập**.
- **Cần hỏi nhóm:** chưa rõ nhóm đã có email / tài khoản test chung chưa (Supabase có 1 tài khoản đã xác nhận trông giống tài khoản test nhưng chưa ghi ai quản lý). Nếu có → nhờ gửi riêng. Nếu chưa → nhóm trưởng quyết: **(A) một email test chung** cho cả nhóm, hay **(B) mỗi người tự dùng email của mình** (phải là thành viên org Supabase).

## 5. FW-F20-C — Test tích hợp & chạy thật sau redesign #32 (2026-11-28)

### 5.1. Luồng người dùng thực sự đi qua

Sau redesign Auth/Recipes (#32), danh mục là **hàng icon 3D ngay trong tab Công thức** (`RecipeRoute` + `RecipeViewModel.onCategorySelected`), lọc cách nấu qua bottom sheet. Hai màn riêng của F20-B (`RecipeCategoriesRoute`, `CategoryRecipesRoute`) vẫn được khai báo trong `FridgeWiseNavHost` nhưng **không còn chỗ nào điều hướng tới `RecipeCategoriesDestination`** — người dùng không mở được (xem §6).

### 5.2. Chạy thật với dữ liệu Supabase (đã đăng nhập tài khoản test của nhóm)

| # | Kịch bản | Kết quả | Ảnh |
|---|---|---|---|
| 4 | Tab Công thức, bật danh mục: "Tất cả" → **218 món ăn** (khớp §1) | ✅ | [f20c-04](f20c-04-real-all-218.png) |
| 5 | Chọn **Thịt gà** → "26 món Thịt gà" (khớp §1) | ✅ | [f20c-05](f20c-05-real-thit-ga-26.png) |
| 6 | Thêm lọc cách nấu **Chiên** → "3 món Thịt gà", chip "Cách nấu: Chiên ✕" | ✅ | [f20c-06](f20c-06-real-thit-ga-chien-3.png) |
| 7 | E8: Thịt gà + **Quay/Rôti** → "0 món Thịt gà", "Chưa có công thức phù hợp." + nút **Xóa bộ lọc** | ✅ | [f20c-07](f20c-07-real-empty-filter.png) |

### 5.3. Test tự động

| Lệnh | Kết quả |
|---|---|
| `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` | ✅ PASS |
| `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.RecipeCategoriesFlowTest` | ✅ **5/5** |
| `./gradlew connectedDebugAndroidTest` (toàn bộ, `Medium_Phone_API_37.0`) | ✅ **79/79** |

`RecipeCategoriesFlowTest` dùng `RecipeRoute` + `RecipeViewModel` + use case thật, chỉ thay Supabase bằng repository trong bộ nhớ:

| Test | Loại | Contract |
|---|---|---|
| `happyPath_selectCategory_thenCombineWithMethodFilter` | Happy path | §4.1 bước 3–5 |
| `edge_e6_e7_categoryWithSlashAndPaddedValue_reachesRepositoryTrimmed` | Edge | E6, E7 |
| `edge_e8_methodWithNoRecipesInCategory_showsEmptyAndClearFiltersRestoresAll` | Edge | E8 |
| `negative_e2_categoryFacetsFail_barFallsBackToAllAndRecipesStillLoad` | Negative | E2 (thanh danh mục lùi về "Tất cả", danh sách món vẫn tải) |
| `edge_selectAll_afterCategory_resetsCategoryButKeepsMethod` | Edge | Bỏ danh mục giữ nguyên cách nấu |

## 6. Phát hiện cần nhóm xử lý

1. **Màn riêng F20-B không còn đường vào.** `RecipeCategoriesRoute`/`CategoryRecipesRoute` và `RecipeCategoriesViewModel`/`CategoryRecipesViewModel` chỉ còn được test, không được điều hướng tới. Cần chốt: xóa phần code thừa hay gắn lại vào UI (ví dụ màn "Xem tất cả danh mục").
2. **Sheet lọc cách nấu luôn hiện đủ 11 cách nấu**, kể cả khi danh mục đang chọn không có món nào với cách nấu đó (vd. Thịt gà + Quay/Rôti → 0 món). Contract D5 yêu cầu chỉ hiện cách nấu có trong danh mục, kèm số món; dữ liệu này đã có sẵn trong `RecipeCategory.methods`.
