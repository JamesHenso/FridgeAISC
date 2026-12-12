# FW-F09-A · Báo cáo bàn giao

**READY FOR REVIEW** · FW-W3 · Võ Ngọc Cường (24120275) · Kiểm tra ngày 02/12/2026

### A. Tổng quan repository

Nhánh `feature/FW-F09-A-shared-fridge-workflow-design` xuất phát từ `2ee017d`, với worktree sạch khi bắt đầu. Android Compose/Hilt gọi Express cho tủ/settings và Supabase Auth/PostgREST cho phiên và kho. Schema thực thi scope qua membership. Xem [phân tích repository](../../features/f09/WORKFLOW.md#phạm-vi-và-nền-tảng).

### B. Phạm vi FW-F09-A

Thiết kế chia sẻ tủ, hợp đồng và kiểm thử chuẩn bị. Thay đổi gồm tài liệu và fixture SQL local. F09-B/C thực hiện runtime mới, gồm Realtime, và kiểm chứng bằng dữ liệu thật.

### C. Thành phần tái sử dụng

F06 cho tạo/join/đổi mã/đổi tủ, RLS/RPC kho và quản lý hàng theo tủ từ F05/F23, Supabase Auth và trigger profile/settings hiện có. Không cần nhân bản flow hoặc bảng.

### D. Workflow

14 workflow từ tạo đến reconnect, có luồng chuẩn, lỗi quyền, mã lỗi/hết hạn/đã thay và join trùng, kèm sequence diagram. [Workflow](../../features/f09/WORKFLOW.md)

### E. Database và ERD

Tủ và OWNER được tạo atomic. Membership unique theo (fridge_id,user_id). Kho gắn FK theo tủ. [Schema và ERD](../../features/f09/DATA_SECURITY.md#mô-hình-hiện-có)

### F. Permission matrix

OWNER/EDITOR/VIEWER và outsider có quyền theo từng thao tác. Join cấp EDITOR. Quyền quản lý thành viên mở rộng chờ reviewer chốt. [Ma trận quyền](../../features/f09/DATA_SECURITY.md)

### G. RLS và bảo mật

Các cột invite bị hạn chế, roster không gồm email, food mutation kiểm quyền bằng scope row và UID từ phiên. Thiết kế xác định đường ghi trực tiếp, owner cuối, race và invite rate limit cần kiểm. [Chính sách RLS](../../features/f09/DATA_SECURITY.md)

### H. DTO và API

Đối chiếu REST đã có với Supabase RPC/DTO, mô tả lỗi và ví dụ wire. Dùng RPC roster đang có. [Hợp đồng F09](../../features/f09/API.md) · [API index](../../API_CONTRACTS.md)

### I. Android và UI

Dùng lại Fridge Management/Inventory và Hilt. Tách initial loading, refresh, mutation, auth, access revoked và trạng thái kết nối. [Android và UI](../../features/f09/WORKFLOW.md#android-và-trạng-thái-ui)

### J. Realtime

Private Broadcast theo người nhận, chỉ phát invalidation, đọc lại snapshot qua RLS. Chờ kiểm quyền khi mất membership và tất cả đường ghi trước khi bật. [Thiết kế Realtime](../../features/f09/REALTIME.md)

### K. Test cases và fixtures

30 ca, gồm happy, lỗi, RLS, race, session, reconnect và regression. Fixture SQL rollback dùng bốn user synthetic và hai tủ riêng. Fixture chưa chạy do thiếu PostgreSQL cục bộ đang hoạt động. [Ma trận](../../features/f09/TEST_CASES.md) · [SQL fixture](../../../supabase/tests/f09_shared_fridge.sql)

### L. File tạo/chỉnh sửa

| Đường dẫn | Thay đổi |
|---|---|
| `docs/features/f09/{WORKFLOW,API,DATA_SECURITY,REALTIME,TEST_CASES,CHECKLIST}.md` | Mới, thiết kế và bàn giao |
| `docs/API_CONTRACTS.md` | Sửa trạng thái F06, dẫn hợp đồng F09-A |
| `supabase/tests/f09_shared_fridge.sql` | Mới, fixture và assertion SQL local |
| `docs/evidence/f09/{REPORT.md,ANDROID.txt,ANDROID_UNIT_RESULTS.txt,BACKEND_TYPECHECK.txt,BACKEND_TEST.txt}` | Mới, báo cáo và kết quả thực |

### M. Android build và test

`gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --console=plain` trả BUILD SUCCESSFUL, có dùng cache. Lần ghi log chạy lại `:app:testDebugUnitTest --rerun` và đồng thời kiểm lại target build/lint. Kết quả unit test thực có **352 test, 0 lỗi, 0 bỏ qua** trên 55 suites. Báo cáo lint HTML được Gradle tạo tại `app/build/reports/lint-results-debug.html`. [Log Gradle](ANDROID.txt) · [Thống kê XML](ANDROID_UNIT_RESULTS.txt)

### N. Backend typecheck và test

`npm.cmd run typecheck` exit 0. `npm.cmd test` có **52 pass và 11 skip** thuộc suite F06 live bật theo cấu hình. [Typecheck](BACKEND_TYPECHECK.txt) · [Vitest](BACKEND_TEST.txt)

### O. Smoke và evidence

Đã đối chiếu schema/RLS trong migrations. Fixture DB **NOT VERIFIED** do không có `psql` trong môi trường và Docker engine không hoạt động. ADB nhận một thiết bị, nhưng chưa xác nhận được môi trường/tài khoản test cho luồng nền. Smoke F09 dữ liệu thật **NOT IMPLEMENTED** ở A. Chưa ghi dữ liệu lên Supabase, chưa có ảnh runtime F09. Các log ở M/N chứng minh baseline build/test.

### P. Acceptance Criteria

AC01 **PASS** · AC02 **PENDING REVIEW** · AC03 **PASS** cho test cases/fixture đã chuẩn bị. [Chi tiết AC](../../features/f09/CHECKLIST.md#acceptance-criteria)

### Q. Definition of Done

Build, typecheck, kiểm secret của thay đổi và cập nhật contract/checklist **PASS**. PR **PENDING REVIEW**, evidence **PARTIAL**, smoke F09 **NOT IMPLEMENTED**. [Bảng DoD](../../features/f09/CHECKLIST.md#definition-of-done)

### R. Blocker và open questions

Label F09 khác nhau giữa task giao và tài liệu F23; chưa thấy proposal gốc trong repo. Cần môi trường local/test để chạy fixture và triển khai có thể chạy trên hai client để smoke. Chốt phạm vi role/kick/leave/delete/transfer và cách tính DoD smoke của A.

### S. Quyết định chờ peer review

Điểm tuần tự hóa join/rotate và revoke, replay create, định dạng/TTL/retention mã, private Broadcast theo recipient và ngưỡng cache offline. [Các quyết định](../../features/f09/CHECKLIST.md#quyết-định-cần-peer-review)

### T. Handoff F09-B

Chốt scope → kiểm schema/RLS/RPC và race → nối repository/Realtime → cập nhật UI/navigation/lifecycle → smoke và lưu evidence. [Checklist theo thứ tự](../../features/f09/CHECKLIST.md#thứ-tự-f09-bc)

### U. Commit message đề xuất

`docs(f09): design shared fridge workflows and authorization`

### V. Pull Request đề xuất

**Tiêu đề** `[FW-F09-A] Thiết kế chia sẻ tủ, phân quyền và Realtime`

> Tái sử dụng F06 để thiết kế vòng đời chia sẻ tủ, hợp đồng REST/Supabase, ma trận quyền và cơ chế đồng bộ kho. Bổ sung 30 test case và fixture SQL rollback. Android build/lint đạt, unit test 352 đạt. Backend typecheck đạt, 52 test đạt, 11 live skip. Fixture DB, smoke Realtime và ảnh runtime cần chạy ở môi trường thử. Reviewer xác nhận mapping F09, API/quyền và phương án xử lý revoke trước F09-B.
