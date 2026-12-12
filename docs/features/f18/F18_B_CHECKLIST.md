# FW-F18-B — Checklist triển khai

| Tiêu chí | Trạng thái | Bằng chứng |
|---|---|---|
| Tích hợp List, Detail và Favorites | Đã triển khai | State dùng chung theo phiên, mutation xác nhận từ server, màn Favorites có refresh và xem thêm |
| Validation, lỗi mạng và phân quyền | Đã triển khai | Validate UUID, ánh xạ lỗi Supabase, đồng bộ lại khi write mất phản hồi, JWT và RLS hiện có |
| Backend typecheck | PASS | `npm.cmd run typecheck` trong `backend` |
| Android build, JVM test và lint | PASS | Gradle wrapper Windows, 287/287 JVM tests, APK debug và APK instrumentation build thành công |
| Smoke dùng dữ liệu thật | PASS, một tài khoản | List → Favorites sau refresh → Detail → bỏ thích từ Favorites → List/Detail sau cold start. Đăng xuất và đăng nhập lại tài khoản A đã PASS. Đổi sang tài khoản B vẫn chờ. [Evidence](../../evidence/f18/b/REPORT.md). |
| RLS với hai tài khoản | PASS local | PostgreSQL 17 xác nhận hai claim độc lập. Đổi tài khoản Supabase trên Android chờ smoke với tài khoản test thứ hai. |
| Hợp đồng API cập nhật | PASS | [API_CONTRACTS.md](../../API_CONTRACTS.md#fw-f18-b--tích-hợp-android) |
| Kiểm tra secrets | PASS | Data access dùng Supabase client và phiên hiện có |
| Review PR | PENDING REVIEW | Cần reviewer độc lập |

### Truy vết kiểm thử

- TC-01/02/03/11/12/13/17/18: smoke Android theo luồng List → Detail → Favorites, refresh và restart. Kiểm tra trạng thái chung và danh sách rỗng bằng unit test ViewModel.
- TC-04/05/10: fixture `supabase/tests/f18_favorites.sql`; ViewModel kiểm tra bỏ qua thao tác lặp khi đang ghi hoặc trạng thái đã đạt. Test HTTP giả lập kiểm tra JWT, thứ tự truy vấn và cursor khi timestamp trùng.
- TC-06/07/08/09/14/15/16/19: unit test ViewModel/repository và HTTP giả lập đối chiếu trạng thái ngoài phiên, session hết hạn, validation, FK và lỗi mạng. Đổi tài khoản trong unit test dùng fake.
- TC-20: JVM suite của recipe PASS. `RecipeScreenTest`, `RecipeDetailScreenTest` và `FavoritesScreenTest` PASS 18/18 trên RMX3370.

### Review PR #49

Phần trên ghi nhận đợt triển khai ban đầu. Kết quả dành cho bản sửa review được ghi riêng trong [báo cáo PR #49](../../evidence/f18/b/REPORT.md#xác-minh-bản-sửa-review-pr-49).

Smoke bản sửa trên RMX3370 **PASS** với một phiên Supabase cho phân trang từ 25 món, kéo làm mới và đồng bộ tim List/Detail/Favorites. [Ảnh bản sửa](../../evidence/f18/b/REPORT.md#smoke-dữ-liệu-thật-trên-rmx3370-android-13). Mất mạng và chuyển sang tài khoản thứ hai vẫn chờ smoke.
