# FW-F18-A — Báo cáo evidence

Ngày: 2026-11-30 (Asia/Saigon) · Branch: `feature/FW-F18-A-favorites-workflow-design`

## 1. Phạm vi đã thực hiện

- Audit Android Recipe List/Detail, repository/remote data source, session provider, navigation và test hiện có.
- Audit schema `favorites`, FK/PK/index, GRANT và ba RLS policy.
- Chốt workflow, direct Supabase contract, validation, error mapping, UI state và chiến lược shared state/session isolation.
- Chuẩn bị 13 test cases bắt buộc, 6 ca bổ sung và fixture SQL local có rollback.
- Không thêm Express endpoint, migration, UI Favorites hoặc secret.

## 2. Hiện trạng xác nhận từ source

- Detail đã có `isFavorite`, optimistic mutation, khóa double-click trong lúc pending, rollback và error effect.
- Remote add dùng UPSERT `onConflict=user_id,recipe_id` + `ignoreDuplicates=true`; remove dùng DELETE; status dùng SELECT.
- List không chứa favorite state; Favorites tab là `ComingSoon`; các ViewModel chưa dùng shared favorite store.
- `favorites` có composite PK, FK cascade, index recipe, RLS own-row và không grant UPDATE.

## 3. Evidence tự động

| Kiểm tra | Kết quả | Ghi chú |
|---|---|---|
| Git gate trước chỉnh sửa | PASS | Đúng branch, worktree sạch, không checkout/stash/reset |
| `:app:testDebugUnitTest` | PASS | 282 tests, 0 failure/error/skipped |
| `:app:assembleDebug` | PASS | Gradle `BUILD SUCCESSFUL` |
| `spotlessCheck` | PASS | Chạy cùng build; không thay source production |
| `:app:lintDebug` | PASS | Report: `app/build/reports/lint-results-debug.html` |
| Backend `npm.cmd run typecheck` | PASS | `tsc -p tsconfig.json --noEmit` exit 0 |
| `git diff --check` | PASS | Không có whitespace error |
| SQL favorites RLS | BLOCKED | Máy không có `psql` hoặc Supabase CLI; script đã chuẩn bị nhưng chưa tuyên bố PASS |
| Khởi động APK debug trên thiết bị | PASS | ADB 37.0.1 thấy RMX3370 (Android 13) ở trạng thái `device`. Cài APK thành công. `am start -W` trả `Status: ok`, `LaunchState: COLD`, `TotalTime: 3038 ms`. UI Automator xác nhận màn đăng nhập hiện ra. |
| Smoke Recipe Detail với dữ liệu thật | PASS | RMX3370 (Android 13), APK debug, phiên đã đăng nhập. Trạng thái thích và bỏ thích đều được giữ khi rời rồi mở lại chi tiết. Xem mục 4. |
| Peer/PR review | PENDING REVIEW | Không tự xác nhận review |

## 4. Evidence files

### Smoke trên RMX3370

Mở công thức **Thịt ba chỉ rim chanh sả** từ catalog. Sau mỗi lần thay đổi, quay về danh sách rồi mở lại đúng công thức. UI Automator xác nhận nhãn nút tim sau mỗi lần mở lại.

| Bước | Quan sát | Ảnh từ thiết bị |
|---|---|---|
| Trước khi thích | Tim viền, nhãn “Lưu món yêu thích” | [01 — Trước khi thích](01-before-add.png) |
| Thích rồi mở lại chi tiết | Tim đỏ, nhãn “Bỏ khỏi yêu thích” | [02 — Đã thích sau khi mở lại](02-favorite-after-reopen.png) |
| Bỏ thích rồi mở lại chi tiết | Tim viền, nhãn “Lưu món yêu thích”. Công thức trở về trạng thái ban đầu. | [03 — Đã bỏ thích sau khi mở lại](03-removed-after-reopen.png) |

Phạm vi chạy là Recipe Detail với một phiên đăng nhập. Đồng bộ trạng thái tim giữa List, Detail và Favorites, RLS với hai tài khoản và mất mạng vẫn chờ xác minh.

- Contract/workflow: [`docs/features/f18/WORKFLOW.md`](../../features/f18/WORKFLOW.md)
- Test matrix: [`docs/features/f18/TEST_CASES.md`](../../features/f18/TEST_CASES.md)
- AC/DoD: [`docs/features/f18/CHECKLIST.md`](../../features/f18/CHECKLIST.md)
- SQL fixture/assertions: [`supabase/tests/f18_favorites.sql`](../../../supabase/tests/f18_favorites.sql)

## 5. Blocker và manual smoke cần làm

1. Khi F18-B/C đã triển khai, xác nhận List/Detail/Favorites đồng bộ add/remove và empty/error/retry.
2. Dùng User B xác nhận không thấy dữ liệu A và kiểm tra giao diện khi chuyển tài khoản.
3. Kiểm tra reconcile khi mất mạng trong lúc cập nhật yêu thích.
4. Chạy fixture SQL trên local DB.

## 6. Log lệnh đã chạy

```text
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug spotlessCheck --console=plain
BUILD SUCCESSFUL in 5m 18s
59 actionable tasks: 52 executed, 7 up-to-date

.\gradlew.bat :app:lintDebug --console=plain
BUILD SUCCESSFUL in 2m 2s

npm.cmd run typecheck
tsc -p tsconfig.json --noEmit
exit 0
```

Gradle ghi warning deprecation tại các file có sẵn (`FoundationScreen`, `RecipeCategoriesScreen`, `F04ScreenshotTest`) và một warning test helper; không có failure và FW-F18-A không sửa các file đó.
