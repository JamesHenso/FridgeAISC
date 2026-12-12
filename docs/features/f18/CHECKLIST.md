# FW-F18-A — Acceptance Criteria và Definition of Done

Ngày đánh giá: 2026-11-30 (Asia/Saigon). Trạng thái chỉ dựa trên evidence trong branch hiện tại.

## Acceptance Criteria

| Tiêu chí | Trạng thái | Bằng chứng | Còn thiếu |
|---|---|---|---|
| Happy path + ít nhất 2 edge cases | PASS | [`WORKFLOW.md`](WORKFLOW.md) §4, §8 | Peer review nội dung |
| DTO + API contract hoặc Supabase data access | PENDING REVIEW | [`WORKFLOW.md`](WORKFLOW.md) §5; [`API_CONTRACTS.md`](../../API_CONTRACTS.md#12-fw-f18-a--favorites-runtime-contract-supabase-trực-tiếp) | Reviewer độc lập xác nhận |
| Test cases/fixtures chuẩn bị cho triển khai | PASS | [`TEST_CASES.md`](TEST_CASES.md); [`f18_favorites.sql`](../../../supabase/tests/f18_favorites.sql) | Chạy SQL trong local DB |

## Definition of Done

| Tiêu chí | Trạng thái | Bằng chứng | Còn thiếu |
|---|---|---|---|
| PR reviewed | PENDING REVIEW | Chưa có PR/reviewer trong workspace | Tạo PR và reviewer khác phê duyệt |
| Android build PASS | PASS | `testDebugUnitTest` 282/282, `assembleDebug`, `spotlessCheck`, `lintDebug` đều PASS ngày 2026-11-30 | — |
| Backend typecheck PASS | PASS | `npm.cmd run typecheck` PASS ngày 2026-11-30 | — |
| Smoke test dữ liệu thật | PASS | RMX3370 (Android 13) xác nhận thích và bỏ thích trên Recipe Detail qua hai lần mở lại chi tiết | Kiểm tra đồng bộ ba màn khi F18-B/C đã triển khai |
| Không hardcode secrets/service_role | PASS | Diff chỉ có docs và fixture ID/email giả; không có credential | Duy trì khi triển khai F18-B/C |
| Evidence log/ảnh chạy thật | PASS | [Báo cáo F18](../../evidence/f18/REPORT.md) có kết quả build/test và ba ảnh smoke từ RMX3370 | — |
| API contract + checklist cập nhật | PASS | `API_CONTRACTS.md`, `WORKFLOW.md`, file này | Peer review |

## Handoff gate

- Không đánh dấu FW-F18-A hoàn tất toàn bộ cho tới khi build/typecheck/test đã chạy, SQL fixture được xác minh trong local DB phù hợp, và PR được reviewer độc lập duyệt.
- F18-B/C không được tạo REST endpoint hoặc migration favorites mới nếu không có thay đổi nghiệp vụ đã được duyệt.
- Mọi evidence live phải ghi rõ môi trường và không chứa email/token/secret thật.
