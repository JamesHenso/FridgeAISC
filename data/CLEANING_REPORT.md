# Báo cáo Làm sạch Dữ liệu Catalog (Phase 2 — Bản chốt)

> **Trạng thái:** Đã cập nhật toàn bộ quyết định **DE-1..DE-3**, **PD-1..PD-3** và sửa bug case-sensitivity `M` vs `m`. Tất cả kiểm chứng toàn vẹn (`PK`, `UNIQUE`, `FK`, `CHECK`) đã pass trên tập CSV sạch tại `data/cleaned/`. **11 file CSV gốc (`data/*_rows.csv`) giữ nguyên 100% không chỉnh sửa.**

---

## 1. Đối soát số dòng Trước / Sau (khớp 100% với `data/cleaned/*.csv`)

| Bảng / Output | Raw CSV | Staging sạch (`data/cleaned/`) | Thay đổi & Ghi chú |
|---|---:|---:|---|
| `ingredients.csv` | 1.409 | 1,385 | Loại bỏ `33` dòng rác `Cần rà soát` (**DE-3**); thêm `9` nguyên liệu thực bị thiếu từ lỗi unaccent (**DE-1**); `base_unit`: `g=1,166`, `ml=185`, `pcs=34` |
| `ingredient_aliases.csv` | — | 397 | Seed an toàn từ biến thể tên sạch & chuẩn hóa tên thương hiệu |
| `unit_conversions.csv` | — | 16 | Phân biệt hoa/thường `M` (`15 ml`) vs `m` (`5 ml`), `chén = 200 ml` (`ESTIMATED`), bỏ các đơn vị biến thiên (`bó/nhánh/tép/lá/lát/miếng/viên/cây`) về `UNKNOWN` (**PD-3**) |
| `recipes.csv` | 218 | 218 | Bỏ `like_count`; decode HTML `110` món; `video_provider = NULL` ở `13` món trống `video_id` |
| `recipe_details.csv` | 218 | 218 | Bỏ `video_id` lặp; `servings=0 -> NULL` (`5`); `time='' -> NULL` (`2`); xóa rác HTML `servingText` (`3`); `instructions` → `jsonb` bước |
| `recipe_ingredients.csv` | 3.214 | 3,059 | `is_estimate`: `false=1,475`, `true=1,584` • `conversion_status`: **`EXACT=765`**, **`ESTIMATED=89`**, **`UNKNOWN=2,205`** (tổng = `3,059`) |

---

## 2. Tổng hợp các xử lý chính đã áp dụng

1. **Sửa bug `M` vs `m` (nghiêm trọng):** Tách biệt hoa/thường cả trong `unit_conversions.csv` (`uuid5` theo `btrim(from_unit)`) lẫn lookup (`M` = `15 ml` cho `51` dòng `ml`, `m` = `5 ml` cho `22` dòng `ml`).
2. **Xử lý `33` dòng `Cần rà soát` & `32` tham chiếu (**DE-3, PD-2**):**
   - `2` dòng trang trí (`Trang trí: ngò rí`, `Trang trí: ớt sừng thái sợi`) remap sang `Ngò rí` và `Ớt sừng`.
   - `1` dòng ghép (`Bơ đậu phộng, chanh, nước mắm`) tách thành `3` dòng nguyên liệu (`Bơ đậu phộng mịn`, `Chanh`, `Nước mắm`).
   - `29` tham chiếu gợi ý bữa ăn/tráng miệng/vật dụng bị loại khỏi `recipe_ingredients.csv`; toàn bộ `33` dòng rác `Cần rà soát` được loại khỏi `ingredients.csv` sạch (giữ log truy vết tại `review_rows_excluded_or_remapped.csv`).
3. **2 UUID `Hạt nêm` & Ký tự đặc biệt (**PD-1**):**
   - Tách rõ `c57ea2a4-...` → **`Hạt nêm heo`** (`100` refs) và `e8b805b4-...` → **`Hạt nêm nấm / chung`** (`33` refs).
   - Làm sạch `7` tên nguyên liệu chứa `®`/`“ ”`/`*`/`\u200b` và chuẩn hóa NFC cho `8` nguyên liệu + `18` dòng `RecipeIngredient`.
4. **46 dòng lỗi FK do trùng bỏ dấu (`unaccent` collision) (**DE-1**):**
   - Tạo `9` nguyên liệu thiếu (`Đậu xanh`, `Đậu trắng`, `Đậu ngự`, `Đậu bo`, `Đậu cô ve`, `Dâu tây`, `Dưa kiệu`, `Dưa chuột muối chua`, `Gia vị lẩu bò`).
   - Remap `43` dòng về nguyên liệu đúng; tách `2` dòng chuỗi gia vị ghép; loại `1` mảnh vụn `giã nát)` và gộp thành `Tương hột (giã nát)`.
5. **Đơn vị `unit = 'l'`, phân số & khử trùng lặp (**PD-3**):**
   - Sửa `20/20` dòng `unit = 'l'` sang `lá` / `lát` (không phải `lít`); parse `115/116` dòng phân số/hỗn số (1 dòng `'1/2'` bị loại là mảnh vỡ trùng `'giã nát)'` của `'tương hột (giã nát)'`).
   - Khử `131` dòng trùng lặp dư thừa (`97` dòng nhóm toàn estimate + `34` dòng nhóm mixed).
6. **Chuẩn hóa 23 asset icons & `recipe_details` (**DE-2**):**
   - Chuẩn hóa `23` dòng (thuộc 2 path non-ASCII/gạch ngang: `/assets/bap%2C%20chan_gio.webp` → `/assets/bap_chan_gio.webp`, `/assets/thit-heo.webp` → `/assets/thit_heo.webp`).
   - `instructions` tách bước (phân bố số bước: `{1: 32, 2: 50, 3: 47, 4: 41, 5: 21, 6: 13, 7: 4, 8: 5, 9: 3, 11: 1, 20: 1}`), xóa `3` rác HTML ở `serving_text`.

---

## 3. Kiểm chứng ràng buộc Schema (`docs/DATA_MODEL.md`)

- `0` duplicate PK trên tất cả `6` bảng sạch (`ingredients`, `ingredient_aliases`, `unit_conversions`, `recipes`, `recipe_details`, `recipe_ingredients`).
- `0` duplicate unique key (`slug`, `(ingredient_id, search_text)`, `(ingredient_id, btrim(from_unit), to_base_unit)`).
- `0` orphan FK trên `recipe_details`, `recipe_ingredients`, `ingredient_aliases`.
- `100%` dòng `recipe_ingredients` thỏa mãn `CHECK ((qty_base IS NULL) = (base_unit IS NULL))`, `CHECK ((conversion_status = 'UNKNOWN') = (qty_base IS NULL))`, `CHECK (NOT is_estimate OR (quantity_num IS NULL AND qty_base IS NULL))`.

## 4. File log truy vết tại `data/cleaned/`
- `uuid_remap_ingredients.csv` (`45` dòng)
- `review_rows_excluded_or_remapped.csv` (`32` dòng)
- `dedup_recipe_ingredients_log.csv` (`131` dòng)
- `fk_mismatches_detected.csv` (`46` dòng)
- `unclassified_or_anomalous_log.csv` (`33` dòng)
