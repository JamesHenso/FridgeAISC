# FW-F04-C · Báo cáo kiểm thử hồ sơ & đăng xuất

**Ngày chạy:** 2026-12-03 · **Tài khoản:** t***@gmail.com (tài khoản test dùng chung) · **Thiết bị:** emulator-5554 (AVD Small_Phone, system image android-37.2 google_apis_playstore_ps16k x86_64) · **Backend:** `npm run dev` tại `http://localhost:3000/api/v1`, Supabase project thật.

Tất cả test ghi/thay đổi dữ liệu đều khôi phục giá trị gốc trong `finally` và xác nhận lại sau khi khôi phục.

## 1. Android live instrumentation test — `ProfileLiveTest`

File: `app/src/androidTest/kotlin/com/fridgewise/app/feature/profile/ProfileLiveTest.kt`.
Opt-in qua instrumentation args `f04Email` / `f04Password` (Assume skip khi thiếu); tự đăng nhập qua `SupabaseClientProvider` + repository thật.

Lệnh chạy (giá trị đọc từ `backend/.env`, không echo):

```powershell
.\gradlew.bat connectedDebugAndroidTest `
  -Pandroid.testInstrumentationRunnerArguments.class=com.fridgewise.app.feature.profile.ProfileLiveTest `
  -Pandroid.testInstrumentationRunnerArguments.f04Email=<SMOKE_EMAIL> `
  -Pandroid.testInstrumentationRunnerArguments.f04Password=<SMOKE_PASSWORD>
