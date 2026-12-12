# F16 — Chi tiết công thức & đối chiếu tủ lạnh (hướng dẫn sử dụng)

## Mở chi tiết món ăn

Từ tab **Công thức**: tìm kiếm hoặc chọn danh mục, rồi chạm vào thẻ món. Trang chi tiết hiển thị ảnh, danh mục/cách nấu, mô tả, khẩu phần gốc — thời gian — độ khó, nguyên liệu, sơ chế, hướng dẫn và cách thưởng thức.

## Đổi khẩu phần

Dùng stepper **− / +** trong thẻ Nguyên liệu. Số lượng mỗi dòng được nhân theo tỉ lệ `khẩu phần chọn / khẩu phần gốc` (hiển thị tối đa 2 số lẻ, dấu phẩy). Việc đối chiếu tủ cũng tính lại theo khẩu phần đã chọn.

## Đối chiếu tủ lạnh

Nếu bạn đang dùng một tủ, app gọi RPC `get_recipe_availability` để chia nguyên liệu vào 2 tab:

- **Đang có (n)** — tủ đủ lượng (AVAILABLE) hoặc có nhưng không đổi được đơn vị (POSSIBLY_AVAILABLE, ghi chú *"Chưa rõ định lượng"*).
- **Cần thêm (n)** — thiếu một phần (INSUFFICIENT, ghi chú *"Có x, cần thêm y"*) hoặc chưa có (MISSING, *"Chưa có trong tủ"*).

Tiêu đề thẻ hiển thị **"Tủ đã có x/tổng"**. Nếu chưa chọn tủ đang dùng, app báo *"Chọn tủ lạnh đang dùng để đối chiếu nguyên liệu"* và chỉ hiển thị danh sách nguyên liệu.

## Các trường hợp đặc biệt

- **Hết hạn:** lô đã quá hạn sử dụng **không** được tính; dòng nguyên liệu báo *"Có trong tủ nhưng đã hết hạn"* và nằm ở tab Cần thêm.
- **Không quy đổi được:** lô ghi theo đơn vị không có quy tắc đổi sang đơn vị gốc (ví dụ "bó") → *"Chưa rõ định lượng"*.
- **Đã dùng hết / đã bỏ đi:** lô không còn ở trạng thái ACTIVE không tính.
- **Nhập tay không gắn nguyên liệu:** món thêm thủ công không chọn nguyên liệu từ danh mục sẽ **không** khớp dòng công thức (khớp theo `ingredient_id`, không khớp theo tên). Thêm từ danh mục nguyên liệu thì khớp.

## Đánh dấu đã chuẩn bị

Ở tab **Cần thêm**, chạm vòng tròn bên phải từng dòng để tick "đã chuẩn bị" — tiến độ hiển thị **"Đã chuẩn bị x/n"**. Tab Đang có không có tick. Dấu tick chỉ lưu cục bộ phiên hiện tại.

## Mất mạng

- Mở chi tiết khi offline → trang lỗi *"Không thể kết nối mạng. Kiểm tra kết nối rồi thử lại."* + nút **Thử lại**; bật mạng rồi bấm Thử lại là vào được.
- Đang xem mà mất mạng → nội dung món vẫn hiển thị, phần đối chiếu tủ báo *"Không thể đối chiếu tủ lạnh."* + **Thử lại**.
