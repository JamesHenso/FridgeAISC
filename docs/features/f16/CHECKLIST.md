# FW-F16-C · Checklist và bàn giao

**FridgeWise · FW-W3 · Đặng Quang Huy (24120322)**

**Nhánh** `feature/FW-F16-C-recipe-detail-tests-demo`

## Acceptance Criteria

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| AC01 | ≥1 happy path + ≥2 negative/edge test cho chi tiết công thức & đối chiếu tủ | PENDING REVIEW | `RecipeDetailLiveTest`: 3 happy (H1–H3) + 6 edge/negative (E1–E6) + UI — [LIVE_TEST.txt](../../evidence/f16/c/LIVE_TEST.txt) tất cả PASS |
| AC02 | Chạy thật trên Supabase với tài khoản test, có evidence | PASS | [REPORT.md](../../evidence/f16/c/REPORT.md): instrumentation PASS, smoke `recipe-detail` 5/5 PASS, 8 ảnh emulator |
| AC03 | Code/test và tài liệu có peer review | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| AC04 | Tài liệu cập nhật | PASS | [USAGE.md](USAGE.md), [TESTING.md](../../TESTING.md) §F16, [API_CONTRACTS.md](../../API_CONTRACTS.md) dòng F16-C, contract đã thêm mục F16-C |

## Definition of Done

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| DOD01 | PR reviewed | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| DOD02 | Android gate (`spotlessCheck lintDebug testDebugUnitTest assembleDebug compileDebugAndroidTestKotlin`) | PASS | [ANDROID_CHECK.txt](../../evidence/f16/c/ANDROID_CHECK.txt) |
| DOD03 | Backend `npm run check` | PASS | [BACKEND_CHECK.txt](../../evidence/f16/c/BACKEND_CHECK.txt) |
| DOD04 | Live test + demo trên emulator | PASS | [LIVE_TEST.txt](../../evidence/f16/c/LIVE_TEST.txt), [f16c-*.png](../../evidence/f16/c/) |
| DOD05 | Smoke API `recipe-detail` + full suite | PASS | [SMOKE_RECIPE_DETAIL.md](../../evidence/f16/c/SMOKE_RECIPE_DETAIL.md) 5/5; [SMOKE_LOG.md](../../evidence/q3-03/SMOKE_LOG.md) 34/34 |
| DOD06 | Không lộ secret | PASS | Quét evidence: không mật khẩu/anon key/JWT; email mask trong log text |
| DOD07 | Tài khoản test nguyên trạng sau chạy | PASS | Không còn tủ tạm nào (2 tủ gốc); active fridge khôi phục `Ngăn đông` (41fbeea0-…) |