```

| Case | Nội dung | Kết quả |
|---|---|---|
| L1 | `getProfile` → email khớp, `canChangePassword=true` | PASS |
| L2 | `updateName` "F04C Smoke <rand4>" → đọc lại thấy tên mới; khôi phục tên gốc trong `finally` | PASS |
| L3 | `changePassword(current→temp)`; đăng nhập bằng temp OK, bằng mật khẩu cũ thất bại; `finally` đổi lại mật khẩu gốc + xác nhận đăng nhập gốc | PASS |
| L4 | `changePassword(sai current, …)` → `ProfileError.WrongCurrentPassword`; mật khẩu gốc vẫn đăng nhập được | PASS |
| L5 | `changePassword(current, current)` → `ProfileError.SamePassword` (đúng §3.6 contract) | PASS |
| L6 (EC-2) | Đăng xuất khi offline (tắt wifi/data) → `currentSessionOrNull()==null`, `sessionStatus=NotAuthenticated`; bật lại mạng trong `finally` | PASS |
| L7 | Sau đăng xuất, `getProfile()` → `ProfileError.Unauthorized` (không crash); đăng nhập lại được | PASS |

**Tổng: 7 tests, 0 failures, 0 skipped — 100% pass (17.7s).**
Evidence: [LIVE_TEST.txt](LIVE_TEST.txt) (logcat `F04C_EVIDENCE` + kết quả Gradle), [LOGCAT_F04C.txt](LOGCAT_F04C.txt), [LIVE_TEST_GRADLE.txt](LIVE_TEST_GRADLE.txt).

## 2. Smoke API — scenario `profile` (F04)

`backend/scripts/smoke/scenarios/profile.ts`, chạy qua PostgREST với JWT của user test.

| Step | Nội dung | Kết quả |
|---|---|---|
| P1 | `GET /profiles?select=id,email,name,avatar_url&id=eq.<uid>` → 1 dòng, email khớp | PASS |
| P2 | `GET /profiles?select=id` (không filter) → chỉ thấy đúng 1 dòng của mình (RLS `profiles_select_own`) | PASS |
| P3 | PATCH `name` round trip "F04C smoke <rand>" → verify → khôi phục tên gốc trong `finally` | PASS |
| P4 | PATCH `email` → bị từ chối: **403, code `42501`** (column grant chỉ cho `name, avatar_url`) | PASS |
| P5 | PATCH uuid người khác → 200 với 0 dòng bị ảnh hưởng (`return=representation` → `[]`) | PASS |

**5 PASS / 0 FAIL.** Evidence: [SMOKE_PROFILE.md](SMOKE_PROFILE.md), [SMOKE_PROFILE_CONSOLE.txt](SMOKE_PROFILE_CONSOLE.txt). Log đầy đủ của cả suite (29 PASS / 0 FAIL): [../q3-03/SMOKE_LOG.md](../q3-03/SMOKE_LOG.md).

## 3. Demo trên emulator (ảnh chụp)

| Ảnh | Nội dung | Kết quả |
|---|---|---|
| [01_account_hub.png](screens/01_account_hub.png) | Hub Tài khoản: avatar chữ cái đầu "T", mô tả tủ đang dùng "Ngăn đông · 2 tủ" | PASS |
| [02_edit_empty_error.png](screens/02_edit_empty_error.png) | Sửa hồ sơ: tên rỗng → lỗi "Vui lòng nhập họ tên", nút Lưu tắt | PASS |
| [03_edit_51char.png](screens/03_edit_51char.png) | Tên 51 ký tự → lỗi "Tối đa 50 ký tự" | PASS |
| [04_field_input.png](screens/04_field_input.png) + [04_account_name_saved.png](screens/04_account_name_saved.png) | Gõ qua `adb input text` đúng `"  Huy   Dang "` (uiautomator dump xác nhận raw text) → lưu → hub hiển thị `"Huy Dang"` đã chuẩn hóa + snackbar "Đã cập nhật thông tin". Lưu ý: `adb input text` không gõ được tiếng Việt có dấu — trường hợp dấu (vd `"Huy Đặng"`) được phủ bởi unit test T3 `ValidateProfileNameUseCaseTest`. Sau đó khôi phục tên gốc (rỗng) | PASS |
| [05_pw_wrong_current.png](screens/05_pw_wrong_current.png) | Đổi mật khẩu: sai mật khẩu hiện tại → lỗi "Mật khẩu không đúng" ở ô hiện tại | PASS |
| [06_pw_mismatch.png](screens/06_pw_mismatch.png) | Xác nhận không khớp → lỗi ô xác nhận | PASS |
| [07_pw_success.png](screens/07_pw_success.png) | Đổi mật khẩu sang temp thành công, về hub và snackbar "Đã đổi mật khẩu" hiển thị (burst screencap ngay sau khi bấm Cập nhật) | PASS |
| [08_pw_restored.png](screens/08_pw_restored.png) | Đổi lại mật khẩu gốc trong app (snackbar "Đã đổi mật khẩu"); xác nhận GoTrue sign-in status 200 với mật khẩu gốc, 400 với temp | PASS |
| [09_signout_dialog.png](screens/09_signout_dialog.png) | Dialog xác nhận đăng xuất | PASS |
| [10_signed_out_login.png](screens/10_signed_out_login.png) | Sau đăng xuất → màn Đăng nhập | PASS |
| [11_back_no_return.png](screens/11_back_no_return.png) | Back từ màn Đăng nhập → launcher, không quay lại Tài khoản | PASS |
| [12_relaunch_signed_out.png](screens/12_relaunch_signed_out.png) | Đăng xuất thường (online) → `am force-stop com.fridgewise.app` → mở lại app → vẫn ở màn Đăng nhập, session đã xóa | PASS |
| [13_airplane_signout_login.png](screens/13_airplane_signout_login.png) | Chế độ máy bay (icon hiển thị): đăng xuất offline vẫn về màn Đăng nhập (EC-2) | PASS |
| [14_airplane_relaunch_signedout.png](screens/14_airplane_relaunch_signedout.png) | Relaunch app khi vẫn offline → vẫn ở màn Đăng nhập, session đã xóa | PASS |
| [15_signed_in_again.png](screens/15_signed_in_again.png) | Đăng nhập lại thành công, emulator ở trạng thái đã đăng nhập | PASS |

## 4. Check cổng CI

| Check | Kết quả | Evidence |
|---|---|---|
| `.\gradlew.bat spotlessCheck lintDebug testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin --continue` | BUILD SUCCESSFUL — **417 unit tests / 66 classes, 0 failures**; lint 0 errors, 61 warnings (routine) | [ANDROID_CHECK.txt](ANDROID_CHECK.txt) |
| `cd backend; npm run check` (format/lint/typecheck/test/build) | PASS — 132 tests | [BACKEND_CHECK.txt](BACKEND_CHECK.txt) |
| `npm run smoke` (full) | 29 PASS / 0 FAIL | [../q3-03/SMOKE_LOG.md](../q3-03/SMOKE_LOG.md) + [../q3-03/SMOKE_CONSOLE.txt](../q3-03/SMOKE_CONSOLE.txt) |

## 5. Bug phát hiện

Không có bug sản phẩm. Quan sát (không phải bug): tài khoản test có `name` rỗng nên hub hiển thị avatar chữ cái đầu lấy từ email — đúng quy tắc avatar D7/T9.

Bug trong chính test (đã sửa): `signedIn()` chỉ gọi `signInWith` một lần — L7 chạy ngay sau L6 (vừa bật lại mạng trong `finally`) nên radio chưa kịp lên → `HttpRequestException: connection abort`. Sửa bằng retry sign-in trong `withTimeout(45s)` mỗi 2s cho tới khi được. Đây là flake của môi trường emulator, không phải lỗi app.

## 6. Trạng thái tài khoản cuối cùng

- Đăng nhập bằng mật khẩu GỐC: GoTrue `token?grant_type=password` → **200**.
- `GET /profiles` → `name=""` (giá trị gốc), `email=t***@gmail.com`, `avatar_url=null`.
