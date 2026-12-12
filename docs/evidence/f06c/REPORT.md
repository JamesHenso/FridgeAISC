# FW-F06-C — Báo cáo kiểm thử tích hợp, edge cases và demo

- **Ngày:** 2026-11-30 · **Branch:** `feature/F06-C-fridge-integration-tests` (từ `develop` 3df9041, đã gồm F06-B)
- **Môi trường:** Express local (`npm run dev`) + Supabase production; emulator `Small_Phone`.
- **Tài khoản:** 2 tài khoản test (OWNER, MEMBER), email/mật khẩu chỉ truyền qua biến môi trường, không có trong file nào của repo hay evidence.
- **Ma trận test và hướng dẫn chạy lại:** [`docs/plans/FW-F06-A-fridge-management-contract.md`](../../plans/FW-F06-A-fridge-management-contract.md) §8.

## 1. Test live API (Express + Supabase thật) — 11/11 PASS

File: `backend/test/live/f06.live.test.ts` (`npm run test:live`, bỏ qua khi thiếu `F06_LIVE=1`). Log từng request (đã che email, không có token): [`api_live_log.md`](api_live_log.md).

| Bước | Nội dung | Kết quả |
|---|---|---|
| S1 | Lưu lại tủ đang dùng ban đầu của 2 tài khoản | PASS |
| S2 | OWNER tạo tủ tạm → `201`; RPC `create_fridge` gọi lại cùng khóa trả cùng `fridge_id` | PASS (xem §4) |
| S3 | Trùng tên khác hoa thường → `409`; tên rỗng → `400`; thiếu `Idempotency-Key` → `400` | PASS |
| S4 | Đổi tên → `200`, danh sách hiện tên mới | PASS |
| S5 | Chọn làm tủ hiện tại → `200`; đọc lại `/settings` và `user_settings` vẫn đúng | PASS |
| S6 | MEMBER chưa tham gia chọn tủ đó → `403`; ghi thẳng PostgREST bị RLS chặn | PASS |
| S7 | `fridge_id` sai định dạng → `400`; UUID không tồn tại → `404` | PASS |
| S8 | MEMBER tham gia bằng mã mời (chữ thường, có khoảng trắng) → `JOINED`; lần 2 → `ALREADY_MEMBER`; mã sai → `400` | PASS |
| S9 | MEMBER đổi tên → `403`; gọi thẳng PostgREST cập nhật 0 dòng, tên không đổi | PASS |
| S10 | MEMBER chọn tủ sau khi tham gia → `200` | PASS |
| S11 | Không có / sai token → `401` | PASS |
| Dọn dẹp | Trả lại tủ đang dùng ban đầu của MEMBER và OWNER; xóa 2 tủ tạm (`204`); danh sách không còn tủ tạm | PASS |

## 2. Android unit test — 5 ca mới

`FridgeManagementViewModelTest` (17 → 22 ca, đều PASS):

| Ca | Nội dung |
|---|---|
| (a) | Mở màn khôi phục đúng `active_fridge_id` đã lưu |
| (b) | Chuyển tủ lỗi mạng → giữ tủ cũ, báo lỗi |
| (c) | Đổi tên bị `403` → sheet vẫn mở với lỗi, danh sách không đổi |
| (d) | Đổi tên trùng (`409`) → lỗi inline |
| (e) | Chọn lại tủ đang dùng → không gọi API |

**Sửa hành vi:** trước đây khi đổi tên bị `403`, app đóng sheet và chỉ hiện snackbar. Giờ sheet giữ nguyên kèm lỗi (`FridgeManagementViewModel`), vẫn tải lại danh sách để đồng bộ vai trò.

## 3. Smoke test trên emulator (dữ liệu thật)

Ảnh trong [`smoke/`](smoke/), logcat đã lọc (không có token/mật khẩu/email): [`smoke/logcat.txt`](smoke/logcat.txt).

| Bước | Ảnh | Kết quả |
|---|---|---|
| Danh sách tủ của OWNER | `01_list.png` | PASS |
| Tạo "F06-C demo" từ ô *Tạo tủ mới* → xuất hiện và thành tủ đang dùng | `02_create_sheet.png`, `03_created.png` | PASS |
| Đổi tên qua sheet chi tiết | `04_details_sheet.png`, `05_renamed.png` | PASS |
| Chuyển sang tủ khác | `06_switched.png` | PASS |
| Tắt hẳn app rồi mở lại → vẫn đúng tủ vừa chọn (màn Tủ lạnh và Tài khoản) | `07_relaunch.png`, `07b_fridge_tab.png`, `08_account_active.png` | PASS |
| Đăng xuất, đăng nhập MEMBER, mở Quản lý tủ | `09_logout_dialog.png`, `10_member_login.png`, `11_member_mgmt.png` | PASS |
| Tab *Được chia sẻ* của MEMBER | `12_member_shared_tab.png` | MEMBER chưa được chia sẻ tủ nào nên **chưa kiểm sheet chỉ xem trên máy**; quyền thành viên đã được kiểm ở live S6/S9 và VM test (c) |

Dọn dẹp sau smoke: đã xóa tủ "F06-C demo" và trả OWNER về tủ đang dùng ban đầu.

## 4. Lỗi / hạn chế phát hiện

- **`POST /fridges` gửi lại cùng `Idempotency-Key` trả `409` thay vì trả lại tủ đã tạo** (live S2). Nguyên nhân: `FridgeService.createFridge` kiểm tra trùng tên trước khi gọi RPC; RPC `create_fridge` vẫn idempotent. Chưa sửa vì cần đưa kiểm tra trùng tên vào RPC (migration). Ghi ở hợp đồng F06 §8.4.

## 5. Quality gate

| Lệnh | Kết quả |
|---|---|
| `.\gradlew.bat spotlessCheck lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest` | PASS |
| `npm run typecheck`, `npm run lint`, `npm test` (42 PASS, test live bị bỏ qua đúng thiết kế), `npm run build` | PASS |
| `npm run format:check` | Báo lỗi trên 23 file có sẵn không liên quan, do máy checkout CRLF trong khi `.prettierrc` yêu cầu LF; file mới/sửa của F06-C đều đạt Prettier |
| Quét secret trên file thay đổi + evidence (`eyJ`, mật khẩu test, email test, `service_role`) | 0 kết quả |
