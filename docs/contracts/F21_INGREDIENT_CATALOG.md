# FW-F21-B/C — Danh mục nguyên liệu

FW-F21-B thuộc sprint FW-W1. FW-F21-C thuộc sprint FW-W2 và kiểm thử bản triển khai FW-F21-B. Người phụ trách là Võ Ngọc Cường (24120275).

## Luồng Android

Người dùng mở **Thực phẩm → Danh mục nguyên liệu**, tìm tên chuẩn hóa hoặc bí danh và chọn một kết quả để xem ảnh, nhóm và đơn vị gợi ý. Từ chi tiết, người dùng có thể mở biểu mẫu **Thêm vào tủ lạnh** hoặc mở **Công thức liên quan** và chọn một món để xem chi tiết.

Biểu mẫu điền nguyên liệu đã chọn, lấy tủ đang dùng theo luồng cài đặt hiện có và yêu cầu số lượng, đơn vị, vị trí bảo quản. Số lượng phải dương và đúng giới hạn `numeric(14,4)`. Người dùng có thể nhập dấu phẩy hoặc dấu chấm thập phân. Sau khi lưu thành công, app quay về tab Thực phẩm và tải lại kho.

## Hợp đồng Supabase

| Thao tác | Nguồn và điều kiện |
|---|---|
| Tìm kiếm | `ingredients` với `is_active = true`. Đọc `id,name,category,image_url,base_unit`. So khớp chuỗi con trên `search_text` hoặc bí danh được duyệt trong `ingredient_aliases`. Android bỏ dấu, đổi `đ/Đ` thành `d`, chuẩn hóa khoảng trắng và xử lý ký tự tìm kiếm theo nghĩa đen. Truy vấn rỗng mở danh mục. |
| Chi tiết và đơn vị | Tra nguyên liệu còn hoạt động theo UUID. Đọc `unit_conversions` có `to_base_unit` tương ứng và `ingredient_id` bằng UUID đã chọn hoặc `NULL` (quy tắc toàn cục). Đơn vị cơ sở đứng đầu, tiếp theo là đơn vị riêng rồi đơn vị chung. Giữ riêng `M` và `m`. |
| Hình ảnh | Dùng URL HTTPS hợp lệ từ `image_url`. Giá trị cũ dạng `/assets/<mã>.webp` là mã minh họa nhóm. Android nhận diện mã này và dùng ảnh WebP hoặc biểu tượng có sẵn trong ứng dụng. Cà chua có minh họa riêng. Ảnh trống, mã chưa nhận diện hoặc URL lỗi dùng hình thay thế. |
| Công thức liên quan | Đọc `recipes(id,name,image_url)`, lọc quan hệ `recipe_ingredients` theo UUID nguyên liệu. Dùng UUID công thức để mở luồng Recipe Detail hiện có. |
| Thêm thực phẩm | Gọi `add_manual_food(p_fridge_id,p_payload,p_idempotency_key)`. Payload gồm `ingredient_id,name,qty_display,unit_display,location`. Khi thành công, RPC trả `food_id`; cơ sở dữ liệu ghi lô và sự kiện `PURCHASE`. |

Danh mục và công thức dùng thứ tự `name ASC, id ASC`, đọc 30 dòng mỗi trang và lấy thêm một dòng để xác định có trang kế tiếp. Các truy vấn đọc dùng khóa publishable và JWT của phiên hiện tại. RLS giới hạn đọc catalog cho người dùng đã xác thực. RPC kiểm tra vai trò `OWNER` hoặc `EDITOR`. `VIEWER` vẫn có thể tra danh mục. Luồng sử dụng schema, migration và RPC hiện có.

Khi gửi lại cùng biểu mẫu, app tái sử dụng khóa idempotency cho cùng dữ liệu. Cơ sở dữ liệu quyết định kết quả quy đổi, quyền ghi và tính nhất quán. Đăng nhập lại tạo graph và ViewModel mới. Kho đã lưu được đọc lại từ Supabase.

## Trạng thái và lỗi

- Đang tải, danh sách rỗng và lỗi hiển thị riêng. Thử lại giữ từ khóa và trang cần tải. Lỗi phân trang giữ các kết quả trước đó, trừ trường hợp từ chối truy cập.
- Khi phiên không còn hợp lệ, app hiển thị **Đăng nhập lại**. Lỗi quyền tủ và lỗi dữ liệu có thông báo riêng. Lỗi mạng khi lưu cho phép thử lại.
- Số lượng không hợp lệ được chặn trước khi gọi RPC. Không cho gửi đồng thời khi yêu cầu lưu đang xử lý.

## Kiểm thử và checklist

Kết quả thực tế và các mục bàn giao nằm trong [báo cáo FW-F21-B/C](../evidence/f21c/REPORT.md).

1. Dùng tài khoản thử nghiệm đã xác thực, mở danh mục, tìm tên có dấu và không dấu, rồi đối chiếu một kết quả khớp bí danh.
2. Mở chi tiết để kiểm tra ảnh và đơn vị. Xem danh sách món liên quan, mở chi tiết món rồi quay lại.
3. Trong tủ thử nghiệm với quyền `OWNER` hoặc `EDITOR`, thử số lượng không hợp lệ rồi lưu một lô hợp lệ. Xác minh lô có mặt sau khi làm mới và sau khi đăng nhập lại.
4. Kiểm tra truy vấn không khớp, mất mạng và thử lại. Kiểm tra tài khoản `VIEWER` bị chặn ghi và phiên hết hạn được dẫn về đăng nhập.
5. Lưu ảnh và log đã loại bỏ thông tin tài khoản. Chạy kiểm thử hồi quy và gửi PR để được duyệt.

Ca `IngredientCatalogWriteLiveTest` chỉ chạy khi truyền `-e f21LiveWrite true` trên điện thoại thử nghiệm đã đăng nhập. Ca này tạo một tủ riêng, thao tác lưu qua giao diện, đối chiếu lô và sự kiện `PURCHASE` qua Supabase, rồi trả lại tủ đang chọn và xóa tủ do chính ca kiểm thử tạo.
