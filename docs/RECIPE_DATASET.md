# Dataset công thức & ảnh — FridgeWise (FW-Q2-03)

> **Jira:** SCRUM-36 · **Sprint:** FW-W2 · **Trạng thái:** mô tả dataset đang chạy trên Supabase production, số liệu đo ngày **2026-11-28** bằng [`supabase/tests/q2_03_recipe_dataset_checks.sql`](../supabase/tests/q2_03_recipe_dataset_checks.sql) (chỉ đọc). Bằng chứng: [`docs/evidence/q2-03/REPORT.md`](evidence/q2-03/REPORT.md).

## 1. Nguồn dữ liệu

- Công thức được nhóm crawl từ **[monngonmoingay.com](https://monngonmoingay.com/)** ("365+ Món Ngon Mỗi Ngày"), làm sạch rồi nạp vào Supabase bằng pipeline `data/import_catalog.py` (CSV `data/cleaned/*.csv` hoặc `data/cleaned/seed_catalog.sql`) — xem [`supabase/README.md`](../supabase/README.md) §2.
- Thư mục `data/` bị `.gitignore` nên **pipeline chưa có trong repo** (đang ở máy người nạp dữ liệu). Dataset vẫn dùng được bình thường vì đã nằm trên Supabase; chỉ việc **tạo lại từ đầu** cần pipeline đó (§7).
- Nội dung và ảnh thuộc bản quyền của monngonmoingay.com; app chỉ hiển thị theo link gốc (§5), không copy ảnh vào `res/`.
- **Phạm vi sử dụng:** dataset chỉ dùng cho đồ án học tập FridgeWise, **không thương mại**, không phân phối lại dữ liệu hay ảnh. Nếu sản phẩm ra ngoài phạm vi này thì phải xin phép trang nguồn hoặc thay dữ liệu.

## 2. Các bảng và quan hệ

```mermaid
erDiagram
  recipes ||--|| recipe_details : "1:1"
  recipes ||--o{ recipe_ingredients : "1:N"
  ingredients ||--o{ recipe_ingredients : "1:N"
  ingredients ||--o{ ingredient_aliases : "1:N"
  ingredients ||--o{ unit_conversions : "1:N (hoặc NULL = quy đổi chung)"
  recipes ||--o{ favorites : "N:M với profiles"
```

| Bảng | Vai trò | Ghi chú |
|---|---|---|
| `recipes` | Thông tin chính: `name`, `slug`, `category`, `method`, `description`, `image_url`, `video_id` | `search_text` sinh bằng trigger (không dấu, gồm tên + cách nấu) cho F15 |
| `recipe_details` | 1:1 với món: `servings`, `time_minutes`, `difficulty`, `preparation`, `instructions` (jsonb mảng bước) | |
| `recipe_ingredients` | Nguyên liệu của từng món, giữ nguyên văn (`name`, `quantity_text`, `unit_text`) + bản chuẩn hóa (`quantity_num`, `qty_base`, `base_unit`, `conversion_status`) | `ingredient_id` trỏ tới catalog chuẩn; `is_estimate = true` khi định lượng "tùy ý/vừa đủ" |
| `ingredients` | Catalog nguyên liệu chuẩn: `name`, `category`, `base_unit` (`g`/`ml`/`pcs`), `pcs_to_gram`, `image_url` | Dùng chung cho tồn kho (`foods.ingredient_id`) và đối chiếu công thức |
| `ingredient_aliases` | Tên gọi khác của nguyên liệu (biến thể trong công thức, từ đồng nghĩa OCR, tên thường gọi) | Phục vụ mapping khi nhập kho/OCR |
| `unit_conversions` | Quy đổi đơn vị → `g`/`ml`/`pcs` | Có cả `M = 15 ml` (muỗng canh) và `m = 5 ml` (muỗng cà phê) |

Toàn bộ là **catalog chỉ đọc** với client: RLS cho role `authenticated` `SELECT`, không có quyền ghi.

## 3. Số liệu hiện tại (2026-11-28)

### 3.1. Công thức

| Chỉ số | Giá trị |
|---|---:|
| Tổng số món | **218** |
| Danh mục (`category`) / cách nấu (`method`) / cặp (category, method) | 12 / 11 / 102 |
| Món có video YouTube | 205 |
| Món có `image_url` | 218 (100%) |
| Ảnh tải được với URL đang lưu | **215 / 218** (3 chỉ tải được ở dạng NFD, §5) |
| Món thiếu mô tả | 2 |
| Tên món trùng, category/method có khoảng trắng thừa | 0 / 0 |
| `recipe_details` | 218 (đủ 1:1), 0 món thiếu bước nấu, trung bình **3,4 bước** |
| Thiếu `servings` / thiếu `time_minutes` | 5 / 2 |
| Độ khó Dễ / Trung bình / Khó | 210 / 8 / 0 |

Danh mục và số món mỗi danh mục: xem [`contracts/F20_RECIPE_CATEGORIES.md`](contracts/F20_RECIPE_CATEGORIES.md) §2 (khớp số liệu đo lại hôm nay).

### 3.2. Nguyên liệu của công thức

| Chỉ số | Giá trị |
|---|---:|
| Tổng dòng `recipe_ingredients` | **3.059** |
| Món không có nguyên liệu | 0 |
| Nguyên liệu / món (min / trung bình / max) | 4 / 14,0 / 29 |
| Quy đổi được sang đơn vị chuẩn: EXACT / ESTIMATED / UNKNOWN | 765 / 89 / **2.205** |
| Định lượng "tùy ý" (`is_estimate`, không có số lượng) | 1.584 |
| Trỏ tới nguyên liệu đã tắt | 0 |

### 3.3. Catalog nguyên liệu

| Chỉ số | Giá trị |
|---|---:|
| Nguyên liệu | **1.385** (100% active), 25 nhóm |
| Nhóm lớn nhất | Rau & quả dùng nấu ăn (257), Gia vị & nước chấm (187), Bún, mì & phở (168), Cá & hải sản (122) |
| Không món nào dùng | 797 (catalog dùng chung cho nhập kho, không chỉ cho công thức) |
| Thiếu ảnh | 353 |
| `base_unit` g / ml / pcs | 1.166 / 185 / 34 |
| Alias / quy đổi đơn vị | 397 / 16 |

## 4. Tính năng đang dùng dataset

| Tính năng | Dùng gì | Trạng thái |
|---|---|---|
| F15 Tìm kiếm công thức | `recipes.search_text`, `recipe_details` | Đã merge, chạy thật |
| F20 Danh mục món ăn | `recipes.category`, `method`, `image_url` | Đã merge, chạy thật (evidence F20-C: 218 món, Thịt gà 26) |
| F18 Chi tiết công thức | `recipe_details`, `recipe_ingredients`, `video_id` | Đang dùng trong app |
| F17 Đối chiếu nguyên liệu với tủ, F22 Nấu & trừ kho | `recipe_ingredients.ingredient_id`, `qty_base`, `unit_conversions` | Sắp làm — xem hạn chế §6.1 |
| F21 Yêu thích | `favorites` | Bảng có sẵn, hiện **0** lượt yêu thích |

## 5. Ảnh công thức (media)

- **Lưu trữ hiện tại:** `recipes.image_url` là **link trực tiếp tới monngonmoingay.com** (1 host duy nhất, 100% `https`). App tải bằng Coil (F20-B). **Không** dùng Supabase Storage cho ảnh công thức; bucket duy nhất là `receipts` (ảnh hóa đơn, private).
- **Kiểm tra link (2026-11-28):** **215/218** ảnh tải được với URL đang lưu trong DB; 3 ảnh còn lại chỉ tải được khi đổi URL sang dạng NFD (xem dưới). Tính cả 3 ảnh này thì đủ 218 ảnh (156 JPEG, 62 PNG, tổng ~30 MB).
- **Kích thước:** rộng 300–2.750 px, trung vị **305 px**; **125/218 ảnh < 400 px** (ảnh thumbnail cũ của trang nguồn) → có thể mờ trên card lớn.
- **3 link có tên file tiếng Việt có dấu** (`Cá-cơm-than-chiên-cà-ri-1.jpg`, `Canh-cá-khoai-lá-giang-1.png`, `Tôm-xốt-mayo.jpg`) chỉ tải được khi URL ở **dạng Unicode tách dấu (NFD)**; dạng NFC đang lưu trong DB trả **404** (§6.2).

## 6. Hạn chế đã biết

1. **72% dòng nguyên liệu không quy đổi được** (`UNKNOWN` 2.205/3.059), phần lớn là định lượng "tùy ý" (1.584 dòng không có số lượng). F17/F22 chỉ trừ kho chính xác được với dòng `EXACT`/`ESTIMATED`; dòng `UNKNOWN` cần cho người dùng tự xác nhận lượng (đúng như thiết kế `confirm_cooking`).
2. **3 ảnh không hiện trong app** do khác dạng Unicode (§5). Cách sửa đề xuất: cập nhật thẳng 3 `image_url` trong DB sang dạng percent-encoded của chuỗi NFD, qua một migration/data fix được nhóm duyệt. **Không** chuẩn hóa NFD ở client vì có thể làm hỏng các URL khác mà trang nguồn lưu tên file dạng NFC.
3. **Dữ liệu chi tiết thiếu ít:** 2 món thiếu mô tả, 5 món thiếu khẩu phần, 2 món thiếu thời gian — UI phải hiển thị được khi trường này `NULL` (F15/F18 đã xử lý).
4. **Phụ thuộc trang nguồn:** nếu monngonmoingay.com đổi/xóa ảnh thì app mất ảnh; ảnh nhỏ (§5).

## 7. Tạo lại & kiểm tra

- **Kiểm tra lại số liệu:** chạy truy vấn 1 trong [`supabase/tests/q2_03_recipe_dataset_checks.sql`](../supabase/tests/q2_03_recipe_dataset_checks.sql) trên SQL Editor (chỉ `SELECT`, an toàn trên production) và so với §3. Kết quả có cột thứ tự cố định nên so từng dòng được với [REPORT](evidence/q2-03/REPORT.md).
- **Kiểm tra lại link ảnh:** chạy truy vấn 2 → *Download CSV* → với mỗi `image_url` gửi `GET` (theo redirect, timeout ~15 s), ghi mã HTTP, `Content-Type` và kích thước ảnh đọc từ header file. URL nào trả `404` thì thử lại sau khi chuẩn hóa phần tên file sang Unicode NFD rồi percent-encode; URL tải được ở bước này là URL cần sửa trong DB (§6.2). Không cần thư viện ngoài: Python `urllib` + đọc vài byte đầu file PNG/JPEG là đủ.
- **Tạo lại từ đầu** (môi trường mới): cần pipeline `data/` (`import_catalog.py --verify-docker` / `--supabase-rest --apply`) — **chưa có trong repo**, xem §8.

## 8. Việc cần nhóm quyết

1. **Đưa pipeline `data/` vào repo** (hoặc nơi lưu chung) để ai cũng tạo lại được dataset; hiện chỉ một máy có.
2. **Ảnh công thức:** giữ link monngonmoingay.com hay chuyển sang Supabase Storage (bucket public mới, ~30 MB, nằm trong 1 GB free)? Chuyển thì ổn định và tự chọn được kích thước, nhưng cần migration tạo bucket và vướng bản quyền ảnh của trang nguồn.
3. **Sửa 3 URL ảnh NFD** (§6.2) bằng data fix trong DB, không xử lý ở client.
