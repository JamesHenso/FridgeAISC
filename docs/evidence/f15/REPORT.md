# F15 Recipe Search — Verification Report

Ngày cập nhật gần nhất: 2026-11-29 (Asia/Saigon)

## FW-F15-C — Xác minh bản sửa backfill và lỗi phiên

- **PASS — Android và backend.** Build APK debug và APK instrumentation thành công.
  `testDebugUnitTest` pass 202/202, `lintDebug`, `spotlessCheck` và `npm.cmd run typecheck` pass.
- **PASS — Xử lý từ chối truy cập trong kiểm thử tự động.** Unit test xác nhận lỗi ở trang đầu
  và trang tải thêm đều yêu cầu đăng nhập lại. `RecipeScreenTest` chạy 11/11 trên RMX3370 (Android 13).
  Ca mới xác nhận thông báo, nút **Đăng nhập lại** và callback tương ứng khi mô phỏng lỗi truy cập.
- **PASS — API Supabase từ chối truy cập công khai.** GET chỉ đọc tới `recipes` trên project
  cấu hình trong app, dùng publishable key và không có phiên người dùng, trả HTTP 401
  với mã PostgREST `42501`.
- **PASS — Migration trên PostgreSQL local.** PostgreSQL 17.12 chạy
  [`verify_f15_recipe_search.sql`](../../../supabase/tests/verify_f15_recipe_search.sql) thành công.
  Migration `20261129000001` sửa đúng dòng fixture có `search_text` chỉ chứa tên, giữ nguyên dòng
  đã đúng, cập nhật khi tên hoặc cách nấu thay đổi, chuẩn hóa lại khi import truyền `search_text` và
  cho phép tìm theo cách nấu bằng role `authenticated`. Script đã rollback các thay đổi.
- **Cần xác minh trên Supabase đích.** Owner cần kiểm tra lịch sử `20261119000005`, triển khai
  `20261129000001` qua quy trình migration dự án rồi đối chiếu `mismatches = 0` theo
  [hướng dẫn](../../../supabase/README.md). Số liệu 0/218 bên dưới là lần audit trước khi có migration sửa.
- **Cần smoke test phiên hết hạn thật và review PR.** Kiểm thử tự động mô phỏng phản hồi từ chối truy cập.
  Smoke test trên môi trường đích cần dùng phiên test đã hết hạn hoặc bị thu hồi để xác nhận nút
  **Đăng nhập lại** mở Auth Gate và tài khoản đăng nhập lại tải được catalog.

### Checklist bàn giao FW-F15-C

