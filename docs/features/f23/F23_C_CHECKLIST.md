# FW-F23-C — Checklist kiểm thử tích hợp, edge case và demo

> **Jira:** SCRUM-59 · **Sprint:** FW-W3 · **Phụ thuộc:** FW-F23-B (PR #46, đã merge; migration `20261130000001` đã chạy trên Supabase)
>
> Contract: [F23_FOOD_DETAIL_EDIT.md](../../contracts/F23_FOOD_DETAIL_EDIT.md) · Bằng chứng: [REPORT.md](../../evidence/f23/REPORT.md#fw-f23-c--kiểm-thử-tích-hợp-trên-dữ-liệu-thật)

| Tiêu chí (Jira) | Trạng thái | Bằng chứng |
|---|---|---|
| Ít nhất 1 happy-path test | PASS | `FoodDetailLiveTest`: mở chi tiết từ Dashboard → sửa HSD → Đã dùng 1 → Sửa số lượng lên 4 → Bỏ đi (Hết hạn); server: sửa giá khi lô còn nguyên |
| Ít nhất 2 negative/edge test | PASS (8) | Server: idempotency cùng key, `IDEMPOTENCY_KEY_CONFLICT`, `PRICE_LOCKED`, `INSUFFICIENT_STOCK`, `FOOD_NOT_ACTIVE` cho cả 2 RPC. Client: dùng quá lượng còn (E3), sửa số lượng về 0 (D4/E7) |
| Minh chứng chạy thật (emulator/API) + screenshot | PASS | Emulator `Medium_Phone_API_37.0`, Supabase production, tủ tạm tự xóa sau test; 8 ảnh trong `docs/evidence/f23/c/` |
| Nhất quán dashboard & event log | PASS | Ledger đúng 4 event (PURCHASE, CONSUME, ADJUSTMENT_IN, DISCARD) + `settled_value_vnd = price_vnd`; quay lại Dashboard thì lô đã bỏ đi biến mất |
| Sửa lỗi | PASS | 3 lỗi UI do test phát hiện, sửa theo design đã duyệt (bên dưới) |
| Android build, JVM test, lint | PASS | `spotlessCheck lintDebug testDebugUnitTest assembleDebug` — 400/400 JVM test |
| Không hardcode secrets | PASS | Test dùng phiên đăng nhập sẵn trên thiết bị + publishable key trong `local.properties`; không có service-role |
| Review PR | PENDING | Gửi link PR lên Discord `pr-review` |

## Lỗi phát hiện và đã sửa

Design duyệt trước khi code: [F23-C — Sửa lỗi UI Chi tiết lô](https://claude.ai/artifact/MM92g5xJKaiHZTNrw3De55).

| # | Lỗi | Sửa |
|---|---|---|
| 1 | Nút Xác nhận vẫn bật khi nhập quá lượng còn hoặc sửa về 0 (trái E3/E7 — contract yêu cầu khóa nút); lỗi chỉ hiện sau khi bấm | Sheet gọi `stockMutationRequest()` (hàm thuần tách từ `ChangeFoodStockUseCase.toRequest`) mỗi lần gõ: số sai ⇒ hộp lỗi đỏ "Chỉ còn 4 hộp — nhập tối đa 4", nút xám bị khóa. Sửa về 0 ⇒ hộp gợi ý với 2 nút *Đã dùng hết N* / *Bỏ đi lô này*. "Không có thay đổi" chỉ khóa nút, không báo lỗi |
| 2 | Thẻ tóm tắt lô ghi "Đã dùng 4 hộp" cho lô chỉ dùng 1 rồi bỏ 4 (tính `initial − qty`) | `lotSummary()` cộng từ ledger: "Đã bỏ đi 4 hộp", "Đã dùng 1 hộp · Sửa số lượng +1 hộp", "Bỏ đi lúc HH:mm dd/MM · Hết hạn". Lô còn: "Đã dùng" chỉ tính `CONSUME` |
| 3 | Lô đã bỏ đi vẫn hiện chip "Dùng hôm nay" và chip HSD màu cảnh báo | Chip góc trên theo trạng thái: "Đã bỏ đi" (đỏ) / "Đã dùng hết" (xanh); chip số lượng/HSD/giá chuyển xám; banner "Lô đã rời khỏi tủ · chỉ xem, không sửa được" |

Giới hạn: thẻ tóm tắt cộng từ 20 event mới nhất màn chi tiết tải (D10); lô có hơn 20 thao tác có thể thiếu phần cũ.

## Cách chạy lại

Thiết bị đã đăng nhập tài khoản test, backend chạy ở host (`cd backend; npm run dev`):

```bash
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e f23Live true \
  -e class com.fridgewise.app.feature.inventory.FoodDetailLiveTest \
  com.fridgewise.app.test/androidx.test.runner.AndroidJUnitRunner
# ảnh: adb exec-out run-as com.fridgewise.app cat files/f23-ui-evidence/<tên>.png
```

Không có `f23Live=true` thì test tự bỏ qua (CI và `connectedDebugAndroidTest` thường không bị ảnh hưởng). Dùng `am instrument` thay cho `connectedDebugAndroidTest` để Gradle không gỡ app (mất phiên đăng nhập) sau khi chạy.

## Truy vết test case (contract §4.2, §7)

- §7.6 (2)–(4), E3 server, E4/E5 (idempotency), Q1 (`PRICE_LOCKED`), Q2 (`FOOD_NOT_ACTIVE`): `FoodDetailLiveTest.serverRules`.
- §7.7, E2, E3/E7 client, D10: `FoodDetailLiveTest.uiSmoke`.
- Lỗi 2: `LotSummaryTest` (4 test). E3 message: `FoodDetailUseCasesTest`, `FoodDetailViewModelTest`.
- §7.6 (1), (5) vẫn chạy bằng [`f23_food_detail_checks.sql`](../../../supabase/tests/f23_food_detail_checks.sql) / RLS hiện có, không lặp lại ở đây.
