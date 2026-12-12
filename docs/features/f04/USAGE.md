# F04 · Hồ sơ cá nhân & Đăng xuất — Hướng dẫn sử dụng

## Xem hồ sơ

Vào tab **Tài khoản** (biểu tượng người ở thanh dưới). Màn hình hiển thị:

- **Avatar**: ảnh đại diện hoặc chữ cái đầu tên/email (xem mục Avatar bên dưới).
- **Họ tên** và **email** đăng nhập.
- **Tủ đang dùng**: mô tả tủ lạnh đang hoạt động, ví dụ "Ngăn đông · 2 tủ".
- Các mục: **Thông tin cá nhân**, **Đổi mật khẩu** (chỉ với tài khoản email/mật khẩu), **Quản lý tủ lạnh**, **Đăng xuất**.

Màn hình tự tải lại mỗi khi quay về (onResume), nên tên mới sẽ hiện ngay sau khi sửa.

## Sửa họ tên

**Tài khoản → Thông tin cá nhân** → nhập tên → **Lưu**.

- Tên được chuẩn hóa tự động: cắt khoảng trắng đầu/cuối và gộp khoảng trắng giữa các từ (`"  Huy   Đặng "` → `"Huy Đặng"`).
- Tên trống → lỗi **"Vui lòng nhập họ tên"**, nút Lưu tắt.
- Quá 50 ký tự → lỗi **"Tối đa 50 ký tự"**.
- Hỗ trợ tiếng Việt có dấu.

## Avatar

Avatar **chỉ hiển thị**, không upload ảnh trong app. Thứ tự ưu tiên:

1. `profiles.avatar_url` (do backend/trigger gán nếu có)
2. `avatar_url` trong user metadata
3. `picture` (tài khoản Google)
4. Nếu không có → **chữ cái đầu** của tên, hoặc của email nếu tên trống.

## Đổi mật khẩu

**Tài khoản → Đổi mật khẩu** → nhập **mật khẩu hiện tại**, **mật khẩu mới**, **xác nhận mật khẩu mới** → **Cập nhật**. Thành công sẽ có snackbar thông báo.

- Sai mật khẩu hiện tại → lỗi **"Mật khẩu không đúng"** ngay ở ô hiện tại; dữ liệu đã nhập giữ nguyên.
- Mật khẩu mới trùng mật khẩu hiện tại → lỗi "mật khẩu mới phải khác mật khẩu hiện tại".
- Xác nhận không khớp → lỗi ở ô xác nhận.
- Tài khoản đăng nhập bằng Google (không có mật khẩu) sẽ **không thấy** mục này.

## Đăng xuất

**Tài khoản → Đăng xuất** → xác nhận trong dialog → app về màn **Đăng nhập**. Nhấn Back ở màn Đăng nhập sẽ thoát app, không quay lại màn Tài khoản.

- Đăng xuất luôn xóa phiên trên máy, kể cả khi **mất mạng/chế độ máy bay** hoặc server lỗi — vẫn về màn Đăng nhập bình thường.
- Sau khi đăng xuất, mở lại app vẫn ở màn Đăng nhập.

## Khi mất mạng / lỗi tải hồ sơ

- Lỗi tải hồ sơ → banner lỗi + nút **Thử lại**; nút Đăng xuất vẫn bấm được.
- Lỗi tải thông tin tủ → mục Quản lý tủ lạnh hiện mô tả mặc định, không chặn các mục khác.
- Nếu phiên hết hạn (401) → thông báo + nút **Đăng nhập lại**.
