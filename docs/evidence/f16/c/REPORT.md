# FW-F16-C — Chi tiết công thức: tests, edge cases & demo

**Người thực hiện:** Đặng Quang Huy (24120322) · Sprint FW-W3 · 2026-12-04
**Nhánh:** `feature/FW-F16-C-recipe-detail-tests-demo`
**Môi trường:** emulator-5554 (AVD Small_Phone, system image android-37.2 google_apis_playstore_ps16k x86_64), backend Express `npm run dev` tại `:3000`, Supabase project thật, tài khoản test `t***@gmail.com`.

## Công thức & dữ liệu cố định

Công thức **"Miến gà trộn"** (`00c96c89-cbe0-4c78-9e17-838eb97e013b`, 12 dòng nguyên liệu, khẩu phần gốc 2) — chọn deterministic từ DB vì có ≥4 dòng `qty_base` số (7 dòng) + 4 dòng `is_estimate`.

| Ký hiệu | Dòng | Cần (1×) | Lô gieo vào tủ tạm | Kỳ vọng |
|---|---|---|---|---|
| A | Thịt gà luộc | 200 g | 250 g (unit `g`) | AVAILABLE; 2× → INSUFFICIENT thiếu 150 |
| B | Cà rốt | 50 g | 20 g (unit `g`) | INSUFFICIENT thiếu 30 |
| C | Khô bò | 50 g | 60 g, hết hạn hôm qua | MISSING + `expired_in_fridge=true` |
| D | Dưa leo | 50 g | 1 bó (không quy đổi → `qty_base` null) | POSSIBLY_AVAILABLE |
| E6 | Miến | 80 g | 100 g **không** `ingredient_id` | vẫn MISSING (khớp theo `ingredient_id`) |

Mọi ghi chỉ vào tủ tạm (`F16 QA <rand>`) và tủ tạm thứ hai (E5) — cả hai xóa trong `finally`, tủ đang dùng khôi phục.

## Kết quả

| Case | Nội dung | Kết quả |
|---|---|---|
| H1 | Tủ rỗng → fridge_status OK, cả 12 dòng MISSING; `getRecipeDetail` khớp DB (tên, servings=2, 12 dòng, quantity/unit, 1 bước hướng dẫn) | PASS |
| H2 | A 250≥200 → AVAILABLE; B 20<50 → INSUFFICIENT `missing_qty_base=30` | PASS |
| H3 | `p_servings=4` (×2): A required=400 missing=150 → INSUFFICIENT; B required=100 missing=80 | PASS |
| E1 | Lô C hết hạn → MISSING + `expired_in_fridge=true` | PASS |
| E2 | Lô D đơn vị không quy đổi → POSSIBLY_AVAILABLE | PASS |
| E3 | B dùng hết (CONSUME 20) → về MISSING; gieo lại → INSUFFICIENT | PASS |
| E4 | `servings=0` → `RecipeDetailError.InvalidServings`; recipe uuid lạ → `NotFound`; RPC `p_fridge_id` lạ → 400 `FORBIDDEN` | PASS |
| E5 | Lô A 500 g trong tủ tạm thứ hai không cộng vào (`available_qty_base` vẫn 250) | PASS |
| E6 | Lô "Miến" nhập tay không `ingredient_id` → không tính (giới hạn đã biết) | PASS |
| UI | "Tủ đã có 2/12", tab "Đang có (2)"/"Cần thêm (10)"; B "Có 20 g, cần thêm 30 g"; C "Có trong tủ nhưng đã hết hạn"; D "Chưa rõ định lượng" ở tab Đang có; stepper +1 → "3 người", HAVE=1/NEED=11 (A lật tab); tick chỉ ở NEED → "Đã chuẩn bị 1/11" | PASS |

Chạy: `adb shell am instrument -w -e f16Live true -e class …RecipeDetailLiveTest` → **OK (1 test, 36.0s)**. Logcat: [LIVE_TEST.txt](LIVE_TEST.txt).

## Smoke API (scenario `recipe-detail`, feature F16)

[SMOKE_RECIPE_DETAIL.md](SMOKE_RECIPE_DETAIL.md) — 5/5 PASS: recipe+details non-empty; 12 dòng / 7 số; `servings=4` → `required_qty_base` ×2 đúng 7 dòng; `p_servings=0` → 400 `INVALID_SERVINGS`; recipe uuid lạ → 400 `RECIPE_NOT_FOUND`. Full suite: [../../q3-03/SMOKE_LOG.md](../../q3-03/SMOKE_LOG.md) — 34/34 PASS.

## Screenshots

| File | Mô tả |
|---|---|
| f16c-01-detail-need.png | Chi tiết "Miến gà trộn" từ UI test (đầu trang, trước khi cuộn) |
| f16c-02-detail-have.png | Thẻ Nguyên liệu: "Tủ đã có 2/12", stepper 2 người, tab Đang có (2) đang chọn |
| f16c-03-servings-3.png | Sau stepper +1: "3 người", "Tủ đã có 1/12", Đang có (1)/Cần thêm (11) |
| f16c-04-need-ticked.png | Tab Cần thêm: "Đã chuẩn bị 1/11"; Khô bò "Có trong tủ nhưng đã hết hạn"; Mè rang "Chưa có trong tủ"; Cà rốt đã tick (xanh) |
| f16c-05-online-pantry.png | Tủ thật "Ngăn đông": "Tủ đã có 0/12", Cần thêm (12) |
| f16c-06-pantry-error-offline.png | Mất mạng (biểu tượng máy bay trên status bar): "Không thể đối chiếu tủ lạnh." + "Thử lại", nội dung món + số lượng vẫn hiển thị |
| f16c-07-offline-detail-error.png | Mở lại chi tiết khi offline: lỗi toàn trang "Không thể kết nối mạng. Kiểm tra kết nối rồi thử lại." + nút Thử lại |
| f16c-08-pantry-recovered.png | Sau khi bật lại mạng + Thử lại: pantry Ready trở lại (Tủ đã có 0/12) |

## Bugs & phát hiện

- **Không có bug sản phẩm.** Hành vi khớp contract F16 (D1–D9) và SQL RPC.
- Giới hạn đã biết (ghi nhận trong E6, không sửa): món nhập tay không `ingredient_id` không bao giờ khớp dòng công thức; thêm từ catalog F21 thì khớp.
- Test-only note: các testTag trong row ingredient nằm trong unmerged semantics tree (row có `clickable` merge semantics) — lookup cần `useUnmergedTree = true`.
- `cmd connectivity airplane-mode enable` **không** ngắt mạng trên emulator này (WiFi "AndroidWifi" vẫn CONNECTED); demo offline dùng `svc wifi disable` + `svc data disable`.
