# FW-F18-A — Test cases và fixtures

> Test cases dưới đây đã được **chuẩn bị**, không mặc nhiên là đã chạy. Cột Actual/Status chỉ ghi PASS khi có evidence thực tế.

## 1. Fixture chuẩn

Fixture executable: [`supabase/tests/f18_favorites.sql`](../../../supabase/tests/f18_favorites.sql).

| Dữ liệu | Giá trị test |
|---|---|
| User A | `f1800000-0000-4000-8000-0000000000aa` |
| User B | `f1800000-0000-4000-8000-0000000000bb` |
| Recipe 1 | `f1800000-0000-4000-8000-000000000101` |
| Recipe 2 | `f1800000-0000-4000-8000-000000000102` |
| Recipe không tồn tại | `f1800000-0000-4000-8000-000000000404` |
| Favorite ban đầu | User A → Recipe 1 |

Email fixture dùng miền `example.invalid`; không có password/token/service-role và chỉ chạy trong transaction local có `ROLLBACK`.

## 2. Test cases bắt buộc

### TC-F18-01 — Thích công thức hợp lệ

- **Preconditions:** User A đăng nhập; Recipe 2 tồn tại và chưa được thích.
- **Test data:** User A, Recipe 2.
- **Steps:** mở List/Detail → nhấn tim → chờ mutation hoàn tất → mở Detail và Favorites.
- **Expected:** đúng một row `(A, Recipe 2)`; tim true trên List/Detail; item xuất hiện đầu Favorites.
- **Level:** integration + UI + smoke.
- **Actual:** Đã thích công thức thật trên Recipe Detail và xác nhận tim đỏ khi mở lại. Chưa kiểm tra đồng bộ ba màn.
- **Status:** PARTIAL. Xem [ảnh SMOKE](../../evidence/f18/02-favorite-after-reopen.png).

### TC-F18-02 — Bỏ thích

- **Preconditions:** User A đã thích Recipe 1.
- **Steps:** bỏ tim → chờ hoàn tất → kiểm tra ba màn.
- **Expected:** row bị xóa; tim false; item biến mất khỏi Favorites.
- **Level:** integration + UI.
- **Actual:** Đã bỏ thích trên Recipe Detail và xác nhận tim viền khi mở lại. Chưa kiểm tra đồng bộ ba màn. Xem [ảnh smoke](../../evidence/f18/03-removed-after-reopen.png).
- **Status:** PARTIAL.

### TC-F18-03 — Thích cùng recipe nhiều lần

- **Preconditions:** User A đăng nhập; Recipe 1 tồn tại.
- **Steps:** gửi desired=true hai lần/retry cùng thao tác.
- **Expected:** PK/upsert giữ đúng một row; không lỗi conflict cho người dùng.
- **Level:** database + repository unit.
- **Actual:** Có assertion trong fixture SQL; chờ chạy local.
- **Status:** NOT VERIFIED.

### TC-F18-04 — Mất mạng khi mutation

- **Preconditions:** đã tải confirmed state.
- **Steps:** tắt mạng → nhấn tim → quan sát → bật mạng → retry/refresh.
- **Expected:** snackbar/error; UI rollback hoặc reconcile; cuối cùng khớp DB, không crash.
- **Level:** ViewModel unit + UI/manual smoke.
- **Actual:** Detail ViewModel hiện có unit test rollback; chưa smoke thật.
- **Status:** PARTIAL.

### TC-F18-05 — Chưa đăng nhập

- **Preconditions:** không có session.
- **Steps:** cố mở/mutate favorites.
- **Expected:** không gửi write; Auth Gate hoặc trạng thái unauthenticated; store trống.
- **Level:** repository unit + UI.
- **Actual:** Repository hiện ném lỗi khi set và trả false khi status; Favorites UI chưa có.
- **Status:** PARTIAL.

### TC-F18-06 — User A truy cập Favorites User B

- **Preconditions:** cả hai user tồn tại; A có favorite.
- **Steps:** dưới JWT B, SELECT/DELETE row của A và INSERT row mang `user_id=A`.
- **Expected:** SELECT thấy 0; DELETE không ảnh hưởng; INSERT bị RLS từ chối.
- **Level:** database integration/RLS.
- **Actual:** Có assertion trong fixture SQL; chờ chạy local.
- **Status:** NOT VERIFIED.

### TC-F18-07 — Recipe ID không tồn tại

- **Preconditions:** user hợp lệ; ID 404 không có trong recipes.
- **Steps:** add favorite cho ID 404.
- **Expected:** FK `23503`; không tạo dữ liệu; UI map `RecipeNotFound` và rollback.
- **Level:** database + repository mapping.
- **Actual:** DB assertion đã chuẩn bị; error mapper chưa triển khai.
- **Status:** PARTIAL.

### TC-F18-08 — Thích tại List rồi mở Detail

- **Preconditions:** List và shared store đã hydrate.
- **Steps:** thích Recipe 2 trên List → mở Detail ngay.
- **Expected:** Detail đọc cùng desired/pending state và hiển thị tim true, không query/ghi dư.
- **Level:** ViewModel/integration UI.
- **Actual:** Shared store/List heart chưa triển khai.
- **Status:** NOT IMPLEMENTED.

