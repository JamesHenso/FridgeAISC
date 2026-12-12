# FW-PL-04 — Bằng chứng (design system & navigation)

- **Ngày:** 2026-11-20 · **Thiết bị:** Android Emulator `Medium_Phone_API_37.0`

| # | Nội dung | Nguồn ảnh | Ảnh |
|---|---|---|---|
| 1 | Root ở trạng thái chưa đăng nhập → graph auth, màn Đăng nhập | App debug chạy thật | [01](01-auth-sign-in.png) |
| 2 | Đăng nhập → Đăng ký qua `AuthNavHost`, wordmark 2 màu, hết padding đôi; Back quay về Đăng nhập | App debug chạy thật | [02](02-auth-sign-up-wordmark.png) |
| 3 | `MainScaffold`: top bar wordmark + Đăng xuất, `FridgeWiseBottomBar` 5 tab (tab Công thức đang chọn) | Composable thật render trên emulator, **dữ liệu mẫu** | [03](03-main-recipes-tab.png) |
| 4 | Tab chưa có feature → "Sắp ra mắt" (`FridgeWiseEmptyState`), dark theme | Composable thật render trên emulator, **dữ liệu mẫu** | [04](04-main-report-coming-soon-dark.png) |

## Test tự động

| Lệnh | Kết quả |
|---|---|
| `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` | ✅ PASS (unit 46/46) |
| `./gradlew connectedDebugAndroidTest` | ✅ 15/15 (9 mới: `DesignSystemComponentsTest` ×5, `AppNavigationTest` ×4) |

## Chưa kiểm chứng

- **Chưa đăng nhập bằng tài khoản thật đã xác nhận email** để chụp graph main chạy thật. Ảnh 3–4 render từ chính composable của app với dữ liệu mẫu, không phải từ phiên Supabase.
- **Cần hỏi nhóm:** chưa rõ nhóm đã có email / tài khoản test chung chưa (Supabase có 1 tài khoản đã xác nhận trông giống tài khoản test nhưng chưa ghi ai quản lý). Nếu có → nhờ gửi riêng. Nếu chưa → nhóm trưởng quyết: **(A) một email test chung** cho cả nhóm, hay **(B) mỗi người tự dùng email của mình** (phải là thành viên org Supabase).
