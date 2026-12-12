# FW-F18-B — Evidence

## Kiểm thử đã chạy

| Kiểm tra | Kết quả | Phạm vi |
|---|---|---|
| Android build và Lint | PASS | `assembleDebug`, `assembleDebugAndroidTest`, `lintDebug`, `spotlessCheck` |
| JVM Android | PASS, 287/287 | Có test ViewModel dùng fake, repository validation, kiểm thử HTTP bằng MockEngine và hồi quy recipe |
| Backend TypeScript | PASS | `npm.cmd run typecheck` |
| PostgreSQL 17 local | PASS | Chạy compatibility SQL, toàn bộ migrations và `f18_favorites.sql` trong container tạm. Hai role session A/B, quyền own-row, trùng lặp, xóa lặp, FK, cascade và anon. Fixture kết thúc bằng `ROLLBACK`. |
| Android smoke dữ liệu thật | PASS, một tài khoản | RMX3370, Android 13. Thích từ List, làm mới Favorites, mở Detail, bỏ thích từ Favorites và đối chiếu List/Detail sau cold start. Thích rồi bỏ thích từ Detail cũng cập nhật List ngay khi quay lại. |
| Compose instrumentation | PASS, 18/18 | `FavoritesScreenTest`, `RecipeScreenTest` và `RecipeDetailScreenTest` qua AndroidJUnitRunner trên RMX3370. |
| Hai tài khoản Supabase live | NOT VERIFIED | Thử nghiệm PostgreSQL local kiểm tra hai claim độc lập. Cần thêm tài khoản test để xác minh việc chuyển tài khoản trên Android. |
| Review PR | PENDING REVIEW | Chờ reviewer độc lập |

## Ảnh smoke trên RMX3370

1. Bánh ít trần xuất hiện trong Favorites sau khi thích từ List và bấm làm mới. [Tab Yêu thích](01-favorites-after-refresh.png).
2. Mở công thức và xác nhận tim đỏ ở Detail. [Detail đã thích](02-detail-confirmed.png).
3. Bỏ thích ở Favorites. UI Automator xác nhận thẻ món biến mất. [Favorites sau bỏ thích](03-favorites-after-removal.png).
4. Cold start với phiên được khôi phục. List và Detail đều có nhãn “Lưu món yêu thích” cho đúng công thức. [Detail sau cold start](04-detail-after-restart.png).

Đăng xuất và đăng nhập lại tài khoản test A trên RMX3370: PASS. Trước khi đăng xuất, Favorites có “Bí đỏ hấp hải sản”. Sau khi đăng xuất, màn đăng nhập xuất hiện và Favorites biến mất. Sau khi đăng nhập lại, đã đối chiếu đúng tài khoản A và thấy công thức trong Favorites. Tiếp theo là smoke với tài khoản test B.

## Xác minh bản sửa review PR #49

Ngày 2026-12-01. Các dòng kiểm thử và ảnh phía trên thuộc bản triển khai trước review.

| Review ID | Trước khi sửa | Thay đổi và nơi kiểm tra |
|---|---|---|
| 01 | `loadAll` lấy hết recipe rồi UI cắt danh sách | `FavoritesViewModel` tải từng trang và thử lại đúng cursor. Repository đọc riêng ID của phiên. `FavoritesViewModelTest` và `FavoritesPostgrestTest`. |
| 02 | `busy` khóa mọi nút tim | Danh sách, tập ID và mutation có trạng thái riêng. `pendingRecipeIds` chỉ khóa tim đang ghi. Response đọc cũ được hợp nhất hoặc tải lại trước khi áp dụng. `FavoritesViewModelTest`. |
| 03 | `FavoritesHost` gắn snackbar quanh mọi tab | Lỗi tải ở `FavoritesScreen`. Lỗi ghi dùng host hiện có của tab hoặc Detail và bị bỏ khi lifecycle của màn thao tác rời RESUMED. `FavoritesScreenTest`. |
| 04 | Tim bị ẩn khi chưa biết trạng thái | Tim giữ vị trí, cho biết đang xác định trạng thái hoặc cho thử lại truy vấn ID. `FavoritesScreenTest`. |
| 05 | Hai loại card đặt tim ở hai phía | Cùng dùng `FavoriteCardButton` ở góc trên phải. Badge cách nấu được dời sang trái của tim. |
| 06 | Root bọc cả `MainScaffold` | Chỉ cấp context cho List, Detail và Favorites. Diff `FridgeWiseNavHost.kt` so với F18-A giảm từ khoảng 220 xuống 50 dòng thêm/xóa. |
| 07 | Header dùng nút làm mới và spinner rời | `PullToRefreshBox` hỗ trợ danh sách có món và rỗng. Tổng lấy từ tập ID của phiên. `FavoritesScreenTest`. |
| 08 | `ON_RESUME` tải lại toàn bộ Favorites | Tập ID tải khi có phiên mới. Trang đầu tải khi mở tab. Kéo làm mới tải trang đầu và ID. Mất phản hồi ghi chỉ đọc lại recipe đang xử lý. |
| 09 | PR #49 hiển thị Checks = 0 | GitHub API xác nhận 0 check runs và base vẫn là F18-A. Android workflow nhận PR vào `develop` hoặc `main`, không có path filter. OpenAPI workflow có cả base filter và path filter, không chạy typecheck backend. PR #47 đã merge. |

Backend `npm.cmd run typecheck` và `npm.cmd test` PASS (42/42). PostgreSQL 17 local chạy compatibility schema, các migrations và fixture `f18_favorites.sql` PASS. Fixture kiểm tra cách ly hai danh tính SQL và kết thúc bằng `ROLLBACK`.

