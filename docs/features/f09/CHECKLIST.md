# FW-F09-A · Checklist và bàn giao

**FridgeWise · FW-W3 · Võ Ngọc Cường (24120275)**

**Nhánh** `feature/FW-F09-A-shared-fridge-workflow-design`

## Acceptance Criteria

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| AC01 | Happy path và ít nhất 2 edge cases | PASS | [14 workflow](WORKFLOW.md), gồm mã sai, hết hạn/đã đổi, join trùng và truy cập khác tủ |
| AC02 | DTO + API/data access có peer review | PENDING REVIEW | [Hợp đồng](API.md) và [ma trận quyền/RLS](DATA_SECURITY.md) sẵn sàng gửi reviewer |
| AC03 | Chuẩn bị test cases và fixture | PASS | [30 test case](TEST_CASES.md), [fixture SQL](../../../supabase/tests/f09_shared_fridge.sql). Đây là tiêu chí chuẩn bị; trạng thái chạy ở báo cáo. |

## Definition of Done

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| DOD01 | PR reviewed | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| DOD02 | Android build | PASS | [Log Android](../../evidence/f09/ANDROID.txt) |
| DOD03 | Backend typecheck | PASS | [Log typecheck](../../evidence/f09/BACKEND_TYPECHECK.txt) |
| DOD04 | Smoke dữ liệu thật | NOT IMPLEMENTED | F09-B/C cần chạy hai user trên Supabase test. Reviewer xác nhận cách áp dụng tiêu chí này cho task thiết kế. |
| DOD05 | Không hardcode secrets hoặc service_role | PASS | Phạm vi thay đổi dùng UUID synthetic, placeholder và assertions role authenticated |
| DOD06 | Evidence log/ảnh thật | PARTIAL | [Báo cáo và log baseline](../../evidence/f09/REPORT.md). Ảnh/timeline hai client chờ smoke F09. |
| DOD07 | Hợp đồng API và checklist | PASS | [API_CONTRACTS](../../API_CONTRACTS.md), [hợp đồng F09](API.md) và checklist này |

## Quyết định cần peer review

| Quyết định | Mặc định đề xuất | Người xác nhận |
|---|---|---|
| ID nghiệp vụ | Theo task FW-F09-A là chia sẻ tủ. F23 có chỗ dùng F09 cho thêm tay; đối chiếu proposal gốc trước khi liên kết work item chính thức. | Product/PM |
| Role join và powers | Giữ EDITOR theo F06. VIEWER read-only. Chốt vai trò Owner phụ, leave/kick/transfer/delete trước khi làm UI. | Product + Security |
| Mã mời | Giữ 8 ký tự sinh an toàn, TTL 7 ngày, nhiều lượt, rotate thay mã. Chốt require mã mới khác mã cũ tuyệt đối, chuẩn hóa, revoke riêng, max uses và retention. | Backend + Security |
| Atomicity | Kiểm create replay và duplicate-name ở REST. Rà lock order giữa join/rotate/role/membership/cascade, đo thời gian hết hạn sau chờ lock. | Backend + DBA |
| Realtime | Private Broadcast theo recipient, snapshot qua RLS. Chỉ bật khi tất cả đường ghi/revoke có cùng điều kiện quyền. Chốt refresh fallback và ngưỡng cache offline. | Android + DBA + Security |
| DoD | Review tài liệu ở A. Ghi số lần, tài khoản thử và bằng chứng smoke thực khi B/C sẵn sàng. | Reviewer + QA |

## Thứ tự F09-B/C

1. **Chốt phạm vi.** Đối chiếu proposal, role, API/data access và các thao tác quản lý tùy chọn. Dùng F06 và F23 làm nền.
2. **Database/RLS/RPC.** Dựng DB test, chạy fixture và ma trận GET/INSERT/UPDATE/DELETE. Nếu cần migration, định nghĩa lock/expiry/revoke, kiểm bảo vệ owner cuối, khóa đường ghi ngoài hợp đồng, thêm policy và producer Broadcast. Chạy race test hai kết nối trước khi bật sự kiện. Đưa DTO/error contract và OpenAPI về cùng một shape. Chỉ thêm REST route nếu backend cần nó.
3. **Android data.** Giữ `FridgeRepository`, `FridgeApiService` và DI. Nối `get_fridge_members` nếu scope duyệt, thêm remote source Realtime và kiểm lỗi JWT/permission. Đảm bảo create/join activation chỉ báo thành công sau reconcile.
4. **Android UI.** Tái dùng màn hình/route quản lý tủ. Cập nhật ViewModel, sheet và UI state. Scope cache/coroutine theo phiên và tủ, xử lý switch/logout/relogin/reconnect. Áp quyền server ở tất cả mutation dù thao tác đã ẩn trên UI.
5. **Kiểm thử.** Unit/contract cho DTO, ViewModel và retry. Integration cho RLS, invite idempotency, concurrency và unauthorized changes. Smoke trên tối thiểu hai thiết bị/tài khoản dữ liệu test, theo TC-15–20, 23, 25, 29 và những ca quyền liên quan. Đo invalidation khi mất quyền và kiểm refresh/relogin.
6. **Evidence và review.** Lưu log build/test, ảnh đã che dữ liệu, timeline hai client, request ID được phép chia sẻ. Cập nhật API/checklist theo implementation, gửi PR cho Android/Backend/Security review.
