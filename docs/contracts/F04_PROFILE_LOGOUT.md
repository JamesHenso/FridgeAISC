# F04 — Hồ sơ cá nhân & Đăng xuất: data/API & UI contract (FW-F04-A)

> **Owner:** Đặng Quang Huy (24120322) · **Sprint:** FW-W2 · **Phụ thuộc:** FW-PL-02 (schema), FW-PL-03 (API conventions), FW-PL-05 (Supabase/RLS/secrets)
>
> **Trạng thái:** Đã triển khai trên nhánh `feature/F04-A-profile-logout`, chờ peer review PR. **Không tạo endpoint Express mới**: mọi thao tác đi thẳng Supabase Auth/PostgREST bằng JWT của user, được RLS bảo vệ (cùng hướng F02 D1).

## 1. Phạm vi

| Trong phạm vi F04 | Ngoài phạm vi |
|---|---|
| Màn **Tài khoản** (hub): card hồ sơ (avatar, tên, email), tủ đang dùng + số tủ trong mô tả mục "Quản lý tủ lạnh", lối vào các mục | Xóa tài khoản, đổi email |
| Xem/sửa **họ tên** | Thông báo, ngôn ngữ, giao diện (Settings, feature khác) |
| **Hiển thị avatar**: ảnh Google nếu có, không thì chữ cái đầu (D7) | Upload/đổi avatar, bucket Storage (không làm, không migration) |
| | Quản lý thiết bị / đăng xuất mọi thiết bị |
| **Đổi mật khẩu** cho tài khoản Email/Password | Đổi mật khẩu cho tài khoản chỉ có Google |
| **Đăng xuất**: xác nhận, luôn xóa phiên local, về màn Đăng nhập | |

## 2. Quyết định kỹ thuật

| # | Quyết định | Lý do |
|---|---|---|
| D1 | Đọc/sửa hồ sơ qua PostgREST `public.profiles`, lọc `id = auth.uid()`. | RLS `profiles_select_own` / `profiles_update_own` và grant `UPDATE (name, avatar_url)` đã có. Backend không thêm nghiệp vụ. `email` không sửa được (không có grant). |
| D2 | Họ tên: trim, gộp khoảng trắng liên tiếp, độ dài **1..50**. Chỉ validate ở client; v1 không thêm ràng buộc DB. | Không dùng `CHECK` vì trigger `handle_new_user()` có thể chèn `''` hoặc tên Google dài khi đăng ký, `CHECK` sẽ làm hỏng sign-up. RLS vẫn chỉ cho user sửa dòng của chính mình. Rủi ro còn lại (user tự gọi PostgREST với tên dài) được chấp nhận ở v1. |
| D3 | Đổi mật khẩu = **xác thực lại** bằng `signInWith(Email)` với mật khẩu hiện tại, rồi `updateUser { password }`. Mật khẩu mới 8..72, phải khác mật khẩu hiện tại, nhập lại phải khớp. | Supabase không kiểm tra mật khẩu cũ trong `updateUser`. Xác thực lại để kẻ cầm máy đang mở app không đổi được mật khẩu. 8..72 khớp F02 D4. |
| D4 | Chỉ hiện "Đổi mật khẩu" khi user có identity `email` (`identities[].provider == "email"` hoặc `app_metadata.providers` chứa `"email"`). | Tài khoản chỉ có Google không có mật khẩu. |
| D5 | **Đăng xuất = best-effort remote, bắt buộc local.** Gọi `auth.signOut()` (scope `LOCAL`); lỗi gì (trừ `CancellationException`) cũng bỏ qua, sau đó **luôn** gọi `auth.clearSession()`. | Đã chứng minh bằng `SupabaseSignOutBehaviorTest`: supabase-kt 3.5.0 ném lỗi **trước khi** xóa session khi mất mạng hoặc server 5xx, khiến user kẹt ở trạng thái đăng nhập. |
| D6 | Sau đăng xuất, root host tự chuyển sang `AUTH` khi `sessionStatus = NotAuthenticated`; toàn bộ main graph (gồm Tài khoản) bị hủy nên Back không quay lại được. Không có dữ liệu user nào lưu local ngoài session Supabase (không SharedPreferences/DataStore). | Tận dụng `FridgeWiseRootHost` đã có. |
| D7 | **Không upload avatar, không migration.** Nguồn ảnh theo thứ tự: `profiles.avatar_url` → `user_metadata.avatar_url` → `user_metadata.picture` (Google). Không có ảnh, hoặc ảnh tải lỗi → hiện **chữ cái đầu**: tên ≥ 2 từ lấy ký tự đầu của từ đầu + từ cuối (`Đặng Quang Huy` → `ĐH`); 1 từ lấy 1 ký tự; tên rỗng lấy ký tự đầu của email. Viết hoa theo locale `vi`. | Trigger chỉ chép `avatar_url` lúc tạo tài khoản. Nếu tài khoản email liên kết Google sau đó thì `profiles.avatar_url` vẫn `null`, nên phải lấy thêm từ metadata của phiên. Không cần Storage/RLS mới. |
| D8 | Lối vào: avatar tròn ở top bar (tab không phải Công thức) thay cho nút chữ "Đăng xuất" hiện tại. | Hành động đăng xuất có xác nhận, không đặt ở top bar. |