### TC-F18-09 — Bỏ thích tại Detail

- **Preconditions:** Recipe 1 xuất hiện ở List/Favorites và Detail.
- **Steps:** bỏ tim tại Detail.
- **Expected:** List false; Favorites loại item; rollback đồng bộ nếu request lỗi.
- **Level:** ViewModel/integration UI.
- **Actual:** Detail mutation có; cross-screen sync chưa có.
- **Status:** PARTIAL.

### TC-F18-10 — Favorites rỗng

- **Preconditions:** user không có favorite.
- **Steps:** mở Favorites.
- **Expected:** `Loading → Empty`; không hiển thị error hoặc fake recipe.
- **Level:** ViewModel + UI.
- **Actual:** Screen chưa triển khai; contract đã chốt.
- **Status:** NOT IMPLEMENTED.

### TC-F18-11 — Nhấn thích/bỏ thích liên tục

- **Preconditions:** shared store có confirmed=false.
- **Steps:** true → false → true khi request trước chưa xong; đảo thứ tự response trong fake.
- **Expected:** final true ở DB/UI; response cũ bị bỏ; không có duplicate.
- **Level:** coroutine unit + integration.
- **Actual:** Detail hiện khóa click khi pending; coalescing/shared generation chưa triển khai.
- **Status:** NOT IMPLEMENTED.

### TC-F18-12 — Logout rồi login tài khoản khác

- **Preconditions:** A có favorites, B có bộ khác.
- **Steps:** đăng nhập A → tải favorites → logout → login B.
- **Expected:** snapshot A bị clear ngay; không flash dữ liệu A; chỉ tải dữ liệu B.
- **Level:** ViewModel/integration/UI.
- **Actual:** Recipe search reset theo session; favorites shared store chưa có.
- **Status:** NOT IMPLEMENTED.

### TC-F18-13 — Khởi động lại app

- **Preconditions:** user có session được restore và favorite trong DB.
- **Steps:** force stop/relaunch.
- **Expected:** loading rồi khôi phục từ Supabase; không dựa vào RAM cũ.
- **Level:** smoke.
- **Actual:** Chưa chạy.
- **Status:** NOT VERIFIED.

## 3. Test bổ sung

| ID | Kịch bản | Expected | Level |
|---|---|---|---|
| TC-F18-14 | Remove row không tồn tại | Success/no-op, desired=false | DB/repository |
| TC-F18-15 | Recipe bị xóa sau khi list tải | FK cascade xóa favorite; refresh loại item | DB/integration |
| TC-F18-16 | Session hết hạn lúc write | Rollback/clear store, Auth Gate | integration/UI |
| TC-F18-17 | Load-more lỗi | Giữ items cũ, footer retry đúng cursor | ViewModel/UI |
| TC-F18-18 | Response mutation của session A về sau login B | Bỏ response theo session generation | coroutine unit |
| TC-F18-19 | Attempt UPDATE favorites | Bị từ chối vì không grant/policy UPDATE | DB/RLS |

## 4. Lệnh chạy

```powershell
.\gradlew.bat :app:testDebugUnitTest --tests "com.fridgewise.app.feature.recipe.*"
.\gradlew.bat :app:assembleDebug
Set-Location backend; npm.cmd run typecheck
```

SQL local theo quy trình [`supabase/README.md`](../../../supabase/README.md): load compatibility/schema/migrations rồi `psql -f supabase/tests/f18_favorites.sql`. Không chạy fixture này trên production.

Smoke thật cần emulator/device, hai tài khoản test độc lập và Supabase development/test đã deploy đúng migrations. Credentials chỉ nhập qua cấu hình local/gitignored.

## Hồi quy review PR #49

| Ca | Kiểm tra | Bằng chứng phù hợp |
|---|---|---|
| TC-REVIEW-01–05, 14–15 | Trang đầu, cursor, thử lại tải thêm, tie-breaker, ID ngoài trang, chống request trùng và tổng | `FavoritesViewModelTest`, `FavoritesPostgrestTest`, `FavoritesScreenTest` |
| TC-REVIEW-06–09, 22 | Trạng thái refresh riêng, khóa theo ID, loại response cũ và reconcile kết quả chưa rõ | `FavoritesViewModelTest` |
| TC-REVIEW-10–13 | Lỗi tải trong tab, snackbar theo màn thao tác, tim chưa xác định và kéo làm mới | `FavoritesScreenTest`, QA điều hướng |
| TC-REVIEW-16–19 | Đăng nhập lại, đổi phiên, response phiên cũ, cách ly quyền truy cập | `FavoritesViewModelTest`, fixture RLS local, smoke Supabase hai tài khoản |
| TC-REVIEW-20–21 | Search/phân trang/lọc và điều hướng | JVM recipe suite, `RecipeScreenTest`, `RecipeDetailScreenTest`, `AppNavigationTest` |
