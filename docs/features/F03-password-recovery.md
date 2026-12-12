# FW-F03-A — Quên và đặt lại mật khẩu

Sprint `FW-W2`. Android dùng Supabase Kotlin Auth 3.5.0 với PKCE. Callback của bản này là `fridgewise://reset-password`.

## Luồng và hợp đồng dữ liệu

- `RecoveryEmailRequest(email)` là dữ liệu nội bộ của ứng dụng. ViewModel chuẩn hóa và kiểm tra email, chặn gửi trùng, rồi gọi repository. SDK `resetPasswordForEmail(email, redirectUrl)` gửi `POST /auth/v1/recover` với PKCE challenge và tham số `redirect_to`.
- `RecoveryEmailResult(accepted, message)` biểu thị yêu cầu đã được tiếp nhận. UI dùng cùng thông báo cho email đã đăng ký và chưa đăng ký. Các mã `user_not_found` và `email_not_found` cũng đi vào trạng thái này. Email giữ trong ViewModel để gửi lại. UI có thời gian chờ 30 giây, còn Supabase áp dụng giới hạn phía máy chủ.
- Từ email, Supabase xác minh token khôi phục trước khi chuyển về app với `?code=…`. `MainActivity` nhận callback trong `onCreate` hoặc `onNewIntent`. SDK `handleDeeplinks` dùng `exchangeCodeForSession` để đổi mã một lần cùng verifier. Auth 3.5.0 báo thành công qua callback và trạng thái phiên. Link thiếu mã, lỗi ở query/fragment hoặc mã bị máy chủ từ chối đều hiển thị lỗi chung. App không nhập bearer token từ fragment.
- `ResetPasswordRequest(newPassword, confirmPassword)` dùng chính sách độ dài hiện hành và yêu cầu hai trường trùng khớp. Repository chỉ gọi `updateUser { password = … }` khi lần xác minh hiện tại có phiên recovery riêng, còn hạn và chưa đổi mật khẩu thành công. Supabase kiểm tra phiên và chính sách mật khẩu phía máy chủ.
- Luồng UI đi qua gửi yêu cầu, xác nhận, xác minh, đặt lại và thành công. Rời màn hình hoặc chọn về đăng nhập sau khi thành công sẽ xóa phiên cục bộ. Mật khẩu tồn tại trong RAM của form và được xóa khi hoàn tất hoặc rời màn hình.

Android dùng một cấu hình Auth riêng cho recovery trên cùng dự án Supabase. PKCE verifier recovery có khóa lưu riêng để sống qua lần khởi động lại. Phiên recovery chỉ ở RAM và không tự làm mới. Phiên đăng nhập thường vẫn được SDK quản lý theo cấu hình hiện tại. SDK Android yêu cầu host của intent khớp cấu hình Auth tương ứng. App giữ đường nhận URI recovery đời cũ để có thể báo lỗi, nhưng người dùng cần xin thư mới nếu thư được tạo trước khi verifier được tách. Mỗi lần xác minh chỉ xử lý một callback đang hoạt động. App xóa dữ liệu intent đã đọc và chỉ giữ digest SHA-256 có giới hạn để bỏ qua callback trùng trong cùng tiến trình.

## Ánh xạ lỗi

| Điều kiện | Phản hồi |
|---|---|
| Email sai định dạng | Báo lỗi tại ô email, không gửi yêu cầu |
| Tài khoản không tồn tại | Xác nhận chung như yêu cầu được tiếp nhận |
| HTTP 429 hoặc giới hạn gửi | Thông báo thử lại sau |
| Lỗi mạng | Thông báo có thể thử lại |
| Link sai, hết hạn hoặc đã dùng | Báo link không hợp lệ hoặc đã hết hạn |
| Phiên recovery không còn hợp lệ | Yêu cầu gửi lại thư recovery |
| Mật khẩu yếu, trùng mật khẩu cũ hoặc xác nhận sai | Báo lỗi tại trường liên quan |

## Sự cố chuyển về localhost và cấu hình Supabase

