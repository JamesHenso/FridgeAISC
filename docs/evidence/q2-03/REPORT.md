# FW-Q2-03 — Bằng chứng (Dataset công thức & ảnh)

- **Ngày:** 2026-11-28 · **Môi trường:** Supabase project FridgeWise (production, ap-southeast-1)
- **Cách chạy:** Supabase Dashboard → SQL Editor, tài khoản thành viên org (role *Developer*), chỉ chạy `SELECT`.
- **Truy vấn:** [`supabase/tests/q2_03_recipe_dataset_checks.sql`](../../../supabase/tests/q2_03_recipe_dataset_checks.sql) (truy vấn 1). Tài liệu dataset: [`docs/RECIPE_DATASET.md`](../../RECIPE_DATASET.md).

## 1. Kết quả truy vấn 1 (37 dòng, nguyên văn, theo cột `ord`)

| section | metric | value |
|---|---|---|
| 1 recipes | Tổng số món | 218 |
| 1 recipes | Số category khác nhau | 12 |
| 1 recipes | Số method khác nhau | 11 |
| 1 recipes | Số cặp (category, method) | 102 |
| 1 recipes | Món thiếu image_url | 0 |
| 1 recipes | Món thiếu mô tả | 2 |
| 1 recipes | Món có video | 205 |
| 1 recipes | category/method có khoảng trắng thừa | 0 |
| 1 recipes | Tên món trùng (không phân biệt hoa thường) | 0 |
| 2 recipe_details | Tổng số dòng | 218 |
| 2 recipe_details | Món thiếu recipe_details | 0 |
| 2 recipe_details | instructions rỗng | 0 |
| 2 recipe_details | Số bước trung bình | 3.4 |
| 2 recipe_details | preparation rỗng | 0 |
| 2 recipe_details | Thiếu servings | 5 |
| 2 recipe_details | Thiếu time_minutes | 2 |
| 2 recipe_details | Độ khó (Dễ / Trung bình / Khó) | 210 / 8 / 0 |
| 3 recipe_ingredients | Tổng số dòng | 3059 |
| 3 recipe_ingredients | Món không có nguyên liệu | 0 |
| 3 recipe_ingredients | Nguyên liệu / món (min / trung bình / max) | 4 / 14.0 / 29 |
| 3 recipe_ingredients | conversion_status (EXACT / ESTIMATED / UNKNOWN) | 765 / 89 / 2205 |
| 3 recipe_ingredients | Định lượng "tùy ý" (is_estimate) | 1584 |
| 3 recipe_ingredients | Không có định lượng nào (quantity_text & quantity_num NULL) | 1584 |
| 3 recipe_ingredients | Trỏ tới ingredient đã tắt (is_active = false) | 0 |
| 4 ingredients | Tổng số nguyên liệu | 1385 |
| 4 ingredients | Đang active | 1385 |
| 4 ingredients | Số category nguyên liệu | 25 |
| 4 ingredients | Không món nào dùng | 797 |
| 4 ingredients | Thiếu image_url | 353 |
| 4 ingredients | base_unit (g / ml / pcs) | 1166 / 185 / 34 |
| 4 ingredients | Alias (ingredient_aliases) | 397 |
| 4 ingredients | Quy đổi đơn vị (unit_conversions) | 16 |
| 5 media | Số host ảnh công thức khác nhau | 1 |
| 5 media | Host ảnh nhiều nhất | monngonmoingay.com (218 món) |
| 5 media | Ảnh không phải https | 0 |
| 5 reuse | Lượt yêu thích (favorites) | 0 |
| 5 reuse | Món được ít nhất 1 người yêu thích | 0 |

Khớp con số trong `supabase/README.md` (1.385 ingredients, 397 aliases, 16 unit conversions, 218 recipes, 218 recipe_details, 3.059 recipe_ingredients) và contract F20 §2.

Truy vấn phụ (cùng ngày, chỉ đọc) — tên các món thiếu dữ liệu:

- Thiếu mô tả: *Lẩu lươn kèo nèo vị thái*, *Canh chua bồn bồn vị thái*.
- Thiếu khẩu phần: *Tôm Chiên Xốt Mayo*, *Sườn nướng xốt gấc*, *Đậu hủ kho nấm rơm*, *Salad bò đậu rồng*, *Bò cuộn lá rong biển*.
- Thiếu thời gian: *Chả giò chiên*, *Miến trộn hải sản*.

## 2. Kiểm tra link ảnh

Tải đủ 218 `recipes.image_url` (HTTP GET, đọc kích thước từ header ảnh). Cách làm lại: [`docs/RECIPE_DATASET.md` §7](../../RECIPE_DATASET.md).

| Chỉ số | Kết quả |
|---|---|
| Tải được với URL đang lưu trong DB | **215 / 218** |
| Tải được sau khi đổi sang dạng NFD | 3 / 3 còn lại (tổng 218 ảnh tồn tại trên trang nguồn) |
| Định dạng | 156 JPEG, 62 PNG |
| Chiều rộng min / trung vị / max | 300 / 305 / 2.750 px |
| Ảnh rộng < 400 px | 125 |
| Dung lượng min / trung vị / max · tổng | 4 KB / 17 KB / 1.349 KB · ~30 MB |
| Chỉ tải được với URL dạng NFD | 3 (`Cá-cơm-than-chiên-cà-ri-1.jpg`, `Canh-cá-khoai-lá-giang-1.png`, `Tôm-xốt-mayo.jpg`) — dạng NFC đang lưu trả 404 |

## 3. Truy vết acceptance criteria (SCRUM-36)

| AC | Đáp ứng |
|---|---|
| Có code/test hoặc tài liệu kỹ thuật được review | `docs/RECIPE_DATASET.md` + SQL kiểm tra `supabase/tests/q2_03_recipe_dataset_checks.sql` (chờ review trên PR) |
| Được ít nhất một feature khác tái sử dụng | F15 (tìm kiếm), F20 (danh mục), F18 (chi tiết) đang đọc dataset; evidence F20-C chạy thật 218 món |
| Evidence chạy thật và PR link | Mục 1–2 (chạy trên production 2026-11-28); PR: xem mô tả PR |

## 4. Chưa làm / cần nhóm quyết

- Pipeline `data/` (`import_catalog.py`, CSV) chưa có trong repo → chưa kiểm chứng được bước tạo lại từ đầu.
- Ảnh: giữ link nguồn hay chuyển Supabase Storage; sửa 3 URL NFD (cần quyền ghi + nhóm duyệt) — xem `docs/RECIPE_DATASET.md` §8.
