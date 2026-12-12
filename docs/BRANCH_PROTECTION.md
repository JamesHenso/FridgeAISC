# GitHub ruleset / Branch protection (thao tác thủ công của owner)

**Không thể kích hoạt branch protection chỉ bằng cách commit file.** Vào GitHub → Settings → Rules → Rulesets và cấu hình cho cả `develop` (nhánh tích hợp chính) và `main` (nhánh phát hành):

1. Require pull request before merging, ít nhất 1 approval; dismiss stale reviews khi cập nhật code (nếu phù hợp quy mô nhóm).
2. Require status checks to pass: chọn check **`verify-android`** sau khi workflow chạy lần đầu.
3. Require branches to be up to date before merging (nếu nhóm chọn strict checks).
4. Block force pushes và branch deletion; hạn chế bypass đối với mọi thành viên.
5. Khuyến nghị squash merge; không commit trực tiếp lên `develop`/`main`. Chặn nhánh không phải `develop` merge vào `main` nếu dùng ruleset nâng cao.
6. Tách `Android Instrumentation` chạy theo lịch/dispatch, chỉ đưa vào required checks khi độ ổn định và runtime đã phù hợp.

Sau lần chạy CI đầu tiên, xác nhận tên checks trên GitHub trước khi cấu hình chính thức. Repo ZIP **không chứng minh** settings này đã được bật.
