# FW-Q3-03 · Checklist và bàn giao

**FridgeWise · FW-W3 · Đặng Quang Huy (24120322)**

**Nhánh** `feature/FW-Q3-03-smoke-scripts`

## Acceptance Criteria

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| AC01 | Script smoke chạy lại được qua `npm run smoke`, không phá hủy dữ liệu (read-only + negative cases; write duy nhất là `PATCH /settings` no-op) | PENDING REVIEW | [scripts/smoke](../../../backend/scripts/smoke/) và [README](../../../backend/scripts/smoke/README.md) sẵn sàng gửi reviewer |
| AC02 | Code/test và tài liệu có peer review | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| AC03 | Tái sử dụng bởi feature khác | PASS | `test/live/f06.live.test.ts` dùng `signIn`/`postgrest` từ `scripts/smoke/lib/`; scenario phủ F00/F01 (health, auth), F06 (fridges/settings), F11–F15 (scans), F15/F16/F20 (recipes dataset + availability RPC), F21 (ingredient search) |
| AC04 | Chạy thật trên Supabase + seed dataset với tài khoản test sẵn có | PASS | [SMOKE_LOG.md](../../evidence/q3-03/SMOKE_LOG.md): 24 PASS / 0 FAIL, 218 món / 12 danh mục, RPC `get_recipe_availability` OK + FORBIDDEN tủ lạ |

## Definition of Done

| ID | Tiêu chí | Trạng thái | Evidence |
|---|---|---|---|
| DOD01 | PR reviewed | PENDING REVIEW | PR và peer review cần người có thẩm quyền |
| DOD02 | Android build | PASS | [Log Android](../../evidence/q3-03/ANDROID_BUILD.txt) — không đổi code Android |
| DOD03 | Backend check (format/lint/typecheck/test/build) | PASS | [Log check](../../evidence/q3-03/BACKEND_CHECK.txt) |
| DOD04 | Smoke dữ liệu thật | PASS | [SMOKE_LOG.md](../../evidence/q3-03/SMOKE_LOG.md) + [console](../../evidence/q3-03/SMOKE_CONSOLE.txt), backend `npm run dev` trên `:3000` |
| DOD05 | Không hardcode secrets hoặc service_role | PASS | Chỉ đọc `.env` qua dotenv; log mask email, không ghi token/anon key/mật khẩu; user JWT giữ nguyên RLS |
| DOD06 | Evidence log thật | PASS | [BACKEND_CHECK](../../evidence/q3-03/BACKEND_CHECK.txt), [ANDROID_BUILD](../../evidence/q3-03/ANDROID_BUILD.txt), [SMOKE_LOG](../../evidence/q3-03/SMOKE_LOG.md) |
| DOD07 | Hợp đồng API và checklist | PASS | [API_CONTRACTS](../../API_CONTRACTS.md) dòng FW-Q3-03, [TESTING](../../TESTING.md) §FW-Q3-03 và checklist này |
