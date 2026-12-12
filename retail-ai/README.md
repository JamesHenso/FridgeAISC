# Retail AI: phía siêu thị

Backend cho siêu thị: dữ liệu gốc và luồng xử lý hàng cận hạn. Chưa có giao diện.

```
quét kho → lô cận hạn → nhân viên nhập giá mới → chọn mẫu → hệ thống điền 8 ô
→ kiểm tra → (tùy chọn) AI chỉnh format → người nhận duyệt
```

App không gợi ý giá: giá mới do siêu thị quyết định, nhập khi tạo bài. Không
có gì được tự đăng lên mạng.

Mọi lệnh chạy từ thư mục gốc repo:

```bash
PYTHONPATH=retail-ai/src python3 -m retail_ai <lệnh> [--as-of YYYY-MM-DD]
```

`--as-of` là "hôm nay" dùng để tính số ngày còn lại; bỏ trống là ngày thật.

## Dữ liệu

3 bảng gốc ở `retail-ai/data/winmart/seed/`, khớp với schema Supabase dự kiến:

| Bảng | Trường | Nguồn |
|---|---|---|
| `stores.csv` | `ma_cn, ten_cn, dia_chi` | Crawl từ winmart.vn |
| `products.csv` | `ma_sp, ten, danh_muc, don_vi, thoi_han_sd, gia_niem_yet, anh` | Crawl; `ten` (đã làm sạch), `don_vi`, `thoi_han_sd` lấy từ `config/winmart_product_details.csv` (ước lượng, đã rà từng sản phẩm) |
| `lots.csv` | `ma_lo, ma_sp, ma_cn, so_luong, han_dung, gia_goc` | Mô phỏng cho demo; thực tế nhân viên nhập |

Bài viết được lưu ở `seed/posts.json` (sau này là bảng `retail_posts`). Chỉ
`src/retail_ai/store.py` biết dữ liệu nằm ở file, nên chuyển sang Supabase chỉ
cần thay module này.

Thư mục `data/winmart/` là nội dung crawl từ bên thứ ba, nằm ngoài git (repo
công khai). Ảnh được gửi riêng bằng file zip.

### Tạo dữ liệu

```bash
python3 -m retail_ai crawl-winmart     # vài phút: chi nhánh, sản phẩm, giá, ảnh
python3 -m retail_ai pack-images       # WebP, xóa nền trắng, nén -> data/share/winmart_images.zip
python3 -m retail_ai simulate-lots     # sinh 3 bảng trong seed/ với lô demo theo hôm nay
```

- Chi nhánh, danh mục, số sản phẩm mỗi danh mục và mã sản phẩm loại bỏ:
  `config/winmart.json`.
- Tỉ lệ lô hết hạn/cận hạn và số lượng theo danh mục: `config/lot_simulation.json`.
- Sản phẩm crawl mới phải được thêm vào `config/winmart_product_details.csv`
  trước khi mô phỏng.
- Chạy lại `simulate-lots` trước mỗi buổi demo để hạn dùng tính theo ngày đó.
  Lệnh này xóa `posts.json` vì bài cũ trỏ tới lô không còn.
- Người nhận ảnh giải nén zip vào `retail-ai/data/winmart/`.

## Luồng xử lý

```bash
python3 -m retail_ai scan [--store 1531] [--all]        # lô theo trạng thái; lô nào cần tạo bài
python3 -m retail_ai add-lot --product 10053358 --store 1531 --quantity 5 --expiry 2026-12-14 [--price 99000]
python3 -m retail_ai list-formats                        # các mẫu bài
python3 -m retail_ai create-post --lot L0002 --new-price 25000 [--format gs25] [--style "ngắn gọn"]
python3 -m retail_ai revise-post --post <id> --message "vui hơn" [--version 1]
python3 -m retail_ai approve-post --post <id> [--version 1] [--by "Tên người duyệt"]
python3 -m retail_ai list-posts
```

- **Trạng thái lô:** đã hết hạn, hết hạn hôm nay, cận hạn (còn 1–3 ngày, đổi ở
  `near_expiry_days` trong `config/post_writer.json`), còn hạn. Chỉ lô hết hạn
  hôm nay hoặc cận hạn và còn hàng mới tạo bài được.
- **Nhập lô:** giá gốc tự lấy từ giá niêm yết của sản phẩm nếu không ghi `--price`.
- **Giá mới:** phải lớn hơn 0 và thấp hơn giá gốc. Mỗi lô chỉ có một bài đang chờ duyệt.
- **8 ô dữ liệu:** `{ten} {gia_goc} {gia_moi} {giam} {hsd} {so_luong} {cua_hang} {dia_chi}`.
  Bắt buộc có `{ten} {gia_moi} {hsd} {dia_chi}`.
- **Kiểm tra:** không có số tự gõ, không ô lạ, không từ cấm (`banned_phrases`),
  không tên chuỗi khác. AI (nếu bật) soát thêm các khẳng định không có nguồn.
  Bài lỗi được viết lại tối đa `max_rewrites` lần.
- **Duyệt:** kiểm tra lại lô ngay lúc duyệt; số lượng hoặc hạn dùng đã đổi thì
  phải tạo bài mới.
- **Mẫu bài:** `config/store_formats.json` (mượn giọng văn, không ghi tên chuỗi).

### AI chỉnh format (tùy chọn)

Dùng khi siêu thị hoặc ban tổ chức muốn đổi format. Chép `retail-ai/.env.example`
thành `retail-ai/.env`, điền `AI_PROVIDER`, `AI_API_KEY`, `AI_BASE_URL`,
`AI_MODEL` (dịch vụ dạng OpenAI như Vilao dùng `AI_PROVIDER=other`). File `.env`
không được đưa lên git. Không có key thì dùng mẫu có sẵn, chỉ hiểu "ngắn gọn",
"vui vẻ", "mặc định".

AI không tự gõ số: nó viết `{gia_moi}`, `{hsd}`... và hệ thống điền từ dữ liệu.

## Tests

```bash
PYTHONPATH=retail-ai/src python3 -m unittest discover -s retail-ai/tests -v
```
