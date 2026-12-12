# FW-F04-C · Checklist và bàn giao

**FridgeWise · FW-W3 · Đặng Quang Huy (24120322)**

**Nhánh** `feature/FW-F04-C-profile-tests-demo`

## Acceptance Criteria

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| AC01 | ≥1 happy path + ≥2 negative/edge test cho hồ sơ & đăng xuất | PENDING REVIEW | `ProfileLiveTest` L1–L7: 3 happy (L1/L2/L3) + 2 negative (L4/L5) + 2 edge EC-2/401 (L6/L7) — [LIVE_TEST.txt](../../evidence/f04c/LIVE_TEST.txt) 7/7 PASS |
| AC02 | Chạy thật trên Supabase với tài khoản test, có evidence | PASS | [REPORT.md](../../evidence/f04c/REPORT.md): instrumentation 7/7 PASS, smoke `profile` 5/5 PASS, 15 ảnh emulator |
| AC03 | Code/test và tài liệu có peer review | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| AC04 | Tài liệu cập nhật | PASS | [USAGE.md](USAGE.md), [TESTING.md](../../TESTING.md) §F04, [API_CONTRACTS.md](../../API_CONTRACTS.md) dòng F04-C, contract §8 đã tick |

## Definition of Done

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| DOD01 | PR reviewed | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| DOD02 | Android gate (`spotlessCheck lintDebug testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin`) | PASS | [ANDROID_CHECK.txt](../../evidence/f04c/ANDROID_CHECK.txt) — 417 unit tests, 0 fail; lint 0 errors |
| DOD03 | Backend `npm run check` | PASS | [BACKEND_CHECK.txt](../../evidence/f04c/BACKEND_CHECK.txt) — 132 tests |
| DOD04 | Live test + demo trên emulator | PASS | [LIVE_TEST.txt](../../evidence/f04c/LIVE_TEST.txt), [screens/](../../evidence/f04c/screens/) |
| DOD05 | Smoke API `profile` + full suite | PASS | [SMOKE_PROFILE.md](../../evidence/f04c/SMOKE_PROFILE.md) 5/5; [SMOKE_LOG.md](../../evidence/q3-03/SMOKE_LOG.md) 29/29 |
| DOD06 | Không lộ secret | PASS | Mọi write đều khôi phục trong `finally`; log mask email, không ghi mật khẩu/anon key/JWT; quét lại evidence không thấy secret |
| DOD07 | Tài khoản test nguyên trạng sau chạy | PASS | Mật khẩu gốc đăng nhập 200; `profiles.name` = giá trị gốc (rỗng) |
