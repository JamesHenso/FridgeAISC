# FW-F21-B/C — Báo cáo triển khai và kiểm thử danh mục nguyên liệu

- **Người phụ trách** Võ Ngọc Cường (24120275)
- **Tính năng** F21
- **Công việc** FW-F21-B (FW-W1) và FW-F21-C (FW-W2, phụ thuộc FW-F21-B)
- **Ngày kiểm thử** 01/12/2026 (Asia/Saigon)
- **Ngày kiểm thử lại trên điện thoại** 02/12/2026 (Asia/Saigon)
- **Nhánh** `feature/FW-F21-C-ingredient-catalog-integration-testing`, từ `fcfc64b`
- **Trạng thái** Bản sửa đạt 4/4 ca smoke test với dữ liệu thật và 6/6 ca Compose trên điện thoại. PR chờ duyệt.

## Phạm vi đã triển khai

- Từ tab **Thực phẩm**, mở danh mục, tìm theo tên chuẩn hóa hoặc bí danh đã duyệt và tải thêm kết quả.
- Mở chi tiết nguyên liệu để xem ảnh, nhóm và đơn vị gợi ý. Ảnh lỗi hoặc thiếu có biểu tượng thay thế.
- Mở biểu mẫu thêm thực phẩm đã điền nguyên liệu. Lưu vào tủ đang chọn qua `add_manual_food`, dùng lại khóa idempotency khi gửi lại cùng biểu mẫu.
- Mở danh sách công thức lọc theo UUID nguyên liệu và đi tới màn hình chi tiết công thức hiện có.
- Xử lý đang tải, kết quả rỗng, thử lại, hết phiên, thiếu quyền ghi và số lượng không hợp lệ.
- Hợp đồng cập nhật tại [F21_INGREDIENT_CATALOG.md](../../contracts/F21_INGREDIENT_CATALOG.md) và [API_CONTRACTS.md](../../API_CONTRACTS.md).

## Kết quả thực tế

| Hạng mục | Kết quả |
|---|---|
| Luồng thành công | **Đạt trong kiểm thử tự động.** SDK gửi truy vấn đúng cấu trúc và ánh xạ kết quả. Compose chuyển ID của nguyên liệu đã chọn và phát đúng hai hành động thêm vào tủ hoặc xem công thức. ViewModel gửi đúng nguyên liệu, tủ, số lượng, đơn vị và vị trí vào RPC. |
| Ca lỗi và ca biên | **Đạt trong kiểm thử tự động.** Kiểm tra đang tải, kết quả rỗng, ảnh sai định dạng, hủy truy vấn cũ, mất mạng và thử lại đúng trang, hết phiên, quyền VIEWER, số lượng không hợp lệ và khóa idempotency khi gửi lại. |
| Build và hồi quy Android | **Đạt.** `spotlessApply`, `lintDebug`, `testDebugUnitTest`, `assembleDebug` và `assembleDebugAndroidTest` chạy thành công. 364/364 ca đơn vị đạt, gồm 12 ca F21 và 352 ca có sẵn. |
| Compose trên RMX3370, Android 13 | **6/6 ca F21 đạt.** Lượt chạy gộp F21, AppNavigation, Inventory và RecipeDetail đạt 27/28. Ca `mainGraph_startsOnRecipes_switchesTabs_andRestoresRecipes` báo không tìm thấy cây Compose ở lần đầu và đạt khi chạy riêng (1/1). |
| Backend | **Đạt.** TypeScript kiểm tra kiểu thành công. Vitest đạt 52 ca, bỏ qua 11 ca live F06 theo cấu hình. Prettier kiểm tra `openapi.yaml` thành công. |
| Supabase thật, chưa đăng nhập | **Đạt cho kiểm tra quyền đọc.** Bốn truy vấn chỉ đọc tới môi trường cấu hình trong app trả HTTP 401, gồm danh mục, tìm theo bí danh, đơn vị và công thức. |
| Supabase thật, đã đăng nhập | **Đạt cho phần đọc.** Trên RMX3370, Android 13, màn tìm kiếm hiển thị kết quả `Cà chua`, `Cà chua beef` và `Cà chua bi` khi nhập `ca chua`. Smoke test đọc 9 kết quả, 3 đơn vị của Cà chua và 30 công thức trong trang đầu. Chuỗi không khớp trả 0 kết quả. Tìm lại với `Cà chua` cho cùng kết quả. Backend xác nhận tủ đang chọn hợp lệ. |
| Ảnh nguyên liệu từ Supabase thật | **Đạt với dữ liệu đã kiểm tra.** Bản ghi Cà chua trả `/assets/rau.webp`. Android nhận diện mã cũ và hiển thị WebP minh họa Cà chua có sẵn trong APK. Coil đọc ảnh thành công trên thiết bị. |
| Mở biểu mẫu thêm thực phẩm | **Đạt trên điện thoại.** Chọn Cà chua rồi bấm **Thêm vào tủ lạnh** mở đúng nguyên liệu, với trường số lượng, đơn vị, vị trí bảo quản và nút lưu. |
| Lưu và đọc lại lô trên tủ thật | **Đạt.** Tủ QA tạm nhận đúng một lô Cà chua 1 g và một sự kiện `PURCHASE`. Ứng dụng chặn số lượng 0. Lô vẫn hiển thị sau làm mới và tạo lại Activity với phiên đã lưu. Khôi phục tủ đang chọn rồi dọn tủ QA cùng lô thử. |
| Duyệt PR | **Đang chờ.** Cần người duyệt độc lập. |