## 3. Data access & DTO

### 3.1. Đọc hồ sơ

```
GET {SUPABASE_URL}/rest/v1/profiles?select=id,email,name,avatar_url&id=eq.{uid}
Authorization: Bearer <user_jwt>   apikey: <publishable_key>
```

```json
{ "id": "uuid", "email": "huy@example.com", "name": "Đặng Quang Huy", "avatar_url": null }
```

### 3.2. Sửa họ tên

```
PATCH {SUPABASE_URL}/rest/v1/profiles?id=eq.{uid}   Prefer: return=representation
{ "name": "Đặng Quang Huy" }
```

Trả về đúng 1 dòng như 3.1. Gửi cột ngoài `name`/`avatar_url` sẽ bị từ chối (`42501`).

### 3.3. Đổi mật khẩu (Supabase Auth)

1. `POST /auth/v1/token?grant_type=password` `{ email, password: current }`. Sai thì trả `400 invalid_credentials`.
2. `PUT /auth/v1/user` `{ password: new }`. Lỗi có thể gặp: `422 weak_password`, `422 same_password`.

### 3.4. Đăng xuất

`POST /auth/v1/logout?scope=local` (best-effort), sau đó `clearSession()` ở client.

### 3.5. Kotlin (domain)

```kotlin
data class UserProfile(
    val id: String,
    val email: String,
    val name: String,
    val avatarUrl: String?,
    val canChangePassword: Boolean,
)

sealed class ProfileError(message: String) : Exception(message) {
    class Network(message: String) : ProfileError(message)
    class Unauthorized(message: String) : ProfileError(message)
    class WrongCurrentPassword(message: String) : ProfileError(message)
    class WeakPassword(message: String) : ProfileError(message)
    class SamePassword(message: String) : ProfileError(message)
    class RateLimited(message: String) : ProfileError(message)
    class Unknown(message: String) : ProfileError(message)
}

interface ProfileRepository {
    suspend fun getProfile(): Result<UserProfile>
    suspend fun updateName(name: String): Result<UserProfile>
    suspend fun changePassword(currentPassword: String, newPassword: String): Result<Unit>
}
```

DTO `ProfileDto(id, email, name, @SerialName("avatar_url") avatarUrl: String?)` chỉ nằm ở tầng `data`.

### 3.6. Bảng map lỗi

