# FW-F09-A · Kiểm thử và fixture

## Dữ liệu

A là OWNER tủ T1, B bắt đầu ngoài tủ rồi join thành EDITOR, C là OWNER tủ T2, D chưa có membership. F1 và F2 có tên/lượng khác nhau. Tạo thêm một tủ hợp lệ cho A trong ca switch, dùng OWNER đặt B thành VIEWER trong ca giới hạn ghi. M1 sinh và lưu trong biến runtime, M2 được đặt expiry trong môi trường thử, M3 là M1 sau rotate, M4 là giá trị đúng format và được xác nhận không tồn tại trong ca REST. Fixture SQL dùng một giá trị chắc chắn không do bộ sinh tạo để kiểm nhánh DB trực tiếp. Phiên hết hạn dùng test account và token hết TTL/refresh bị từ chối. Kiểm thử network/Realtime dùng ngắt internet hoặc proxy thử nghiệm, thay vì endpoint giả. Dùng hai kết nối và barrier để tái hiện thứ tự commit, đo cả ACK và snapshot cuối.

[Fixture SQL](../../../supabase/tests/f09_shared_fridge.sql) dùng bốn UUID và email `example.invalid`. Chỉ chạy trên PostgreSQL/Supabase local dùng riêng hoặc CI. Với PostgreSQL thuần, áp dụng `supabase/tests/00_local_supabase_compat.sql` rồi migrations `20261118000001`–`20261118000004` theo thứ tự. Nếu dùng stack Supabase local đã migrate thì bỏ shim. Từ root, chạy `psql -X -v ON_ERROR_STOP=1 -f supabase/tests/f09_shared_fridge.sql` với kết nối local qua cấu hình PostgreSQL ngoài repo. Session chạy có quyền dựng fixture, assertions quyền người dùng chạy bằng `authenticated` và UID trong phiên local, cleanup bằng rollback. Khi lỗi và psql thoát, transaction bị rollback. Không in mã runtime hoặc dùng credential production.

## Ma trận

Các trạng thái “Chuẩn bị”/“Fixture SQL” mô tả độ sẵn sàng, chưa phải kết quả chạy. “F09-B/C” chờ implementation. Xem [báo cáo](../../evidence/f09/REPORT.md) để phân biệt baseline đã chạy.

