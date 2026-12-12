# FW-F16 — Bằng chứng triển khai chi tiết công thức + đối chiếu tủ lạnh

- **Ngày:** 2026-11-30 (smoke chụp lại 2026-12-01 sau khi đổi giao diện khung bo góc + D9)
- **Branch:** `feature/F16-B-recipe-detail-pantry` (trên nền `docs/F16-A-recipe-detail-contract` + merge `develop`)
- **Contract:** [docs/contracts/F16_RECIPE_DETAIL.md](../../contracts/F16_RECIPE_DETAIL.md)
- **Kiểu data access:** chi tiết công thức đọc PostgREST trực tiếp; đối chiếu nguyên liệu qua RPC `public.get_recipe_availability` (SECURITY INVOKER, STABLE, migration `20261201000001_recipe_availability_rpc.sql`).

## 1. Môi trường kiểm chứng

- **Emulator:** `Small_Phone` (API 36), app build debug từ branch này (`:app:installDebug`).
- **Backend:** Express `npm run dev` tại `localhost:3000` (app gọi qua `http://10.0.2.2:3000/api/v1/` cho tủ/settings).
- **Supabase:** project production; migration `20261201000001` đã apply 30/11 qua SQL Editor.
- **Tài khoản:** `test@gmail.com`, vai trò EDITOR của tủ "Ngăn đông".

## 2. Dữ liệu test

Seed 5 lô `foods` với `raw_name = 'F16_SMOKE'` vào tủ "Ngăn đông", khớp nguyên liệu của món "Canh súng cá dứa Vũng Tàu":

| Lô | Số lượng | Trạng thái mong đợi |
|---|---|---|
| Mỡ heo | 150 g | INSUFFICIENT ở khẩu phần lớn |
| Nước me | 100 ml | INSUFFICIENT |
| Bông điên điển | 300 g, hết hạn 29/11 | MISSING + `expired_in_fridge` |
| Tỏi băm | 3 tép (UNKNOWN) | POSSIBLY_AVAILABLE |
| Bột ngọt | 1 gói (UNKNOWN, `is_estimate`) | AVAILABLE |

Cleanup: `DELETE FROM foods WHERE raw_name = 'F16_SMOKE'`. Trước lần chụp 01/12, dữ liệu được dọn và seed lại để Mỡ heo về 150 g.

## 3. Tự động kiểm tra

| Lệnh | Kết quả |
|---|---|
| `supabase/tests/f16_recipe_availability.sql` (PGlite, T1–T11) | ✅ PASS — toàn bộ assert T1–T11 (`=== SQL EXECUTED OK ===`) |
| `./gradlew.bat :app:testDebugUnitTest --tests "com.fridgewise.app.feature.recipe.*"` | ✅ PASS — recipe package gồm `RecipeDetailViewModelTest` 18 tests (pantry state, debounce, tab, ON_RESUME, clamp) + `F16ScreenshotTest` 7 |
| `./gradlew.bat :app:recordRoborazziDebug --tests "*F16ScreenshotTest"` | ✅ PASS — 7 trạng thái UI |
| `./gradlew.bat :app:spotlessCheck :app:assembleDebug :app:compileDebugAndroidTestKotlin` | ✅ PASS |

Roborazzi `F16ScreenshotTest` (output `ui/`):

| Ảnh | Trạng thái |
|---|---|
| [`ui/ready_need_tab.png`](ui/ready_need_tab.png) | Tab `Cần thêm`: INSUFFICIENT + MISSING + ghi chú |
| [`ui/ready_have_tab.png`](ui/ready_have_tab.png) | Tab `Đang có`: AVAILABLE + POSSIBLY "Chưa rõ định lượng" |
| [`ui/no_active_fridge.png`](ui/no_active_fridge.png) | Không có tủ đang dùng — hiện tất cả nguyên liệu + dòng thông báo |
| [`ui/pantry_error.png`](ui/pantry_error.png) | Lỗi đối chiếu inline + `Thử lại` |
| [`ui/pantry_loading.png`](ui/pantry_loading.png) | Đang đối chiếu tủ lạnh… |
| [`ui/not_found.png`](ui/not_found.png) | Công thức không tồn tại + nút `Quay lại` |
| [`ui/servings_scaled.png`](ui/servings_scaled.png) | Khẩu phần 4 người — số lượng nhân hệ số |

## 4. Smoke test thật và ảnh chụp màn hình

Smoke trên emulator `Small_Phone`, app debug kết nối Supabase production + Express local. Ảnh lưu tại `docs/evidence/f16/smoke/`:

| Ảnh | Nội dung kiểm chứng | Kết quả |
|---|---|---|
| [`01_need_tab_4_servings.png`](smoke/01_need_tab_4_servings.png) | 4 người → tiêu đề "Tủ đã có 3/21", `Đang có (3)` / `Cần thêm (18)`, tab mặc định `Cần thêm`, "Đã chuẩn bị 0/18"; Nước me "Có 100 ml, cần thêm 100 ml"; Bông điên điển "Có trong tủ nhưng đã hết hạn" (E2) | ✅ PASS |
| [`02_have_tab_4_servings.png`](smoke/02_have_tab_4_servings.png) | Bột ngọt `Vừa đủ` (không ghi chú), Tỏi băm "Chưa rõ định lượng" (E3), Mỡ heo 100 g; tab `Đang có` không có nút tick (D9) | ✅ PASS |
| [`03_need_tab_8_servings.png`](smoke/03_need_tab_8_servings.png) | 8 người → số lượng ×2 (200 g, 2 chén, 400 g); Mỡ heo "Có 150 g, cần thêm 50 g" (E4); Nước me "cần thêm 300 ml"; "Tủ đã có 2/21", `Đang có (2)` / `Cần thêm (19)`; tick Đường → "Đã chuẩn bị 1/19" (D9) | ✅ PASS |
| [`04_after_consume_need_tab.png`](smoke/04_after_consume_need_tab.png) | Dùng hết 150 g Mỡ heo qua F23-B "Đã dùng → Dùng hết" → mở lại món → Mỡ heo nằm ở `Cần thêm` "Chưa có trong tủ", "Tủ đã có 2/21" (E9, khớp DB) | ✅ PASS |
| [`05_offline_pantry_error.png`](smoke/05_offline_pantry_error.png) | Bật airplane mode + resume app → refresh `ON_RESUME` → món vẫn hiển thị, lỗi inline "Không thể đối chiếu tủ lạnh." + `Thử lại`, mọi dòng tick được, tiêu đề "Đã chuẩn bị 0/21" (E7) | ✅ PASS |
| [`06_online_retry_ok.png`](smoke/06_online_retry_ok.png) | Có mạng lại, bấm `Thử lại` → `Đang có (2)` / `Cần thêm (19)` | ✅ PASS |
| [`07_offline_detail_error.png`](smoke/07_offline_detail_error.png) | Mở món khi mất mạng → toàn màn "Không thể kết nối mạng. Kiểm tra kết nối rồi thử lại." + `Thử lại` / `Quay lại` | ✅ PASS |
| [`08_after_relogin.png`](smoke/08_after_relogin.png) (E8) | Đăng xuất (Tài khoản → Đăng xuất) rồi đăng nhập lại `test@gmail.com` → mở lại món: 4 người, "Tủ đã có 2/21", Đang có (2) / Cần thêm (19) — khớp DB sau bước 04 | ✅ PASS |
| [`09_prep_and_steps_boxes.png`](smoke/09_prep_and_steps_boxes.png) | Khung `Sơ chế` và `Hướng dẫn` bo góc có icon + nút thu gọn; mỗi bước hướng dẫn nằm trong ô riêng có số thứ tự (theo `assets/10`) | ✅ PASS |
| [`10_steps_end_and_serving.png`](smoke/10_steps_end_and_serving.png) | Bước cuối (11) và khung `Thưởng thức` cùng kiểu | ✅ PASS |
| [`11_sections_collapsed.png`](smoke/11_sections_collapsed.png) | Bấm nút ⌄ thu gọn `Hướng dẫn` và `Thưởng thức`; `Sơ chế` vẫn mở | ✅ PASS |
| [`12_have_tab_no_tick.png`](smoke/12_have_tab_no_tick.png) | Tab `Đang có`: Bột ngọt `Vừa đủ`, Tỏi băm "Chưa rõ định lượng", không có nút tick (D9); tiêu đề "Tủ đã có 2/21" | ✅ PASS |

## 5. Ghi chú

- Stepper khẩu phần giới hạn `1..max(20, baseServings)`; số lượng hiển thị nhân hệ số `servings/baseServings` qua `IngredientQuantityFormatter` (kiểu Việt Nam, tối đa 2 số lẻ, dấu phẩy).
- Định lượng `is_estimate`/`quantity_num = null` hiển thị `Vừa đủ`; đơn vị `pcs` hiển thị `cái`.
- Lỗi availability không chặn màn chi tiết (non-fatal); lỗi `UNAUTHORIZED` ánh xạ thông báo đăng nhập lại.
- Giao diện: các phần Nguyên liệu / Sơ chế / Hướng dẫn / Thưởng thức là khung bo góc có icon và nút thu gọn; mỗi bước hướng dẫn nằm trong ô riêng (theo `assets/09`, `assets/10`).
- D9: chỉ nguyên liệu ở tab `Cần thêm` được tick; tiêu đề hiện "Tủ đã có x/tổng", tab `Cần thêm` hiện "Đã chuẩn bị x/số thiếu".
