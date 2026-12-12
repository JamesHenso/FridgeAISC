# Nhật ký xác minh FW-F21-B/C

Các dòng dưới đây được trích từ những lệnh đã chạy ngày 01/12/2026. Không lưu khóa, JWT hoặc thông tin tài khoản.

## Android

```text
gradlew.bat spotlessCheck testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug --offline --console=plain
> Task :app:lintDebug
> Task :app:testDebugUnitTest
BUILD SUCCESSFUL in 20s
```

XML của Gradle ghi 352 ca hồi quy và 11 ca riêng cho F21, 0 thất bại, 0 lỗi, 0 bỏ qua.

Trên RMX3370 (Android 13), ADB cài thành công cả APK debug và APK instrumentation. AndroidJUnitRunner ghi kết quả lượt chạy gộp:

```text
com.fridgewise.app.feature.ingredient.IngredientCatalogScreenTest:......
com.fridgewise.app.feature.inventory.InventoryScreenTest:...
com.fridgewise.app.RecipeDetailScreenTest:......
Tests run: 28,  Failures: 1
```

Ca thất bại trong lượt chạy gộp là `AppNavigationTest#mainGraph_startsOnRecipes_switchesTabs_andRestoresRecipes`. Khi chạy riêng bằng AndroidJUnitRunner, kết quả là `OK (1 test)`. ADB sau đó báo `Status: ok`, `LaunchState: COLD` và `Activity: com.fridgewise.app/.MainActivity`.

## Backend và Supabase

```text
npm.cmd run typecheck
> tsc -p tsconfig.json --noEmit

npm.cmd test
Test Files  9 passed | 1 skipped (10)
Tests       52 passed | 11 skipped (63)
```

Truy vấn GET bằng khóa publishable, không có JWT người dùng, tới môi trường Supabase cấu hình trong app:

```text
catalog HTTP 401
aliases HTTP 401
units   HTTP 401
recipes HTTP 401
```

Phần truy vấn trên xác nhận từ chối truy cập không có phiên. Xem [báo cáo](REPORT.md) để biết các bước xác minh bằng tài khoản thử nghiệm đang chờ.

## Kiểm tra lại trên điện thoại qua USB

- ADB nhận RMX3370, Android 13. Trên bản đang cài, tab **Tủ lạnh** mở được màn **Thực phẩm → Danh mục nguyên liệu**. Màn danh mục hiển thị ô tìm theo tên hoặc tên gọi khác.
- Màn Thực phẩm báo không kết nối được máy chủ khi dùng cấu hình mặc định `10.0.2.2` dành cho máy ảo. Bản kiểm thử trên máy thật dùng `-PFRIDGEWISE_API_BASE_URL=http://127.0.0.1:31321/api/v1/` và `adb reverse tcp:31321 tcp:31321`.
- Backend Express dùng khóa Supabase công khai, lắng nghe trên loopback. Truy vấn `GET /api/v1/health` trả `success: true`.

AndroidJUnitRunner chạy smoke test chỉ đọc bằng phiên đã lưu của app và báo `OK (2 tests)`. Log của lượt chạy đầu:

```text
accessibleFridges=1 activeFridgeVerified=true
search=9 image=false units=3 relatedRecipes=30 moreRecipes=true empty=0 refresh=match
```

Màn danh mục trên điện thoại cũng hiển thị các kết quả Cà chua, Cà chua beef và Cà chua bi khi nhập `ca chua`. Thiết bị chuyển sang màn hình cuộc gọi trước khi lưu được ảnh chụp ở lượt thao tác này.

Lượt mở rộng có 2/3 ca đạt. Ca `loadsAnIngredientImageFromTheLiveCatalog` báo `Catalog has image values but no usable HTTPS URL in this sample`. Chạy riêng ca ảnh lần nữa vẫn tái hiện lỗi:

```text
nonNullImageUrls=1032 sample=10 https=0 http=0
imagePathPrefixes=/assets filenamesOnly=0
```

Mẫu dữ liệu dùng đường dẫn tương đối. Cần xác định nguồn phục vụ thư mục `/assets` hoặc cập nhật catalog sang URL HTTPS tải được trước khi chốt nghiệm thu ảnh.

### Chạy lại smoke test chỉ đọc

Chuẩn bị backend thử nghiệm và cấu hình URL USB như trên, cài APK debug và APK instrumentation. Dùng điện thoại đã đăng nhập FridgeWise, sau đó chạy:

```text
adb shell am instrument -w -e f21Live true -e class com.fridgewise.app.feature.ingredient.IngredientCatalogLiveTest com.fridgewise.app.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s F21LiveSmoke:I "*:S"
```

## Kiểm thử lại ngày 02/12/2026

ADB nhận RMX3370 (Android 13). Đã chạy lại backend thử nghiệm qua cổng USB 31321 và cài APK instrumentation. Gradle báo `BUILD SUCCESSFUL` cho `assembleDebug`, `assembleDebugAndroidTest`, `spotlessCheck` và `testDebugUnitTest`. XML ghi 363/363 ca đạt. `npm.cmd run typecheck` cũng đạt.

