# FW-F23-B — Bằng chứng (Chi tiết và chỉnh sửa lô)

- **Ngày:** 2026-11-30 · **Thiết bị:** emulator `Medium_Phone_API_37.0` (1080×2400), bản debug.
- **Dữ liệu:** tài khoản test thật trên Supabase production, tủ "Tủ chính 2551" (6 lô). Express backend chạy local (`npm run dev`) cho `/fridges` và `/settings` mà Dashboard F05 cần.
- **Phạm vi chụp:** chỉ mở màn và các sheet, **không** bấm Lưu/Xác nhận để không đổi dữ liệu chung. Luồng ghi được kiểm bằng unit test (xem dưới) và sẽ chạy thật sau khi migration `20261130000001` được duyệt.

| Ảnh | Nội dung |
|---|---|
| [f23b-01-dashboard.png](f23b-01-dashboard.png) | Dashboard F05, mỗi thẻ thực phẩm bấm được để mở chi tiết |
| [f23b-02-detail.png](f23b-02-detail.png) | Chi tiết lô (V2): ảnh món lớn trên nền màu, tấm trắng đè lên, chip màu cho số liệu, vòng tròn lượng còn lại, thanh thao tác cố định ở đáy |
| [f23b-02c-detail-info.png](f23b-02c-detail-info.png) | Tab "Thông tin": chấm màu đầu dòng, giá trị sát phải, bấm cả dòng để sửa |
| [f23b-02b-detail-history.png](f23b-02b-detail-history.png) | Tab "Lịch sử" (lô này chưa có sự kiện nên hiện trạng thái rỗng) |
| [f23b-03-stock-sheet.png](f23b-03-stock-sheet.png) | Sheet "Bạn đã dùng bao nhiêu?": tab tối, vòng xem trước lượng còn lại, số to gõ được, thanh trượt, nút −1/+1/Một nửa/Dùng hết |
| [f23b-03b-recount-sheet.png](f23b-03b-recount-sheet.png) | Cùng sheet mở từ nút bút: "Trong tủ còn bao nhiêu?", chế độ sửa số lượng |
| [f23b-04-discard-sheet.png](f23b-04-discard-sheet.png) | Sheet "Vì sao bỏ đi?": dòng chọn có emoji và nút tròn, hộp cảnh báo, nút "Bỏ đi 5 kg" |
| [f23b-05-expiry-sheet.png](f23b-05-expiry-sheet.png) | Sheet hạn sử dụng (giữ bản V1) |
| [f23b-06-category-sheet.png](f23b-06-category-sheet.png) | Sheet nhóm, danh sách từ `ingredients.category` (giữ bản V1) |
| [f23b-07-location-sheet.png](f23b-07-location-sheet.png) | Sheet vị trí, 3 ô chọn (giữ bản V1) |

**Tham khảo UI (góp ý review PR #46, nguồn ScreensDesign):** chỉ lấy bố cục; màu chủ đạo vẫn Emerald của FridgeWise, không dùng ảnh/icon của các app. Cooklist/Potto — màn chi tiết có ảnh lớn tràn viền và tấm nội dung đè lên; Potto — chip màu pastel, vòng tròn tiến độ, thanh trượt chọn số; NeatEat — thẻ không viền đổ bóng nhẹ, tab, nút chính cố định ở đáy, danh sách dòng chọn. Lô không có ảnh nên dùng emoji chọn theo tên/nhóm món.

## Kiểm thử tự động

`./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` — **BUILD SUCCESSFUL** (JDK 21).

| Lớp test | Số test | Phủ |
|---|---:|---|
| `FoodDetailUseCasesTest` | 9 | §7.2 ngưỡng HSD, §7.3 ánh xạ CONSUME/ADJUSTMENT/DISCARD, E7, E8 (4 chữ số thập phân), E9, khóa giá (Q1) |
| `FoodDetailViewModelTest` | 13 | §7.4: quyền E1/E2, retry cùng khóa E4, khóa mới khi đổi input (D6), E3, E6, E11, bỏ đi chuyển sang chỉ xem, sheet giá/nhóm |
| `FoodDetailDataTest` | 6 | §7.5: decode DTO + 2 RPC, body chỉ chứa khóa đã đổi, map lỗi RPC (`PRICE_LOCKED`, `PGRST202`…) |

## Chưa làm (cập nhật ở F23-C)

- ~~Chạy migration `20261130000001` trên production~~ — đã chạy: `update_food_details` trên production nhận `p_price_vnd` (xác nhận 2026-12-02).
- ~~Smoke test luồng ghi thật (§7.7)~~ — làm ở F23-C, bên dưới.

# FW-F23-C — Kiểm thử tích hợp trên dữ liệu thật

- **Ngày:** 2026-12-02 · **Thiết bị:** emulator `Medium_Phone_API_37.0`, bản debug · **Test:** [`FoodDetailLiveTest`](../../../app/src/androidTest/kotlin/com/fridgewise/app/feature/inventory/FoodDetailLiveTest.kt) — `OK (1 test)`.
- **Dữ liệu:** Supabase production bằng tài khoản test đã đăng nhập. Test tạo tủ tạm "F23 QA <8 ký tự>", thêm 2 lô qua `add_manual_food`, chạy xong thì xóa cả tủ (cascade lô + ledger) và trả lại tủ đang dùng. Log: `serverRules=pass … uiSmoke=pass events=4 status=DISCARDED … temporaryTestFridgeDeleted=true`.
- **Checklist + lỗi đã sửa:** [F23_C_CHECKLIST.md](../../features/f23/F23_C_CHECKLIST.md).

| Ảnh | Nội dung |
|---|---|
| [f23c-01-detail.png](c/f23c-01-detail.png) | Lô mới mở từ Dashboard |
| [f23c-02-expiry-sheet.png](c/f23c-02-expiry-sheet.png) | Sheet HSD trước khi lưu ngày hôm nay |
| [f23c-03-consume-too-much.png](c/f23c-03-consume-too-much.png) | E3: nhập 9 khi còn 4 — lỗi hiện ngay, nút Xác nhận bị khóa |
| [f23c-04-recount-zero.png](c/f23c-04-recount-zero.png) | D4/E7: sửa về 0 — gợi ý *Đã dùng hết 3 hộp* / *Bỏ đi lô này*, nút khóa |
| [f23c-05-discard-confirm.png](c/f23c-05-discard-confirm.png) | Hộp thoại xác nhận bỏ đi (lý do Hết hạn) |
| [f23c-06-discarded-readonly.png](c/f23c-06-discarded-readonly.png) | Lô đã bỏ đi: chip "Đã bỏ đi", chip xám, thẻ "Đã bỏ đi 4 hộp · Đã dùng 1 hộp · Sửa số lượng +1 hộp", chỉ xem |
| [f23c-07-history.png](c/f23c-07-history.png) | Lịch sử 4 sự kiện |
| [f23c-08-dashboard-after.png](c/f23c-08-dashboard-after.png) | Quay lại Dashboard: lô đã bỏ đi không còn trong danh sách |

Ghi chú: snackbar của thao tác trước ("Đã cập nhật số lượng") có thể còn hiện khi chụp ảnh 06 vì snackbar xếp hàng; không ảnh hưởng dữ liệu.
