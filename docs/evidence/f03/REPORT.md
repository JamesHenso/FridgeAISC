# FW-F03-A — Bằng chứng kiểm thử Android

Thiết bị thử nghiệm dùng Android 13. Các bài kiểm thử Compose dùng dữ liệu mẫu và trạng thái UI có sẵn trong test. Kiểm thử end-to-end với email Supabase thật được theo dõi riêng trong [checklist F03](../../features/F03-password-recovery.md).

## Kết quả instrumentation

Ngày 26/11/2026, AndroidJUnitRunner chạy trực tiếp qua ADB và báo `OK (25 tests)` cho bốn lớp `ForgotPasswordScreenTest`, `ResetPasswordScreenTest`, `AuthScreenTest` và `AppNavigationTest`. Bản debug và APK instrumentation đều cài thành công. `spotlessCheck` cũng đạt.

ADB gửi callback lỗi mẫu `fridgewise://reset-password?error_code=otp_expired` vào đúng package debug. Cold start mở `MainActivity` và hiện thông báo link không hợp lệ hoặc hết hạn. Warm start chuyển intent tới activity đang mở, giữ nguyên tiến trình và hiện cùng thông báo. Phép thử này xác nhận xử lý intent và UI lỗi trên điện thoại.

## Ảnh chụp giao diện

1. [Forgot Password](01-forgot-password.png)
2. [Xác nhận yêu cầu và thời gian chờ gửi lại](02-recovery-confirmation.png)
3. [Form New Password](03-reset-password.png)
4. [Thông báo Password Updated](04-password-updated.png)

Ảnh được chụp từ Compose trên thiết bị thật với dữ liệu mẫu. Trạng thái xác nhận và cập nhật thành công do test cung cấp.

## Kiểm thử Supabase đang chờ

Cần môi trường thử nghiệm đã cấu hình redirect và hộp thư của tài khoản được phép đặt lại mật khẩu. Thiết bị thử nghiệm có hai bản FridgeWise cùng nhận scheme recovery. Kiểm tra phiên bản được Android mở khi bấm email thật. Chưa xác nhận email đến, trạng thái hết hạn hoặc đã dùng do Supabase trả về, hay đăng nhập lại với mật khẩu mới.