```text
Tests run: 3, Failures: 1
accessibleFridges=1 activeFridgeVerified=true
nonNullImageUrls=1032 sample=10 https=0 http=0
imagePathPrefixes=/assets filenamesOnly=0
search=9 selectedImage=false units=3 relatedRecipes=30 moreRecipes=true empty=0 refresh=match
```

Ca smoke duy nhất thất bại là tải ảnh khi dữ liệu thực không có URL HTTPS dùng được trong mẫu. Chạy riêng `IngredientCatalogScreenTest` trên điện thoại trả `OK (6 tests)`, gồm chọn nguyên liệu, hành động thêm vào tủ hoặc xem công thức, đang tải, rỗng, thử lại và đăng nhập lại. Lượt thao tác trực tiếp mở được FridgeWise, nhưng ứng dụng rời màn hình trước khi xác nhận được biểu mẫu thêm thực phẩm. Người dùng xác nhận chưa có tủ thử nghiệm nên không ghi lô vào Supabase.

## Ảnh chụp trên điện thoại

Lượt chụp bổ sung ngày 02/12/2026 trên RMX3370, Android 13, với phiên Supabase đã đăng nhập:

1. [Danh mục nguyên liệu](screenshots/2026-12-02-01-catalog.png).
2. [Kết quả tìm `ca chua`](screenshots/2026-12-02-02-search.png).
3. [Chi tiết Cà chua](screenshots/2026-12-02-03-detail.png), có đơn vị `g · gr · kg` và biểu tượng thay thế cho ảnh nguyên liệu.
4. [Công thức liên quan đến Cà chua](screenshots/2026-12-02-04-related-recipes.png).

Lượt này cũng mở thành công biểu mẫu đã điền Cà chua. Ảnh biểu mẫu nằm trong `app/build/reports/f21-live/2026-12-02-05-add-form.png` trên máy cục bộ vì có tên tủ cá nhân. Thiết bị chuyển màn hình trước khi hoàn tất ca nhập số lượng không hợp lệ bằng tay. Không có thao tác lưu lô thử vào tủ.

### Ảnh từ ca Compose dùng dữ liệu mô phỏng

Chạy `IngredientCatalogScreenTest` trên cùng điện thoại với tùy chọn `captureF21Evidence`. AndroidJUnitRunner báo `OK (6 tests)`.

- [Đang tải](screenshots/compose-loading.png).
- [Không tìm thấy nguyên liệu](screenshots/compose-empty.png).
- [Lỗi kết nối và nút Thử lại](screenshots/compose-error-retry.png).
- [Hết phiên và nút Đăng nhập lại](screenshots/compose-session-expired.png).

Chạy lại sau khi cài APK instrumentation:

```text
adb shell am instrument -w -e captureF21Evidence true -e class com.fridgewise.app.feature.ingredient.IngredientCatalogScreenTest com.fridgewise.app.test/androidx.test.runner.AndroidJUnitRunner
```

Các ảnh được ghi vào `files/f21-ui-evidence/` trong vùng lưu trữ của APK debug. Có thể xuất bằng `adb exec-out run-as com.fridgewise.app cat files/f21-ui-evidence/<tên ảnh>` vào tệp PNG bằng chuyển hướng nhị phân.

## Ảnh sau khi sửa và kiểm thử lưu trên tủ QA

Trên RMX3370, Android 13, APK mới tải thành công ảnh minh họa Cà chua từ tài nguyên WebP của ứng dụng với bản ghi Supabase có mã cũ `/assets/rau.webp`. Đối chiếu catalog cho thấy 23 mã ảnh cũ. Android dùng ảnh nhóm hoặc biểu tượng sẵn có cho các mã này và vẫn hỗ trợ URL HTTPS.

1. [Chi tiết nguyên liệu và ảnh Cà chua sau khi sửa](screenshots/fix-01-ingredient-artwork.png).
2. [Biểu mẫu thêm Cà chua vào tủ QA](screenshots/fix-02-add-form.png).
3. [Thông báo chặn số lượng 0](screenshots/fix-03-invalid-quantity.png).
4. [Lô Cà chua 1 g xuất hiện trong kho ngay sau khi lưu](screenshots/fix-04-saved-lot.png).
5. [Cùng lô vẫn có sau làm mới và tạo lại Activity](screenshots/fix-05-reopened-lot.png).

Kiểm thử đọc lại Supabase xác nhận đúng `ingredient_id`, số lượng 1 g và một sự kiện `PURCHASE`. Ca kiểm thử trả lại tủ ban đầu, xóa tủ QA tạm cùng lô thử và xác nhận tủ QA biến khỏi danh sách. Phiên đăng nhập đã lưu được dùng xuyên suốt.

```text
BUILD SUCCESSFUL
Android unit tests: 364 passed, 0 failures
AndroidJUnitRunner: OK (10 tests)
```

10 ca trên thiết bị gồm 3 ca đọc dữ liệu thật, 1 ca ghi qua UI vào tủ QA và 6 ca Compose. Backend typecheck đạt. `IngredientCatalogWriteLiveTest` cần thêm tùy chọn `-e f21LiveWrite true` và backend USB đang chạy để thực hiện ca ghi có dọn dữ liệu.