Android `assembleDebug`, `assembleDebugAndroidTest`, `lintDebug`, `spotlessCheck` và JVM PASS (288/288). Lượt đầu hết dung lượng khi chạy Lint. Xác minh lại PASS với thư mục tạm trên ổ D. `FavoritesScreenTest` PASS (4/4) trên Pixel_8 API 37 khi chạy riêng. Lần chạy gộp các bộ UI bị gián đoạn. Lần chạy nhóm trọng điểm sau đó dừng với `Process crashed`, Android exit-info ghi `LOW_MEMORY`. Log UI ở `app/build/reports/f18b-review-favorites-ui.txt` và `app/build/reports/f18b-review-navigation-targeted.txt`. Báo cáo JVM ở `app/build/reports/tests/testDebugUnitTest/index.html`, Lint ở `app/build/reports/lint-results-debug.html`.

Chạy riêng từng ca hồi quy trên Pixel_8 cho kết quả PASS 6/6: search, lỗi phân trang và lọc F15, callback Detail, điều hướng Detail giữ tab, Tủ lạnh và Tài khoản. Log: `app/build/reports/f18b-review-navigation-isolated.txt`. Tổng cộng 10 ca UI trọng điểm PASS. Bộ instrumentation đầy đủ chưa có kết quả tổng.

Đề xuất khi cập nhật PR: chuyển base #49 sang `develop` sau khi người có quyền xác nhận, trước khi push commit mới để sự kiện `synchronize` kích hoạt `verify-android`. Backend typecheck và test được xác minh local. Đợt sửa này chưa có smoke Supabase live với hai tài khoản, cũng chưa qua review lại.

### Smoke dữ liệu thật trên RMX3370 (Android 13)

Bản APK sau review được cài đè và mở thành công. Các ca dưới đây chạy trên một phiên Supabase đang đăng nhập.

| Ca kiểm tra | Kết quả quan sát | Ảnh |
|---|---|---|
| Tim trên card | Tim nằm góc trên phải trong lưới công thức và thẻ lớn của Favorites. | [Lưới công thức](review/01-recipe-grid.png) · [Thẻ lớn và tổng 25 món](review/02-favorites-count.png) |
| Trang sau | Cuộn hết trang đầu thấy **Xem thêm**. Bấm nút hiển thị **Bắp Bò Nhúng Mắm Ruốc** và **Bánh ít trần** ở trang sau. Mở Detail của món bắp bò thấy tim đỏ. | [Cuối trang đầu](review/03-load-more-page-one.png) · [Trang sau](review/04-second-page.png) · [Detail của món trang sau](review/05-page-two-recipe-detail.png) |
| Kéo làm mới | Kéo xuống tại đầu tab Yêu thích và thấy tổng vẫn là 25 món khi hiển thị lại. | [Tiêu đề tab](review/02-favorites-count.png) |
| Thích từ List và bỏ thích từ Favorites | Tìm **Thịt ba chỉ rim chanh sả**. Sau khi thích từ List, Detail xác nhận tim đỏ và Favorites hiển thị 26 món. Bỏ thích trong Favorites đưa tổng về 25 và List trả về tim viền. | [Sau khi thích](review/06-favorite-added-26.png) · [Sau khi bỏ thích](review/07-favorite-removed-25.png) |
| Thích và bỏ thích tại Detail | Nút tim đổi đúng theo hai thao tác. Món thử được giữ ở trạng thái chưa thích như ban đầu. | [Detail sau bỏ thích](review/08-detail-unliked.png) |

Smoke mất mạng và chuyển tài khoản trên APK sau review còn chờ xác minh.

### Smoke còn lại trên Supabase test

1. Mô phỏng lỗi mạng khi tải thêm và khi ghi. Đối chiếu nút thử lại, danh sách còn giữ và snackbar khi chuyển sang Tủ lạnh hoặc Tài khoản.
2. Đăng xuất, đăng nhập lại A rồi đổi sang tài khoản B. Đối chiếu các món riêng của mỗi tài khoản và khôi phục dữ liệu thử.

### Acceptance Criteria và Definition of Done

- **PASS ở mức regression đã chạy:** phân trang theo cursor, ID ngoài trang, mutation riêng từng công thức, chống response cũ, thử lại tải thêm, tổng, pull-to-refresh và sáu ca hồi quy F15/Detail/navigation.
- **PASS local:** RLS với hai danh tính SQL. **PASS trên máy thật:** smoke phân trang, kéo làm mới và đồng bộ tim với một phiên Supabase. **NOT VERIFIED:** smoke mất mạng và chuyển tài khoản trên APK sau review.
- **PENDING REVIEW:** xác nhận lại của reviewer và CI trên commit cập nhật. Bản sửa còn ở working tree của F18-B, base của #49 vẫn là F18-A.

Commit đề xuất: `fix(favorites): address FW-F18-B review feedback`.

### Phản hồi reviewer đề xuất

> Đã sửa phân trang Favorites theo cursor và tách truy vấn ID để tim và tổng không phụ thuộc trang đang hiển thị. Spinner chỉ áp dụng cho công thức đang ghi. Lỗi tải nằm trong tab Yêu thích, lỗi ghi dùng snackbar của màn thao tác. Header hỗ trợ kéo làm mới, hai kiểu card cùng đặt tim trên phải và diff NavHost đã giảm. Android build/Lint, 288 JVM tests, 10 ca UI trọng điểm, 42 test backend và fixture RLS local đều PASS. Smoke Supabase hai tài khoản vẫn chờ. Mình đã xác nhận #49 còn base F18-A và có 0 check runs. Vì #47 đã merge, đề xuất chuyển base sang develop trước khi push bản sửa rồi theo dõi verify-android.
