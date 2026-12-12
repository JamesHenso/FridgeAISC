# Package delivery notes — 2026-11-14

## Scope

Based on the provided Android scaffold ZIP and the 25-screen FridgeWise project overview. It is a configuration + documented architectural foundation, **not** an implementation of 25 screens or a Supabase/Node backend.

## Changes

- CI for PR/push/manual; separate scheduled/manual emulator testing.
- Dependabot, PR template, issue template, branch protection checklist.
- Hilt, Navigation Compose, lifecycle-aware StateFlow, example MVVM→UseCase→Repository wiring, sample unit + Compose instrumentation tests.
- Release signing validation, secrets ignore rules, backup disabled until app data policy.
- Vietnamese README, CONTRIBUTING, updated CLAUDE.md, architecture/data/API/testing/release/decisions docs.
- Original build artifacts, local Gradle cache, CodeGraph database deliberately excluded from delivery ZIP.

## Validation boundaries

- Static ZIP structure and local file checks were performed.
- Android Gradle sync / build / emulator tests cannot be verified without a configured Android SDK and dependencies. A CI workflow YAML is not proof of successful CI run.
- GitHub branch ruleset/secret setup require owner permissions and are not changed by unzipping this package.
- Dependency alignment (AGP 9.x / Hilt / KSP) must be verified on real Android SDK before merging; change versions only with evidence.

## Next actions

1. Unzip into a new working directory or apply as reviewed changes on a feature branch; inspect diff, do not overwrite newer work blindly.
2. Run local Android Studio Gradle Sync + `./gradlew spotlessApply spotlessCheck lintDebug testDebugUnitTest assembleDebug`.
3. Resolve any build failures, open PR, observe Actions, then enable branch ruleset.
4. Approve backend OpenAPI, DB schema/RLS, auth and feature ownership before 25-screen implementation.

## FW-F15-A — Recipe Search (2026-11-18)

Đã thêm vertical slice Compose/Hilt cho Recipe Search với debounce, filter, pagination,
loading/empty/error/loading-more/pagination-error states. Nguồn dữ liệu production hiện đọc trực tiếp,
read-only từ các bảng Supabase `recipes`, `recipe_details` và `recipe_ingredients` theo RLS.

Trạng thái acceptance:

- Search/filter/pagination Supabase: implemented; ViewModel/unit tests và Compose UI tests vẫn dùng test doubles cô lập
- DTO/domain repository: implemented, transport DTO không rò rỉ vào domain/UI
- Supabase configuration: lấy từ `local.properties` hoặc environment, không commit key
- Database data: read-only; không có thao tác ghi từ Recipe Search

### F15 verification update — 2026-11-19

- Đã thêm Supabase Auth gate email/password và khôi phục session trước khi truy vấn recipe.
- Đã thêm migration tìm kiếm không dấu theo cả `recipes.name` và `recipes.method`.
- Android quality gate, 14 unit tests, 6 instrumentation tests trên Pixel 8 và backend check đều pass.
- Evidence và các blocker live còn lại được ghi tại [`evidence/f15/REPORT.md`](evidence/f15/REPORT.md).