| ID | Loại | Điều kiện trước | Fixture | Bước | Kết quả | Bảo mật | Tầng | Ưu tiên | Trạng thái |
|---|---|---|---|---|---|---|---|---|---|
| TC-F09-01 | Happy | A có phiên, chưa có tủ | A | Tạo tủ, chạy lại cùng key ở RPC | Một tủ + một OWNER, active đúng | Không có tủ mồ côi | REST/DB/Android | P0 | Fixture SQL chuẩn bị |
| TC-F09-02 | Happy | A sở hữu tủ A | A, T1 | Sinh mã, đọc rồi mở Share Sheet | Mã sinh đúng format/TTL, chỉ OWNER chia sẻ | Mã không xuất hiện trong list/log | DB/REST/UI | P0 | Fixture SQL phần sinh/đọc |
| TC-F09-03 | Happy | B chưa thuộc T1 | B, M1 | Join với mã chữ thường và khoảng trắng ngoài | JOINED, EDITOR, tải được kho T1 | Role lấy từ DB | DB/REST/UI | P0 | Fixture SQL chuẩn bị |
| TC-F09-04 | Negative | D chưa thuộc tủ nào | D, M4 | Gửi mã đúng format nhưng không tồn tại | 400, thông báo chung, không ghi membership | Không lộ tủ/owner | DB/REST | P0 | Fixture SQL kiểm nhánh không tìm thấy |
| TC-F09-05 | Validation | D đăng nhập | D, mã ngắn/rỗng | Nhập mã quá ngắn rồi gửi REST trực tiếp | UI chặn, REST 400 | Không tạo membership | UI/REST | P1 | Chuẩn bị |
| TC-F09-06 | Edge | Mã T2 đã hết hạn | D, M2 | Thử join và kiểm lại danh sách | INVALID_OR_EXPIRED, không chọn tủ | Không phân biệt trường hợp với outsider | DB/REST/UI | P0 | Fixture SQL chuẩn bị |
| TC-F09-07 | Edge | A đã rotate | D, M3 | Dùng lại mã cũ | Từ chối, chỉ mã mới hợp lệ | Mã cũ không cấp quyền | DB/REST | P0 | Fixture SQL chuẩn bị |
| TC-F09-08 | Edge | B đã join T1, M1 còn hiệu lực | B, M1 | Gửi lại mã | ALREADY_MEMBER, không tăng row count | Giữ nguyên role | DB/REST/UI | P0 | Fixture SQL chuẩn bị |
| TC-F09-09 | Authorization | B là EDITOR | B, T1 | Thử đọc/rotate mã, đổi tên | 403 hoặc DB từ chối theo đường gọi | Không sinh/trả mã | DB/REST/UI | P0 | Fixture SQL phần rotate/cột invite |
| TC-F09-10 | Authorization | B là EDITOR | B, T1 | PATCH role OWNER, thử tự INSERT membership | 0 row hoặc từ chối; giữ role | Không tự nâng quyền | PostgREST/DB | P0 | Fixture SQL phần PATCH |
| TC-F09-11 | Authorization | D ngoài T1/T2 | D, T1 | Đọc tủ/roster theo UUID đoán được | Rỗng/từ chối theo operation | Không lộ tên, email, roster | DB/REST | P0 | Fixture SQL phần đọc tủ |
| TC-F09-12 | Authorization | B thuộc T1 | B, T1/T2, F1/F2 | Đọc kho từng tủ và truy vấn không filter | Chỉ F1 hiện | Không lộ F2 | DB/UI | P0 | Fixture SQL chuẩn bị |
| TC-F09-13 | Authorization | F2 thuộc T2 | B, F2 | Gọi update_food_details và discard F2 | Cả hai bị từ chối, F2 không đổi | Chặn ghi ngoài scope | DB/RPC | P0 | Fixture SQL phần update |
| TC-F09-14 | Authorization | B thuộc T1, F1 có sẵn | B, T2, F1 | PATCH foods.fridge_id, settings active và thử re-parent scan | Foods/settings bị từ chối; không chuyển sang tủ ngoài quyền | Không đổi tenant qua UUID | DB/RLS | P0 | Fixture SQL phần foods/settings |
| TC-F09-15 | Realtime happy | A/B cùng T1, B đang nghe | A/B, F1 | A thêm một thực phẩm vào T1 | B fetch snapshot và thấy item | Chỉ đúng recipient nhận invalidation | Android/WS/DB | P0 | F09-B/C |
| TC-F09-16 | Realtime happy | A/B cùng T1 | A/B, F1 | A chỉnh tên/số lượng | B thấy dữ liệu mới sau fetch | Payload không có row/nội dung | Android/WS/DB | P0 | F09-B/C |
| TC-F09-17 | Realtime edge | F1 active | A/B, F1 | A discard F1 | B không còn thấy F1 trong active; ledger còn | Không phát raw DELETE | Android/WS/DB | P0 | F09-B/C |
| TC-F09-18 | Authorization | D xác thực nhưng ngoài T1 | A/B/D, T1 | D subscribe topic B, tự publish rồi A mutate | Subscribe/publish trái quyền bị từ chối, topic D không có tín hiệu T1 | Kênh của user khác bị khóa | WS/RLS | P0 | F09-B/C |
| TC-F09-19 | Lifecycle | A có hai tủ được phép | A, T1 và tủ phụ | Switch khi phản hồi/tín hiệu tủ cũ còn chờ | Collector cũ hủy, snapshot mới giữ đúng scope | Không trộn hàng | Android/WS | P0 | F09-B/C |
| TC-F09-20 | Lifecycle | A có session và cache | A rồi D | Logout trước khi callback xong, login D | State A xóa, D chỉ thấy tủ mình | Không lộ mã, roster, hàng cũ | Android/WS | P0 | F09-B/C |
| TC-F09-21 | Network | B có thể join | B, M1, timeout | Ngắt trước gửi rồi lặp lại sau commit trước ACK | Retry kết thúc JOINED hoặc ALREADY_MEMBER | Một membership, không sai active | Android/REST | P1 | Chuẩn bị |
| TC-F09-22 | Auth | Token B hết hạn | B, session hết hạn | Gọi endpoint/subscribe khi refresh thành công và khi bị từ chối | Refresh một lần, hoặc clear và về Auth | Không ghi/đọc khi chưa có phiên hợp lệ | Android/REST/WS | P0 | Chuẩn bị |
| TC-F09-23 | Realtime edge | B đang xem T1 | A/B, ngắt WS | B offline, A ghi nhiều lần; B reconnect | Đợi ACK và resync một snapshot cuối | Membership được kiểm lại trước hiển thị | Android/WS | P0 | F09-B/C |
| TC-F09-24 | Concurrency | B chưa là member | B, M1, hai kết nối | Gửi hai join cùng lúc | JOINED và ALREADY_MEMBER; đúng một row | Không duplicate role/row | REST/DB | P0 | Chuẩn bị hai kết nối |
| TC-F09-25 | Concurrency | A rotate và B join song song | A/B, M1, hai kết nối | Ép lần lượt join-first và rotate-first, thử chờ qua expiry | Commit join hợp lệ chỉ khi mã còn hiệu lực tại điểm quyết định | Không dùng mã cũ sau commit rotate | DB/REST | P0 | F09-B/C |
| TC-F09-26 | Lifecycle | B thuộc T1, A owner | A/B, T1 | A remove B qua luồng được duyệt | B mất membership, settings reconcile | Chỉ owner được remove người khác | DB/UI | P1 | Chờ duyệt phạm vi |
| TC-F09-27 | Lifecycle | B là EDITOR T1 | B, T1 | B rời T1 qua luồng được duyệt | Mất scope, vẫn giữ A | Không xóa membership người khác | DB/UI | P1 | Chờ duyệt phạm vi |
| TC-F09-28 | Invariant | A là OWNER cuối | A, T1 | A tự rời/hạ role; thử hai owner cùng rời | Chặn thao tác dẫn tới thiếu OWNER | Tủ luôn còn owner khi chưa xóa | DB/RPC | P0 | Chờ duyệt phạm vi |
| TC-F09-29 | Authorization | B đang giữ socket khi bị remove | A/B, F1, cached T1 | Remove, giữ socket B, mutate sau commit, rồi thử SELECT | Xóa cache, snapshot bị từ chối, không nhận tín hiệu inventory mới | Thu hồi hữu hiệu ngay ở nguồn phát/RLS | Android/WS/DB | P0 | F09-B/C |
| TC-F09-30 | Regression | F06 baseline sẵn | A/B/C/D | Chạy list/create/join/rename/switch/rotate và lưu settings | Kết quả hiện có ổn định, không đổi status/role tùy tiện | RLS F06 tiếp tục cô lập scope | Android/REST/DB | P0 | Suite baseline chạy; live chưa chạy |

## Bổ sung cho security regression

- Sau 5 lần join thất bại trong 15 phút, lần tiếp theo nhận 429, kể cả mã đúng. Kiểm thử cửa sổ hết hạn và nhiều request cùng user. Kiểm tra vượt giới hạn không chạm membership.
- VIEWER xem được kho và roster nhưng add/update/discard bị từ chối. Kiểm cả RPC và các đường PostgREST được grant.
- Kiểm create cùng key/cùng payload, key dùng lại với payload khác, cùng tên khác key đồng thời và activation thất bại sau create/join. REST hiện có giới hạn duplicate precheck được ghi trong hợp đồng.
- Kiểm anonymous CRUD, đọc cột invite, thử settings của user khác và xem receipt của tủ không thuộc quyền. Với Realtime, đưa invalidation trùng/đến sai thứ tự và thử sự kiện tới giữa ACK và snapshot.