| Nguồn | Map sang | UI |
|---|---|---|
| `IOException` / `HttpRequestException` | `Network` | Banner "Không có kết nối" + Thử lại |
| HTTP 401 / `SessionRequiredException` | `Unauthorized` | Thông báo phiên hết hạn, nút Đăng nhập lại (gọi signOut) |
| `invalid_credentials` (bước 1 của 3.3) | `WrongCurrentPassword` | Lỗi dưới ô "Mật khẩu hiện tại" |
| `weak_password` | `WeakPassword` | Lỗi dưới ô "Mật khẩu mới" |
| `same_password` | `SamePassword` | Lỗi dưới ô "Mật khẩu mới" |
| HTTP 429 / `over_request_rate_limit` | `RateLimited` | Snackbar "Thử lại sau ít phút" |
| Khác | `Unknown` | Snackbar lỗi chung |

## 4. Quyền truy cập

| Hành động | Chủ tài khoản | Thành viên cùng tủ | Người khác | Nơi chặn |
|---|:-:|:-:|:-:|---|
| Đọc `email` | ✅ | ❌ | ❌ | RLS `profiles_select_own` |
| Đọc `name`, `avatar_url` | ✅ | ✅ (qua `get_fridge_members`) | ❌ | RLS + RPC |
| Sửa `name` | ✅ | ❌ | ❌ | RLS `profiles_update_own` + column grant (app F04 không ghi `avatar_url`) |

## 5. UI & UiState

UI đã duyệt (v3) theo 2 ref Dribbble do owner chọn, lưu tại `docs/references/f04/`: `ref_asklepios_settings.png` (Profile/Security Settings) và `ref_midasmind_settings.png` (Profile Settings, Change Password). Mockup HTML ban đầu `docs/references/F04_ACCOUNT_MOCKUP.html` chỉ còn giá trị lịch sử.

- **Khung chung** (`ProfileScaffold`): nút back chevron 48 dp, tiêu đề Lexend SemiBold 28 sp, dòng phụ 13 sp (tùy màn), lề ngang 16 dp, nền `#F7F8F7`.
- **Tài khoản:** card hồ sơ (avatar 56 dp, tên, email, chevron → Sửa hồ sơ); nhóm "Cài đặt" (Thông tin cá nhân, Quản lý tủ lạnh) và "Bảo mật" (Đổi mật khẩu — chỉ khi D4, Đăng xuất màu `ErrorFg`). Mỗi mục là một card riêng bo 14 dp, icon nét mảnh màu `Emerald`, tiêu đề + mô tả 1 dòng. Mô tả "Quản lý tủ lạnh" = `Đang dùng: {tên tủ} · {n} tủ` (n > 1), `Đang dùng: {tên tủ}` (n = 1), hoặc `Tạo, tham gia và chuyển tủ` khi không có dữ liệu tủ.
- **Sửa hồ sơ:** avatar 88 dp ở giữa; nhãn đặt trên ô; ô 52 dp bo 12 dp có icon đầu; email chỉ đọc (nền xám + ổ khóa); nút "Lưu thay đổi" ghim đáy.
- **Đổi mật khẩu:** icon khiên-ổ khóa + tiêu đề ở giữa; 3 ô mật khẩu có nút hiện/ẩn, `KeyboardType.Password`, tắt autocorrect; gợi ý "Tối thiểu 8 ký tự".
- Token màu/chữ gom trong `ProfileUiTokens` / `ProfileTypography`; mọi text trong `strings.xml`. Ảnh render Roborazzi: `docs/evidence/f04/ui/v3/`.

