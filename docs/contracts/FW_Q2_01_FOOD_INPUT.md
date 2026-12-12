# FW-Q2-01 — Trường nhập thực phẩm dùng chung

Android đặt validator trong `domain.validation.FoodInputValidation` và ba Compose field trong `ui.components.FoodInputFields.kt`. Form tự giữ giá trị thô và gọi validator trước khi lưu. Mỗi Compose field nhận giá trị, callback, trạng thái enabled và lỗi có kiểu `FoodFieldError`. Kết quả `Valid(null)` biểu thị trường tùy chọn để trống.

| Trường | Quy tắc | Giá trị gửi đi |
|---|---|---|
| Đơn vị | Cắt khoảng trắng ở đầu/cuối, chuẩn hóa các đơn vị thông dụng như `KG` → `kg` và `lit` → `lít`. Giữ `M` và `m` phân biệt để đối chiếu muỗng canh và muỗng cà phê. Chấp nhận đơn vị tùy chỉnh như `hộp giấy` và báo lỗi cho ký tự điều khiển bên trong. | `unit_display` là chuỗi. Quy đổi sang đơn vị gốc do RPC xử lý. |
| Ngày | Kiểm tra ngày lịch thật với năm bốn chữ số. Mặc định nhận ISO `yyyy-MM-dd`. Form người dùng xác định rõ thứ tự ngày/tháng/năm và bật hỗ trợ dạng `d/M/yyyy`. Ngày quá khứ hợp lệ. | `LocalDate` ghi thành `yyyy-MM-dd`, không kèm múi giờ. |
| Giá | Nhận số nguyên VND từ 0 đến giới hạn `bigint`. Cho phép nhóm nghìn bằng dấu chấm hoặc khoảng trắng, cùng hậu tố VND/VNĐ/₫/đ. Dấu phẩy, nhóm sai, số âm và số thập phân báo lỗi. | `Long` dưới dạng số nguyên JSON. |

## Tích hợp

- Inventory → **Thêm thực phẩm** dùng cả ba validator và Compose field. `OWNER` và `EDITOR` có thể thêm. Tên, số lượng và đơn vị là bắt buộc. Hạn sử dụng và tổng giá tùy chọn. Luồng này dùng vị trí `FRIDGE` và thời điểm nhập mặc định của RPC. Màn hình tải lại kho sau khi lưu.
- F23 → **Chi tiết thực phẩm** dùng cùng validator và Compose field khi sửa giá. Luồng sửa hạn dùng tiếp tục lấy `LocalDate` từ DatePicker.
- Khi thử lại với cùng payload đã chuẩn hóa trong cùng form, ViewModel dùng lại idempotency key. Quyền ghi và việc ghi nhận lô/sự kiện nằm ở RPC. Xem [hợp đồng API](../API_CONTRACTS.md#3-quy-ước-transport-và-dto).
- Luồng OCR có thể gọi trực tiếp các validator. Với ngày dạng dấu gạch chéo có thứ tự chưa xác định, giữ giá trị thô để người dùng xác nhận. Chỉ bật `allowVietnameseFormat` khi nguồn xác định thứ tự ngày/tháng/năm. Ngày trên hóa đơn và hạn dùng cần được ánh xạ theo ý nghĩa của trường nguồn.