## Bằng chứng và cách chạy lại

- [Trích kết quả build, Compose và truy vấn Supabase](VERIFICATION.md).
- [Kiểm thử repository](../../../app/src/test/kotlin/com/fridgewise/app/feature/ingredient/SupabaseIngredientRepositoryTest.kt) và [kiểm thử ViewModel](../../../app/src/test/kotlin/com/fridgewise/app/feature/ingredient/IngredientViewModelsTest.kt).
- [Kiểm thử Compose](../../../app/src/androidTest/kotlin/com/fridgewise/app/feature/ingredient/IngredientCatalogScreenTest.kt).
- [Smoke test chỉ đọc trên điện thoại](../../../app/src/androidTest/kotlin/com/fridgewise/app/feature/ingredient/IngredientCatalogLiveTest.kt).
- [Smoke test lưu trên tủ QA](../../../app/src/androidTest/kotlin/com/fridgewise/app/feature/ingredient/IngredientCatalogWriteLiveTest.kt) và [ảnh sau khi sửa](VERIFICATION.md#ảnh-sau-khi-sửa-và-kiểm-thử-lưu-trên-tủ-qa).
- Báo cáo và APK cục bộ sau khi chạy Gradle nằm trong `app/build/test-results/testDebugUnitTest/`, `app/build/reports/lint-results-debug.html` và `app/build/outputs/apk/`.
- [Ảnh chụp trên điện thoại](VERIFICATION.md#ảnh-chụp-trên-điện-thoại) ghi lại dữ liệu thật và các ca giao diện. Các bước còn lại trên tủ thử nghiệm nằm trong [hợp đồng F21](../../contracts/F21_INGREDIENT_CATALOG.md#kiểm-thử-và-checklist).

## Checklist bàn giao

- [x] Có ít nhất một ca kiểm thử luồng thành công.
- [x] Có ít nhất hai ca kiểm thử lỗi hoặc ca biên.
- [x] Build Android thành công.
- [x] Kiểm tra kiểu backend thành công.
- [x] Hoàn tất smoke test Android đọc và ghi với dữ liệu thật, gồm xem lại lô sau làm mới và tạo lại Activity.
- [ ] Xác minh riêng đăng xuất rồi đăng nhập lại bằng thông tin tài khoản thử nghiệm.
- [x] Không thêm thông tin bí mật hoặc khóa `service_role` vào mã nguồn và bằng chứng.
- [x] Cập nhật hợp đồng API và checklist.
- [x] Đính kèm kết quả build, kiểm thử tự động và kiểm tra quyền đọc trên Supabase thật.
- [x] Xác minh hiển thị ảnh minh họa nguyên liệu cho dữ liệu cũ `/assets`.
- [x] Đính kèm ảnh màn hình và nhật ký của luồng đọc Android đã đăng nhập.
- [ ] PR đã được duyệt.

## Kiểm thử lại ngày 02/12/2026

Lượt đầu có 2/3 ca smoke đạt và tái hiện lỗi ảnh. Sau khi sửa ảnh và chuẩn bị tủ QA, AndroidJUnitRunner báo `OK (10 tests)` trên RMX3370 (Android 13), gồm 4 ca smoke và 6 ca Compose. Xem [ảnh và nhật ký lần cuối](VERIFICATION.md#ảnh-sau-khi-sửa-và-kiểm-thử-lưu-trên-tủ-qa).
