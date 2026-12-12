# FW-F09-A · Thiết kế Realtime

**Đề xuất cho F09-B.** Android hiện cài Supabase Auth/PostgREST. Kho đọc snapshot qua RLS. F09-A chưa cài client Realtime hoặc phát sự kiện.

## Kênh, sự kiện và quyền

Chọn Supabase private Broadcast với topic `f09:user:<uid>`. Chính sách SELECT trên `realtime.messages` chỉ cho role authenticated đọc Broadcast trên topic khớp `'f09:user:' || auth.uid()::text`. Kênh đặt private trên cả client và producer. Không cấp publish cho Android. Trước khi bật, kiểm tra grant/policy permissive có sẵn để tránh OR làm rộng quyền receive/send. Producer tin cậy gọi `realtime.send(payload,event,topic,true)` trong transaction cập nhật dữ liệu, với quyền phát giới hạn và không expose RPC phát tùy ý.

| Mutation | Event `f09_invalidate` | Người nhận |
|---|---|---|
| Thêm, sửa, discard thực phẩm | `kind=inventory_invalidated` | Chỉ membership còn hiệu lực tại điểm tuần tự hóa |
| Join, role đổi, remove, leave, xóa tủ nếu được duyệt | `kind=membership_invalidated` | Thành viên hợp lệ và user bị ảnh hưởng để dọn scope của chính họ |
| Đổi metadata tủ nếu cần | `kind=workspace_invalidated` | Thành viên hợp lệ |

Payload đề xuất `{v: 1, kind: "...", fridge_id: "<UUID>", event_id: "<UUID>"}`. Không có item ID, dữ liệu hàng, vai trò, email, mã mời hoặc số lượng. Chủ đề định danh người nhận, còn `fridge_id` chỉ phục vụ routing máy khách. Consumer chỉ fetch snapshot có xác thực, không áp dụng patch từ event.

Supabase cache quyền của private channel theo kết nối/đổi JWT. Kênh chung theo tủ có thể giữ phiên của thành viên đã bị loại. Postgres Changes DELETE cũng không áp dụng row RLS như INSERT/UPDATE. Thiết kế tránh gửi raw INSERT/UPDATE/DELETE hoặc thông tin tủ vào kênh chung. [Realtime Authorization](https://supabase.com/docs/guides/realtime/authorization#updating-rls-policies) · [Postgres Changes](https://supabase.com/docs/guides/realtime/postgres-changes#receive-old-records)

Producer phải đồng bộ tính membership với mutation và revoke qua lock theo fridge trước khi chọn người nhận. Áp dụng thứ tự lock thống nhất trước khi chạm food/membership, nhiều tủ lấy theo UUID có thứ tự. Các đường RPC, ghi trực tiếp hiện được grant, FK cascade, xóa tủ và dọn tài khoản phải đi qua cùng cơ chế hoặc được khóa lại một cách tương thích. Không phát cho user đã mất quyền sau điểm commit revoke. Event đã gửi trước đó có thể đang trên đường truyền; payload chỉ báo cần tải lại và RLS sẽ từ chối snapshot sau khi revoke. Không bật production Broadcast trước khi test đủ đường ghi/xóa, auth topic, order commit và các lỗi producer. Nếu chưa đủ điều kiện, dùng refresh/foreground recheck dưới RLS. [Database Broadcast](https://supabase.com/docs/guides/realtime/broadcast#broadcast-from-the-database)

## Lifecycle Android

1. Login hoặc refresh token thành công. Xác định uid từ phiên, lập generation mới khi đổi phiên. Membership list và settings xác định tủ hợp lệ, không dùng active ID lưu cũ làm chứng nhận quyền.
2. Subscribe private topic và đợi ACK. Bắt đầu collector trước snapshot, đánh dấu dirty nếu event tới trong lúc đọc. Đọc membership/settings/kho qua luồng hiện có. Nếu còn dirty sau load, đọc lại. Nếu subscribe thất bại, cho đọc snapshot hợp lệ và hiển thị disconnected.
3. Inventory event đúng tủ hiện hành thì gom vào một lượt refresh. Membership/workspace event thì kiểm tra lại list/role; nếu đổi tủ hoặc hết quyền, hủy collector/job cũ, tăng workspace generation, xóa cache cũ, chọn fallback hợp lệ hoặc Empty. Bắt lại collector và xác nhận snapshot của tủ mới. Dùng cùng topic theo user, không giữ subscription riêng của tủ cũ. Kết quả và event của generation cũ bị bỏ.
4. Dedup `event_id` bằng tập kích thước giới hạn theo phiên và coalesce event dồn. Không yêu cầu event có thứ tự hoặc đến đủ. Khi load đang chạy, giữ dirty để có lần đọc sau. Khi reconnect dùng backoff có jitter, làm mới JWT nếu cần, đợi ACK rồi resync toàn bộ membership/settings/kho. Recheck khi foreground và refresh định kỳ khi disconnected. Ngưỡng offline và chu kỳ refresh cần reviewer chốt.
5. Khi backend xác nhận membership mất, khóa mutation và xóa state ngay trước khi điều hướng. Khi logout, token không làm mới được, hoặc đổi user, unsubscribe, cancel jobs, xóa invite/roster/kho và cache phiên cũ. Thao tác nhạy cảm khi session/role chưa rõ phải đợi xác minh.

## Tiêu chí kiểm thử

Hai máy dùng A/B, một phiên C ngoài tủ và một phiên B bị remove nhưng giữ kết nối. So sánh sau thêm/sửa/discard, sau switch và qua reconnect có mutation trong thời gian mất mạng. Chứng minh topic người khác không subscribe được, client không publish được và không có tín hiệu inventory mới sau khi revoke commit. Kiểm tra không lộ cache/roster và mọi snapshot sau đó vẫn bị từ chối. Lưu timeline, request ID hoặc counters, che danh tính và mã còn hạn.