```kotlin
data class AccountUiState(
    val profile: ProfileSection = ProfileSection.Loading,
    val fridgeSummary: FridgeSummary? = null,      // null = mô tả mặc định ở mục Quản lý tủ lạnh
    val isSignOutDialogVisible: Boolean = false,
    val isSigningOut: Boolean = false,
)
sealed interface ProfileSection {
    data object Loading : ProfileSection
    data class Loaded(val profile: UserProfile) : ProfileSection
    data class Error(val message: UiText, val isUnauthorized: Boolean) : ProfileSection
}
data class FridgeSummary(val activeFridgeName: String?, val fridgeCount: Int)

data class EditProfileUiState(
    val isLoading: Boolean = true,
    val email: String = "",
    val avatarUrl: String? = null,
    val originalName: String = "",
    val name: String = "",
    val nameError: UiText? = null,
    val isSaving: Boolean = false,
    val errorMessage: UiText? = null,
) { val canSave: Boolean /* đổi so với originalName, hợp lệ, !isSaving */ }

data class ChangePasswordUiState(
    val currentPassword: String = "",
    val newPassword: String = "",
    val confirmPassword: String = "",
    val currentError: UiText? = null,
    val newError: UiText? = null,
    val confirmError: UiText? = null,
    val isSubmitting: Boolean = false,
    val errorMessage: UiText? = null,
)
```

## 6. Workflows & edge cases

- **Happy path:** Mở Tài khoản → thấy tên, avatar, "Đang dùng: Tủ nhà · 3 tủ" → Thông tin cá nhân → đổi tên → Lưu → quay lại, tên mới hiển thị (Account tải lại khi `ON_RESUME`) → Đổi mật khẩu → Cập nhật → snackbar thành công → Đăng xuất → xác nhận → màn Đăng nhập; Back thoát app.
- **EC-1 Tên không hợp lệ:** `"   "` → "Vui lòng nhập họ tên"; 51 ký tự → "Tối đa 50 ký tự"; nút Lưu tắt. `"  Huy   Đặng "` được lưu thành `"Huy Đặng"`.
- **EC-2 Đăng xuất khi mất mạng / server 5xx:** vẫn về màn Đăng nhập, `currentSessionOrNull() == null`, session trong storage bị xóa.
- **EC-3 Sai mật khẩu hiện tại:** lỗi ở ô hiện tại, không gọi `updateUser`, giữ nguyên dữ liệu đã nhập.
- **EC-4 Tài khoản chỉ có Google:** không có mục "Đổi mật khẩu".
- **EC-5 Lỗi mạng khi tải hồ sơ:** banner lỗi + Thử lại; Đăng xuất vẫn bấm được. Lỗi tải tủ chỉ làm mục Quản lý tủ lạnh dùng mô tả mặc định.
- **EC-6 Double-tap:** Lưu / Cập nhật / Đăng xuất bỏ qua khi đang xử lý.
- **EC-7 Phiên hết hạn (401):** hiện thông báo + nút Đăng nhập lại.

## 7. Test cases & fixtures

| ID | Loại | Nội dung |
|---|---|---|
| T1 | Unit (characterization) | `SupabaseSignOutBehaviorTest`: offline/500 giữ session; 401/403/404/204 xóa; `clearSession()` xóa (đã có, pass). |
| T2 | Unit | `SupabaseAuthRepositoryImpl.signOut()` với MockEngine offline và 500 → không ném lỗi, session bị xóa. |
| T3 | Unit | `ValidateProfileNameUseCase`: trim/gộp khoảng trắng, rỗng, 50 ok, 51 lỗi, tiếng Việt có dấu. |
| T4 | Unit | `SupabaseProfileRepositoryImpl` với MockEngine: đọc hồ sơ, PATCH chỉ gửi `name`, map `invalid_credentials` / `weak_password` / `same_password` / IOException / 401 / 429. |
| T5 | Unit | `AccountViewModel`: load OK; hồ sơ lỗi → Error và đăng xuất vẫn chạy; tủ lỗi → summary null; dialog xác nhận; đăng xuất chỉ gọi 1 lần. |
| T6 | Unit | `EditProfileViewModel`: canSave theo dirty/valid; lưu OK; lỗi mạng giữ input; double submit. |
| T7 | Unit | `ChangePasswordViewModel`: ngắn/dài, không khớp, trùng mật khẩu cũ, sai mật khẩu hiện tại, thành công. |
| T8 | Compose UI (androidTest) | `AccountScreenTest`: ẩn mục đổi mật khẩu khi `canChangePassword=false`; hộp thoại đăng xuất và callback xác nhận. |
| T9 | Unit | `AvatarInitials`: `Đặng Quang Huy`→`ĐH`, `huy`→`H`, `  `+email `quang@x.com`→`Q`, ký tự ngoài BMP không bị cắt đôi. `resolveAvatarUrl`: thứ tự ưu tiên `profiles` → `avatar_url` → `picture`, chuỗi rỗng coi như không có. |
| T10 | Screenshot (Roborazzi, JVM) | `F04ScreenshotTest`: 8 trạng thái (tài khoản email/Google/loading/lỗi/hộp thoại đăng xuất, sửa hồ sơ thường/lỗi, đổi mật khẩu lỗi). Ghi lại: `.\gradlew.bat :app:recordRoborazziDebug --tests "*F04ScreenshotTest*"`. |

