# FW-F02-B/C — Bằng chứng chạy thật (Đăng ký)

![Demo đăng ký](demo-sign-up.gif)

- **Ngày:** 2026-11-20 · **Thiết bị:** Android Emulator `Medium_Phone_API_37.0`
- **Backend:** Supabase project FridgeWise (`main` / production), Auth Email bật, **Confirm email bật**
- **Client:** publishable key trong `local.properties` (gitignored); không dùng service-role key
- Email test là email của thành viên nhóm, đã được che trong mọi ảnh.

| # | Kịch bản (contract §3) | Kết quả | Ảnh |
|---|---|---|---|
| 1 | Màn đăng nhập có lối vào "Đăng ký" | ✅ | [01-sign-in-link.png](01-sign-in-link.png) |
| 2 | Validation client (E3/E5/E6): lỗi dưới từng ô, không gọi mạng; nút bị khóa khi chưa tick điều khoản | ✅ | [02-validation-errors.png](02-validation-errors.png) |
| 3 | Happy path khi Confirm email bật → màn "Kiểm tra email của bạn" | ✅ | [03-check-email.png](03-check-email.png) |
| 4 | Trigger `handle_new_user()` tạo `profiles.name`, `user_settings.active_fridge_id`, tủ "Tu test F02" với role `OWNER` (DB1) | ✅ | [04-supabase-rows.png](04-supabase-rows.png) |
| 5 | E2: đăng ký lại cùng email → cùng màn "Kiểm tra email", không tiết lộ email đã tồn tại | ✅ | [05-duplicate-email.png](05-duplicate-email.png) |
| 6 | E7: chế độ máy bay → "Không có kết nối. Thử lại.", giữ nguyên dữ liệu form | ✅ | [06-offline.png](06-offline.png) |

## FW-F02-C — Test tích hợp UI trên emulator (2026-11-20)

`./gradlew connectedDebugAndroidTest` trên `Medium_Phone_API_37.0`: **14/14 PASS** (8 test mới trong `SignUpFlowTest`, 6 test cũ của F15/Foundation vẫn xanh).

> Ảnh 1–6 và `demo-sign-up.gif` ở trên chụp **giao diện trước redesign** (5 ô nhập, tiếng Việt). Giao diện hiện tại xem mục *Chạy lại sau redesign* bên dưới.

## FW-F02-C — Chạy lại sau redesign Auth (PR #32), 2026-11-28

Form đăng ký còn 3 ô (`Full Name`, `Email`, `Password`) + checkbox điều khoản; tên tủ đầu tiên tự sinh `"Tủ lạnh của <tên>"` (contract D3 đã cập nhật ở #32). `SignUpFlowTest` được viết lại theo form mới, lấy chuỗi mong đợi từ `R.string` để không phụ thuộc ngôn ngữ.

- `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug`: **PASS** (JDK 25 của Android Studio, target 21).
- `./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.SignUpFlowTest` trên `Medium_Phone_API_37.0` (API 37): **8/8 PASS**.
- Chạy app debug thật trên emulator (không gửi request đăng ký nào tới Supabase — email trong ảnh là `@example.com`, case mất mạng chỉ bấm sau khi xác nhận emulator đã offline):

| # | Kịch bản | Kết quả | Ảnh |
|---|---|---|---|
| 7 | Màn "Create Account" mới; nút Sign Up bị khóa khi chưa tick điều khoản (E6) | ✅ | [f02c-07-sign-up-redesign.png](f02c-07-sign-up-redesign.png) |
| 8 | Validation client: thiếu tên, email sai, mật khẩu 7 ký tự → lỗi dưới từng ô, không gọi mạng (E3/E4) | ✅ | [f02c-08-validation-errors.png](f02c-08-validation-errors.png) |
| 9 | E7: chế độ máy bay → banner "No internet connection" + Dismiss, giữ nguyên dữ liệu form | ✅ | [f02c-09-offline.png](f02c-09-offline.png) |

Chưa chạy lại: happy path đăng ký thật và E2 trên Supabase (cần email test của thành viên org — nhóm chưa chốt tài khoản test chung).

| Test (`SignUpFlowTest`, bản 2026-11-28) | Loại | Contract |
|---|---|---|
| `happyPath_confirmEmailEnabled_showsCheckEmailScreenWithDefaultFridgeName` | Happy path | §3.1 bước 7, D3 (tên tủ tự sinh), request đã chuẩn hóa (trim, lowercase) |
| `happyPath_sessionReturned_ensuresFridgeAndLeavesScreen` | Happy path | §3.1 bước 6, D6 |
| `negative_invalidForm_showsFieldErrorsWithoutCallingSupabase` | Negative | E3, E4 — không gọi Supabase |
| `negative_e1_emailAlreadyRegistered_showsEmailFieldError` | Negative | E1 |
| `negative_e7_offline_showsRetryMessageAndKeepsInput` | Negative | E7 |
| `negative_e8_rateLimited_showsWaitMessage` | Negative | E8 |
| `edge_e6_submitDisabledUntilTermsAccepted` | Edge | E6 |
| `edge_passwordVisibilityToggle` | Edge | §6 nút Hiện/Ẩn |

## Phát hiện cần nhóm xử lý (ngoài phạm vi code F02)

1. **Site URL chưa cấu hình.** Link xác nhận trong email chuyển hướng về `http://localhost:3000` → trên điện thoại hiện `ERR_CONNECTION_REFUSED`. Cần đặt Site URL/Redirect URL (vd. deep link `fridgewise://auth-callback`) trong Supabase → Authentication → URL Configuration, kèm intent-filter trên Android (task riêng).
2. **Đăng ký lại cùng email làm mất hiệu lực link cũ.** Supabase gửi email mới mỗi lần; người dùng phải bấm link trong email **mới nhất**.
3. **Google provider đang tắt** trên project → nút Google ở màn đăng ký chưa dùng được.
4. Request đăng ký mất ~10–30 giây vì Supabase gửi email đồng bộ (SMTP mặc định).
5. **(2026-11-28) Chuỗi giao diện Auth đang là tiếng Anh** sau redesign #32 (`res/values/strings.xml`: "Create Account", "Sign Up", "No internet connection…"), trong khi `CLAUDE.md` yêu cầu tiếng Việt trước. Cần nhóm quyết định giữ tiếng Anh hay dịch lại; test F02-C đọc chuỗi từ `R.string` nên không phải sửa khi đổi ngôn ngữ.

## Dọn dữ liệu test

`fridges.owner_id` là `ON DELETE RESTRICT`, nên phải xóa tủ trước khi xóa user. Người có quyền admin chạy trong SQL Editor (thay email test):

```sql
begin;
delete from public.fridges
where owner_id = (select id from auth.users where email = '<email-test>');
delete from auth.users where email = '<email-test>';
commit;
```