- [x] Happy path tìm theo tên và cách nấu, kết hợp điều kiện lọc trên catalog thật.
- [x] Ca biên empty state, lỗi phân trang và retry, từ chối truy cập.
- [x] Kết quả kiểm thử Android và TypeScript, log số món từ Supabase và ảnh smoke test local.
- [x] Cập nhật [hợp đồng API](../../API_CONTRACTS.md#f15--recipe-search-fw-f15-b-trong-proposal-fw-f15-a-trong-lịch-sử-repo)
  và [hướng dẫn migration](../../../supabase/README.md).
- [x] APK dùng publishable key từ cấu hình runtime. Không thêm credentials hay service-role key vào repo.
- [ ] Review độc lập trên PR vào `develop` và kiểm tra `verify-android` của PR.

### Ảnh smoke test trên RMX3370

Các ảnh dưới đây lấy từ lần chạy trên thiết bị thật với catalog Supabase. Ảnh chỉ giữ vùng
giao diện liên quan đến test để loại bỏ thông báo cá nhân của thiết bị.

- [Tìm theo tên](smoke-search-name.png) · `banh it tran` trả về một món, Bánh ít trần.
- [Tìm theo cách nấu](smoke-search-method.png) · `hap/tiem` trả về 20 món, có Bánh ít trần.
- [Kết hợp bộ lọc](smoke-filter.png) · `hap/tiem` cùng bộ lọc Chiên trả về 0 món.
- [Empty state](smoke-empty.png) · Từ khóa không khớp hiển thị nút Xóa bộ lọc.
- [Mất mạng](smoke-offline.png) · Hiển thị lỗi kết nối và nút Thử lại.

## FW-F15-B / FW-F15-C — Kiểm chứng sau bản sửa 2026-11-29

Proposal ghi task triển khai là FW-F15-B. PR #15 và báo cáo ban đầu trong repo dùng mã FW-F15-A.

- **PASS — Tìm theo cách nấu.** Smoke test trên RMX3370 (Android 13) với Supabase thật.
  Trước bản sửa, `hap/tiem` trả 0 món và API cho thấy `search_text` của `Bánh ít trần` chỉ chứa tên.
  APK mới trả 20 món, gồm `Bánh ít trần`. Truy vấn kết hợp text search và các giá trị method khớp
  trong cùng một điều kiện PostgREST để giữ exact count và phân trang nhất quán.
- **PASS — Tìm theo tên và empty state.** `banh it tran` trả đúng một món và từ khóa không khớp
  vẫn hiển thị empty state. Ảnh mới nằm trong `app/build/reports/f15-live/`
  (`10-method-search-fixed.png`, `11-name-search-fixed.png`, `12-empty-after-fix.png`).
- **PASS — Kết hợp search với filter.** `hap/tiem` kết hợp bộ lọc `Chiên` trả 0 món
  (`13-combined-filter.png`).
- **PASS — Build, unit test, Spotless và backend typecheck.**
  `gradlew.bat testDebugUnitTest assembleDebug spotlessCheck --console=plain` chạy 201 unit tests
  với 0 lỗi. `npm.cmd run typecheck` tại `backend/` thành công.
- **PASS — Compose instrumentation.** `RecipeScreenTest` chạy 10/10 trên RMX3370 (Android 13).
  Kết quả nằm trong `app/build/reports/androidTests/connected/debug/`.
- **PASS — Mất mạng và retry.** Trên RMX3370 khi Wi-Fi và dữ liệu di động đều tắt, query
  `banh it tran` hiện thông báo lỗi mạng và nút `Thử lại`. Bật lại Wi-Fi rồi bấm nút,
  app giữ nguyên query và trả đúng một món `Bánh ít trần`.
  Ảnh local: `14-offline-error.png`, `15-offline-retry-success.png`.
- **PASS — Khôi phục phiên và đăng xuất/đăng nhập lại.** Cold restart giữ phiên và tải
  218 món. Sau khi logout, app về màn hình đăng nhập. Đăng nhập lại tải 218 món
  và xóa query của phiên trước. Ảnh local: `16-relogin-catalog-reset.png`.
- **PARTIAL — Quyền truy cập.** Audit trước bản sửa xác nhận API trả HTTP 401
  khi thiếu phiên. UI khi phiên hết hạn chưa được chạy smoke test riêng.
- **FAIL — Dữ liệu backfill trên Supabase.** Đối chiếu PostgREST chỉ đọc đủ 218/218 dòng
  qua ba trang. Có 0 dòng khớp giá trị chuẩn hóa từ `name + method`, 217 dòng khớp chỉ
  `name` và 1 dòng khác. Điều kiện tìm theo method trong APK bù cho catalog hiện tại.
- **NOT VERIFIED — Lịch sử migration.** Tài khoản test chỉ có quyền đọc catalog.
  Owner cần đối chiếu version `20261119000005` với lịch sử migration của đúng môi trường.
  Nếu version đã được ghi nhận, kiểm tra trigger và nguồn import catalog trước khi quyết định
  cách backfill. Bộ kiểm tra SQL có assertion cho `Bánh ít trần`, chưa chạy vì thiếu
  PostgreSQL local.
- **PARTIAL — Review.** Đã rà diff tại workspace và chạy `git diff --check`.
  Chờ review độc lập trên PR.

Contract runtime được cập nhật tại [API_CONTRACTS.md](../../API_CONTRACTS.md).

## Báo cáo ban đầu ngày 2026-11-21

## Phạm vi implementation

- Auth Gate dùng Supabase email/password và khôi phục session hợp lệ; thiếu URL/key được hiển thị thành lỗi cấu hình có kiểm soát, không làm app crash.
- Recipe Search đọc Supabase PostgREST qua `ViewModel → Use Case → Repository → RemoteDataSource` và không dùng mock runtime.
- Tìm kiếm chuẩn hóa tiếng Việt không dấu, gồm `đ/Đ → d`, đồng thời escape `%`, `_`, `\` trước truy vấn ILIKE.
- Filter gồm đúng 11 giá trị `method` đang được database hỗ trợ và tùy chọn `Tất cả` không gửi filter.
- Pagination dùng thứ tự ổn định `name ASC, id ASC`; pagination error giữ danh sách cũ và chỉ retry khi người dùng bấm nút footer.
- Query/filter/request được cô lập theo auth session; logout hủy job, xóa query/filter/list/pagination của phiên trước.

## Automated evidence

- `spotlessCheck`: PASS (2026-11-21).
- `lintDebug`: PASS (2026-11-21).
- `testDebugUnitTest`: PASS — 26 tests, 0 failures (2026-11-21).
- `assembleDebug`: PASS (2026-11-21).
- `assembleDebugAndroidTest`: PASS (2026-11-21).
- `connectedDebugAndroidTest`: PASS — 7 tests, 0 failures trên Pixel 8 AVD, API 37 / Android 17 (2026-11-21).
- Cold-start smoke check: PASS — `MainActivity` khởi động thành công và hiển thị Auth Gate, không crash (2026-11-21).

## Evidence ảnh

- Có sẵn: [Auth Gate](auth-gate.png).
- Có sẵn: Recipe Search happy-path với tài khoản đã đăng nhập, filter method và danh sách công thức từ Supabase.

  ![Recipe Search với dữ liệu Supabase](search.png)

- Còn thiếu ảnh riêng cho empty state, error state và pagination error + retry. Các ảnh này phải được chụp từ build trên emulator/device; không dùng ảnh dựng/mock.

## Manual verification còn cần thực hiện

1. Đăng nhập bằng tài khoản Supabase đã xác nhận và kiểm tra restore session sau khi mở lại app.
2. Tìm `Đậu`, `đậu`, `ĐỎ`, `Cá kho` và xác nhận kết quả không dấu tương ứng.
3. Chọn lần lượt 11 filter và đối chiếu `method` của kết quả.
4. Cuộn qua nhiều trang có recipe trùng tên để xác nhận không mất/lặp item.
5. Mô phỏng lỗi trang tiếp theo: danh sách cũ phải còn nguyên, không tự gọi lại, nút `Thử tải thêm` phải retry đúng trang.
6. Logout rồi login bằng tài khoản khác: query, filter và kết quả phiên cũ phải được xóa.
7. Chạy APK riêng không có `SUPABASE_URL`/`SUPABASE_PUBLISHABLE_KEY`: app phải hiển thị lỗi cấu hình, không crash. Nhánh này đã có unit test cho provider thiếu cấu hình, nhưng chưa có build variant instrumentation chuyên biệt cho ca này.

## Giới hạn bằng chứng

Không thay đổi migration, schema, trigger, RLS policy hoặc dữ liệu Supabase trong lần sửa review này. Ảnh happy-path xác nhận Recipe Search đã hiển thị dữ liệu Supabase; các edge case live ở danh sách manual verification chưa được tuyên bố PASS khi chưa có bằng chứng tương ứng.