Fixtures trong `app/src/test/resources/profile/`: `profile_row.json`, `error_invalid_credentials.json`, `error_weak_password.json`, `error_same_password.json`.

## 8. Checklist DoD

- [x] `.\gradlew.bat spotlessCheck lintDebug testDebugUnitTest assembleDebug` pass — [ANDROID_CHECK.txt](../evidence/f04c/ANDROID_CHECK.txt) (F04-C)
- [x] `cd backend; npm run check` pass (typecheck/lint/test/build) — [BACKEND_CHECK.txt](../evidence/f04c/BACKEND_CHECK.txt) (F04-C)
- [x] Smoke test với Supabase thật trên emulator: sửa tên (thấy trong bảng `profiles`), đổi mật khẩu, đăng xuất khi online và khi bật chế độ máy bay — `ProfileLiveTest` L2/L3/L6 + demo [screens](../evidence/f04c/screens/) (F04-C)
- [x] Evidence `docs/evidence/f04c/` (ảnh + `REPORT.md`) — [REPORT.md](../evidence/f04c/REPORT.md) (F04-C; bổ sung cho `docs/evidence/f04/` cũ)
- [x] Không có secret / `service_role` trong repo hay APK — quét lại evidence, log mask email (F04-C)
- [x] Cập nhật `docs/API_CONTRACTS.md` (dòng Auth & Settings) — dòng FW-Q3-03 gồm `/profiles`; `docs/DECISIONS.md` (D5, D7) đã cập nhật ở F04-A
- [x] Smoke test avatar: tài khoản email thấy chữ cái đầu — [01_account_hub.png](../evidence/f04c/screens/01_account_hub.png); phần ảnh Google được phủ bởi unit test `AvatarInitials`/`resolveAvatarUrl` (T9), chưa có tài khoản Google để chụp (F04-C)

### Ghi chú F04-C (2026-12-03)

- `ProfileLiveTest` (androidTest, opt-in qua `f04Email`/`f04Password`): L1–L7 pass — happy path hồ sơ/đổi tên/đổi mật khẩu round trip, `WrongCurrentPassword`, `SamePassword`, đăng xuất offline (EC-2), `getProfile` sau đăng xuất → `Unauthorized`. Mọi write khôi phục giá trị gốc trong `finally`.
- Smoke suite FW-Q3-03 có thêm scenario `profile` (P1–P5): RLS chỉ thấy hồ sơ mình, PATCH `name` round trip + restore, PATCH `email` bị từ chối `403`/`42501`, PATCH uuid lạ 0 dòng.
- Xác nhận hành vi §3.6: đổi mật khẩu mới trùng mật khẩu cũ → server trả `same_password` → `ProfileError.SamePassword` (L5, P-live).
- Không phát hiện bug sản phẩm. Evidence: [docs/evidence/f04c/](../evidence/f04c/REPORT.md).