[Báo cáo F02](../evidence/f02/REPORT.md) ghi nhận email xác nhận từng chuyển về `http://localhost:3000`. Mã F03 trước đây gửi `fridgewise://com.fridgewise.app/reset-password`. Nếu redirect yêu cầu không hợp lệ đối với allow-list, Supabase có thể dùng Site URL. Template tự trỏ về Site URL cũng có thể gây cùng triệu chứng. Cần xem cấu hình hiện tại và một email F03 mới để xác nhận nguyên nhân cụ thể trên dự án. Bộ lọc Android chỉ xử lý sau khi Supabase đã chuyển về URI của app. [Tài liệu Redirect URLs](https://supabase.com/docs/guides/auth/redirect-urls).

1. Owner hoặc Administrator mở **Authentication → URL Configuration** và thêm chính xác `fridgewise://reset-password` vào **Redirect URLs**. Giữ `fridgewise://com.fridgewise.app` nếu Google OAuth đang sử dụng URI đó.
2. Đặt **Site URL** theo URL web chính thức của môi trường. Production nên dùng origin HTTPS của dự án. Giá trị web cụ thể phụ thuộc tên miền do đội dự án quản lý.
3. Trong **Authentication → Email Templates → Reset Password**, kiểm tra nút trong email sử dụng `{{ .ConfirmationURL }}`. Kiểm tra template tùy chỉnh có duy trì redirect theo yêu cầu và bước xác minh của Supabase. [Tài liệu Email Templates](https://supabase.com/docs/guides/auth/auth-email-templates).
4. Kiểm tra Email provider. Cấu hình SMTP nếu đối tượng nhận thư hoặc giới hạn gửi của dịch vụ mặc định không đáp ứng nhu cầu triển khai.
5. Gửi yêu cầu mới sau khi lưu thiết lập. Mở thư trên cùng thiết bị và cùng bản cài đã tạo yêu cầu để SDK tìm được PKCE verifier. [Tài liệu PKCE](https://supabase.com/docs/guides/auth/sessions/pkce-flow).

Thông báo “You need additional permissions” yêu cầu Owner hoặc Administrator thực hiện các bước Dashboard.

## Kiểm thử và checklist bàn giao

Đã chạy `testDebugUnitTest` với 189 ca đạt, 0 lỗi và 0 ca bỏ qua. Gradle tạo được APK debug và APK instrumentation. AndroidJUnitRunner chạy 25 ca Auth/F03 trên thiết bị Android 13, tất cả đều đạt. [Kết quả và ảnh chụp UI](../evidence/f03/REPORT.md).

| ID | Kịch bản | Kết quả mong đợi |
|---|---|---|
| F03-T01 | Email thử nghiệm có tài khoản | Hiện xác nhận chung và nhận thư |
| F03-T02 | Email chưa đăng ký | Hiện cùng xác nhận chung |
| F03-T03 | Email sai định dạng | Báo tại ô email |
| F03-T04 | Link mới từ email thật | App mở và chỉ hiện form sau xác minh |
| F03-T05 | Link hết hạn theo cấu hình | Báo lỗi, không hiện form |
| F03-T06 | Link hoặc mã không hợp lệ | Báo lỗi, không hiện form |
| F03-T07 | Xác nhận mật khẩu không khớp | Báo lỗi, không gửi cập nhật |
| F03-T08 | Đổi mật khẩu thử nghiệm | Hiện thành công, về Login và đăng nhập bằng mật khẩu mới |
| F03-T09 | Tắt app trước khi mở thư | Cold start mở đúng màn hình sau xác minh |
| F03-T10 | App đang chạy | Warm start xử lý một lần qua `onNewIntent` |
| F03-T11 | Cùng callback được gửi lại | Không đổi mã lần hai trong cùng tiến trình |
| F03-T12 | Mở lại link đã dùng | Không mở lại form đặt mật khẩu |

- [x] Cập nhật mã Android, hợp đồng và test tự động.
- [ ] Owner xác nhận Dashboard và nội dung email.
- [ ] Thực hiện F03-T01–T12 trên môi trường thử nghiệm với Supabase Auth thật.
- [ ] Lưu ảnh Forgot Password, email recovery, Reset Password, màn hình thành công và bằng chứng mở app từ thư. Che địa chỉ và mã trước khi lưu bằng chứng.
