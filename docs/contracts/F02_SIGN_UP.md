# F02 — Đăng ký tài khoản: data/API & UI contract (FW-F02-A)

> **Jira:** SCRUM-11 · **Sprint:** FW-W1 – Foundation · **Phụ thuộc:** FW-PL-02 (schema/migrations), FW-PL-03 (API conventions), FW-PL-05 (Supabase setup/RLS/secrets)
>
> **Trạng thái:** Contract chờ peer review. Chưa có code Android/backend cho luồng đăng ký. Tài liệu này **không** tạo endpoint mới; nó chốt cách Android dùng Supabase Auth + trigger `private.handle_new_user()` đã có trong migration.

## 1. Phạm vi

| Trong phạm vi F02 | Ngoài phạm vi (feature khác) |
|---|---|
| Form đăng ký Email/Password + tên + tên tủ đầu tiên | Đăng nhập (F01), quên mật khẩu (F04) |
| Validation phía client, map lỗi Supabase Auth sang lỗi app | Google OAuth lần đầu → `ensure_default_fridge` (luồng Splash/Sign-in) |
| Tạo `profiles`, `user_settings`, tủ `OWNER` đầu tiên qua trigger | Facebook login (**TBD** theo `DECISIONS.md`) |
| UiState, edge cases, test cases/fixtures | Lưu bằng chứng đồng ý điều khoản (chưa có cột trong schema v1) |

## 2. Quyết định kỹ thuật

| # | Quyết định | Lý do |
|---|---|---|
| D1 | **Android gọi trực tiếp Supabase Auth** (`signUp` email/password) bằng publishable key; **không** gọi Express `/auth/register`. | Trigger `on_auth_user_created` đã tạo profile, settings và tủ `OWNER` **trong cùng transaction** với `auth.users`. Backend không thêm nghiệp vụ nào → theo task "chỉ tạo backend endpoint khi nghiệp vụ cần". Cùng hướng với `SupabaseAuthRepositoryImpl` ở nhánh F15-A. `/auth/register` trong OpenAPI (PL-03) giữ trạng thái *contract-only*. |
| D2 | Gửi `name` và `fridge_name` trong **user metadata** (`options.data`). | Trigger đọc `raw_user_meta_data->>'name'` (hoặc `full_name`) và `->>'fridge_name'`. Không có metadata `fridge_name` thì **không** tạo tủ. |
| D3 | **UI tinh gọn 3 trường + checkbox điều khoản (Option 1)**: `Full Name`, `Email`, `Password`, checkbox đồng ý Điều khoản & Chính sách + nút Google OAuth, khớp thiết kế Auth suite mới (`Create Account`). | Khi người dùng bỏ trống `fridgeName` trên UI, `ValidateSignUpFormUseCase` tự sinh `fridgeName = "Tủ lạnh của <name>".take(100)` (fallback `"Tủ lạnh của tôi"`) để trigger `handle_new_user()` luôn tạo tủ `OWNER` mặc định hợp lệ; `confirmPassword: String? = null` (chỉ kiểm tra khớp khi khác `null`) và `acceptedTerms` mặc định `false` (bắt buộc người dùng chủ động tick đồng ý trước khi đăng ký). |
| D4 | Mật khẩu tối thiểu **8** ký tự, tối đa **72**. | Khớp `RegisterRequest.password.minLength = 8` (PL-03). 72 là giới hạn bcrypt của Supabase Auth. Nhánh F15-A đang dùng `MIN_PASSWORD_LENGTH = 6` cho đăng nhập → **cần thống nhất** về 8. |
| D5 | Hỗ trợ cả 2 cấu hình **Confirm email** của Supabase (bật/tắt). | Cấu hình nằm ở dashboard, không ở repo. Khi bật, `signUp` trả user **không có session** → UI phải có trạng thái "Kiểm tra email". |
| D6 | Sau khi có session, nếu `user_settings.active_fridge_id IS NULL` thì gọi `ensure_default_fridge()`. | Lưới an toàn khi metadata thiếu/sai; RPC idempotent (advisory lock + kiểm tra tủ có sẵn). |

## 3. Luồng nghiệp vụ

### 3.1. Happy path

```mermaid
sequenceDiagram
  actor U as Người dùng
  participant S as SignUpScreen
  participant VM as SignUpViewModel
  participant UC as SignUpUseCase
  participant R as AuthRepository (Supabase)
  participant A as Supabase Auth
  participant DB as Postgres trigger

  U->>S: Nhập 5 trường + tick điều khoản, bấm "Đăng ký"
  S->>VM: onSubmit()
  VM->>UC: validate(form)
  UC-->>VM: hợp lệ
  VM->>R: signUp(SignUpRequest)
  R->>A: signUp(email, password, data={name, fridge_name})
  A->>DB: INSERT auth.users
  DB->>DB: handle_new_user(): profiles + user_settings + fridges + fridge_members(OWNER) + active_fridge_id
  A-->>R: user (+ session nếu tắt Confirm email)
  alt Có session
    R-->>VM: SignUpOutcome.SignedIn
    VM-->>S: SubmitStatus.Success → điều hướng Inventory
  else Không session (Confirm email bật)
    R-->>VM: SignUpOutcome.ConfirmationRequired(email)
    VM-->>S: SubmitStatus.AwaitingEmailConfirmation
  end
```

Các bước:

1. Client chuẩn hóa: `trim()` cho họ tên, tên tủ, email; email chuyển `lowercase`. **Không** trim mật khẩu.
2. Validate theo §4.2. Có lỗi → hiển thị dưới từng ô, **không** gọi mạng.
3. Đặt `SubmitStatus.Submitting`, khóa nút để tránh bấm đúp.
4. Gọi Supabase Auth `signUp` với metadata §4.1.
5. Trigger tạo dữ liệu (§5). Nếu trigger lỗi, toàn bộ `INSERT auth.users` rollback → Supabase trả lỗi, không có tài khoản "nửa vời".
6. Có session → đọc `user_settings.active_fridge_id`; nếu `NULL` gọi `ensure_default_fridge()` (D6) → điều hướng Inventory, xóa SignUp khỏi back stack.
7. Không session → màn thông báo "Đã gửi email xác nhận tới …", nút "Mở ứng dụng email" và "Quay lại đăng nhập".

### 3.2. Edge cases

| ID | Tình huống | Hành vi mong đợi |
|---|---|---|
| E1 | Email đã đăng ký, **Confirm email tắt** | Supabase trả lỗi `user_already_exists`/`email_exists` → `SignUpError.EmailAlreadyRegistered`, lỗi gắn ô Email: "Email này đã được đăng ký. Hãy đăng nhập." kèm link sang Đăng nhập. |
| E2 | Email đã đăng ký, **Confirm email bật** | Supabase **cố ý trả thành công** với user giả (`identities` rỗng) để chống dò email → app hiển thị **giống E-happy** "Kiểm tra email". **Không** được tiết lộ email đã tồn tại. |
| E3 | Mật khẩu và xác nhận không khớp | Lỗi client ở ô Xác nhận: "Mật khẩu xác nhận không khớp." Không gọi mạng. |
| E4 | Mật khẩu < 8 ký tự, hoặc Supabase trả `weak_password` (chính sách dashboard chặt hơn) | Lỗi ở ô Mật khẩu: "Mật khẩu cần ít nhất 8 ký tự." / thông điệp theo `reasons` của Supabase. |
| E5 | Tên tủ rỗng/chỉ có khoảng trắng hoặc > 100 ký tự | Lỗi client ở ô Tên tủ. (Phía DB: trigger bỏ qua tạo tủ nếu rỗng, cắt còn 100 ký tự nếu dài — client phải chặn trước để không mất dữ liệu người dùng.) |
| E6 | Chưa tick điều khoản | Nút "Đăng ký" **disabled**; nếu vẫn submit (test) → `fieldErrors[TERMS]`. |
| E7 | Mất mạng / timeout | `SignUpError.Network`, banner "Không có kết nối. Thử lại." Giữ nguyên dữ liệu đã nhập (trừ khi người dùng rời màn). Retry gửi lại cùng payload. |
| E8 | Gửi quá nhiều lần (`over_email_send_rate_limit`, HTTP 429) | `SignUpError.RateLimited`: "Bạn thao tác quá nhanh, thử lại sau ít phút." |
| E9 | Đăng ký bị tắt trên project (`signup_disabled`) | `SignUpError.SignUpDisabled`: "Hiện chưa mở đăng ký." |
| E10 | Có session nhưng `active_fridge_id` NULL | Gọi `ensure_default_fridge()`; nếu RPC lỗi → vẫn vào app, Inventory hiển thị trạng thái "Chưa có tủ" với nút tạo tủ (F06). |
| E11 | Bấm "Đăng ký" 2 lần liên tiếp | Lần 2 bị bỏ qua khi `SubmitStatus.Submitting`. |

## 4. Contract dữ liệu

### 4.1. Transport — Supabase Auth `signUp`

Client gửi qua Supabase SDK (không tự dựng HTTP). Tương đương REST `POST {SUPABASE_URL}/auth/v1/signup`:

```json
{
  "email": "nam@example.com",
  "password": "matkhau123",
  "data": {
    "name": "Nguyễn Hoàng Nam",
    "fridge_name": "Tủ nhà Nam"
  }
}
```

- Header `apikey` là **publishable/anon key**. Tuyệt đối không dùng service-role key trong APK.
- `data` chỉ chứa `name` và `fridge_name` (snake_case, khớp trigger). **Không** gửi `role`, `fridge_id`, `user_id` hay cờ quyền nào: metadata do user tự điền nên không được tin cho phân quyền.
- Response thành công: `user.id` (UUID), `user.email`, `session` (`null` khi Confirm email bật).

### 4.2. Quy tắc validation (client)

| Trường | Chuẩn hóa | Quy tắc | Thông báo lỗi |
|---|---|---|---|
| `name` | `trim()` | 1–100 ký tự | "Vui lòng nhập họ tên." / "Họ tên tối đa 100 ký tự." |
| `fridge_name` | `trim()` | 1–100 ký tự (khớp `CHECK` của `fridges.name`) | "Vui lòng đặt tên tủ lạnh." / "Tên tủ tối đa 100 ký tự." |
| `email` | `trim().lowercase()` | Regex `^[^\s@]+@[^\s@]+\.[^\s@]+$`, ≤ 254 ký tự | "Email không hợp lệ." |
| `password` | không đổi | 8–72 ký tự | "Mật khẩu cần ít nhất 8 ký tự." / "Mật khẩu tối đa 72 ký tự." |
| `confirm_password` | không đổi | bằng `password` | "Mật khẩu xác nhận không khớp." |
| `accept_terms` | — | `true` | "Bạn cần đồng ý Điều khoản & Chính sách quyền riêng tư." |

Validate khi bấm Đăng ký; sau lần submit đầu, validate lại từng ô khi người dùng sửa (không báo lỗi lúc vừa mở form).

### 4.3. Domain (Kotlin, package `feature/auth`)

Domain **không** phụ thuộc Supabase SDK; repository map SDK → domain.

```kotlin
data class SignUpRequest(
    val name: String,
    val fridgeName: String,
    val email: String,
    val password: String,
)

sealed interface SignUpOutcome {
    data object SignedIn : SignUpOutcome
    data class ConfirmationRequired(val email: String) : SignUpOutcome
}

sealed interface SignUpError {
    data object EmailAlreadyRegistered : SignUpError
    data object InvalidEmail : SignUpError
    data class WeakPassword(val reasons: List<String>) : SignUpError
    data object RateLimited : SignUpError
    data object SignUpDisabled : SignUpError
    data object Network : SignUpError
    data object Unknown : SignUpError
}

class SignUpException(val error: SignUpError) : Exception()

// Mở rộng interface AuthRepository của nhánh F15-A (signIn/signOut/sessionState)
interface AuthRepository {
    suspend fun signUp(request: SignUpRequest): SignUpOutcome // ném SignUpException
}
```

Use case: `ValidateSignUpFormUseCase` (thuần Kotlin, trả `Map<SignUpField, SignUpFieldError>`) và `SignUpUseCase` (chuẩn hóa → validate → gọi repository → `ensureActiveFridge` khi `SignedIn`).

### 4.4. Map lỗi Supabase Auth → `SignUpError`

| Supabase `error_code` / tình huống | HTTP | `SignUpError` |
|---|---:|---|
| `user_already_exists`, `email_exists` | 422 | `EmailAlreadyRegistered` |
| `weak_password` | 422 | `WeakPassword(reasons)` |
| `email_address_invalid`, `validation_failed` | 400/422 | `InvalidEmail` |
| `over_email_send_rate_limit`, `over_request_rate_limit` | 429 | `RateLimited` |
| `signup_disabled`, `email_provider_disabled` | 422 | `SignUpDisabled` |
| IOException / timeout / không có mạng | — | `Network` |
| Còn lại (gồm lỗi 500 do trigger) | 5xx | `Unknown` |

Log chỉ ghi `error_code` và HTTP status; **không** log email, mật khẩu, token hay body đầy đủ.

## 5. Contract cơ sở dữ liệu (đã có trong migration, không đổi)

Trigger `private.handle_new_user()` — [`20261118000002_core_tables_and_constraints.sql`](../../supabase/migrations/20261118000002_core_tables_and_constraints.sql) — chạy `AFTER INSERT ON auth.users`, `SECURITY DEFINER`:

| Bảng | Dữ liệu được tạo |
|---|---|
| `public.profiles` | `id = auth.users.id`, `email`, `name = COALESCE(metadata.full_name, metadata.name, '')`, `avatar_url` |
| `public.user_settings` | Giá trị mặc định (`reminder_lead_days = 3`, `timezone = 'Asia/Ho_Chi_Minh'`, …) |
| `public.fridges` | Chỉ khi `btrim(fridge_name) <> ''`: `owner_id = user`, `name = left(fridge_name, 100)` |
| `public.fridge_members` | `(fridge_id, user_id, role = 'OWNER', invited_by = user)` |
| `public.user_settings.active_fridge_id` | Tủ vừa tạo |

- Tất cả nằm trong transaction của `INSERT auth.users`: lỗi ở bất kỳ bước nào → không tạo tài khoản.
- RLS: client đọc được `profiles`/`user_settings` của chính mình và `fridges`/`fridge_members` của tủ mình là thành viên. Client **không** `INSERT` trực tiếp vào các bảng này.
- Khi Confirm email bật, dữ liệu trên được tạo **ngay khi đăng ký** (trước khi xác nhận). User chưa xác nhận không có session nên không đọc được.

## 6. UI contract

Tham chiếu bố cục: [UI_REFERENCE.md §03](../UI_REFERENCE.md) và [`03-auth-sign-up.png`](../../assets/03-auth-sign-up.png); token theo [DESIGN_SYSTEM.md](../DESIGN_SYSTEM.md).

- Thêm ô **Họ tên** (icon người) phía trên ô **Tên tủ lạnh**; đổi icon ô Tên tủ sang icon tủ lạnh/nhà để tránh nhầm (D3).
- Nút Facebook **ẩn** cho tới khi chốt. Nút Google chuyển sang luồng OAuth (không thuộc F02).
- Tên thành phần: `SignUpRoute` (Hilt + điều hướng) → `SignUpViewModel` → `SignUpScreen` (stateless).

```kotlin
enum class SignUpField { NAME, FRIDGE_NAME, EMAIL, PASSWORD, CONFIRM_PASSWORD, TERMS }

data class SignUpUiState(
    val name: String = "",
    val fridgeName: String = "",
    val email: String = "",
    val password: String = "",
    val confirmPassword: String = "",
    val acceptedTerms: Boolean = false,
    val isPasswordVisible: Boolean = false,
    val fieldErrors: Map<SignUpField, String> = emptyMap(),
    val submitStatus: SubmitStatus = SubmitStatus.Idle,
) {
    val canSubmit: Boolean get() = acceptedTerms && submitStatus !is SubmitStatus.Submitting
}

sealed interface SubmitStatus {
    data object Idle : SubmitStatus
    data object Submitting : SubmitStatus
    data object Success : SubmitStatus                     // điều hướng một lần rồi về Idle
    data class AwaitingEmailConfirmation(val email: String) : SubmitStatus
    data class Failed(val message: String) : SubmitStatus  // banner lỗi chung (E7–E9, Unknown)
}
```

| Trạng thái | Hiển thị |
|---|---|
| `Idle` | Form; nút Đăng ký enable khi `canSubmit` |
| `Submitting` | Nút hiện progress, mọi ô `enabled = false` |
| `fieldErrors` khác rỗng | `supportingText` màu `error` dưới ô tương ứng |
| `Failed` | Banner/snackbar lỗi + nút Thử lại; giữ dữ liệu đã nhập |
| `AwaitingEmailConfirmation` | Màn thông báo kèm email đã nhập |
| `Success` | Điều hướng Inventory, `popUpTo(SignUp) { inclusive = true }` |

Mật khẩu không được lưu qua `SavedStateHandle` hay log; xoay màn hình có thể giữ bằng ViewModel (bộ nhớ) nhưng không ghi đĩa.

## 7. Test cases & fixtures

### 7.1. Fixtures

```kotlin
val VALID_SIGN_UP = SignUpRequest(
    name = "Nguyễn Hoàng Nam",
    fridgeName = "Tủ nhà Nam",
    email = "nam@example.com",
    password = "matkhau123",
)
// Biến thể: name/fridgeName = "   ", fridgeName = "a".repeat(101), email = "nam@", password = "1234567"
```

Fake repository cho ViewModel test nhận kịch bản: `SignedIn`, `ConfirmationRequired`, `throw SignUpException(EmailAlreadyRegistered)`, `throw IOException()`.

### 7.2. Unit — `ValidateSignUpFormUseCase`

| TC | Input | Kỳ vọng |
|---|---|---|
| V1 | `VALID_SIGN_UP`, `confirm = password`, terms = true | Không lỗi |
| V2 | `name = "   "` | `NAME` lỗi bắt buộc |
| V3 | `fridgeName = "a".repeat(101)` | `FRIDGE_NAME` lỗi độ dài |
| V4 | `email = "  Nam@Example.com "` | Hợp lệ, chuẩn hóa thành `nam@example.com` |
| V5 | `email = "nam@"` | `EMAIL` lỗi |
| V6 | `password = "1234567"` (7) / `"x".repeat(73)` | `PASSWORD` lỗi |
| V7 | `confirm ≠ password` | `CONFIRM_PASSWORD` lỗi |
| V8 | `password = " matkhau123 "` | Giữ nguyên khoảng trắng (không trim) |
| V9 | `acceptedTerms = false` | `TERMS` lỗi |

### 7.3. Unit — `SignUpViewModel` (fake repository)

| TC | Kịch bản | Chuỗi trạng thái kỳ vọng |
|---|---|---|
| M1 | Repo trả `SignedIn` | `Idle → Submitting → Success` |
| M2 | Repo trả `ConfirmationRequired` | `Idle → Submitting → AwaitingEmailConfirmation("nam@example.com")` |
| M3 | Repo ném `EmailAlreadyRegistered` | `Submitting → Idle`, `fieldErrors[EMAIL]` có thông điệp E1 |
| M4 | Repo ném `IOException` | `Submitting → Failed`, dữ liệu form giữ nguyên |
| M5 | Form lỗi | Repo **không** được gọi (verify 0 lần) |
| M6 | Gọi `onSubmit()` 2 lần khi đang `Submitting` | Repo được gọi đúng 1 lần |

### 7.4. Unit — map lỗi trong repository

Mỗi dòng ở §4.4 là một test: dựng exception SDK với `error_code` tương ứng → assert đúng `SignUpError`.

### 7.5. Database — trigger đăng ký

File [`supabase/tests/f02_sign_up_trigger.sql`](../../supabase/tests/f02_sign_up_trigger.sql) (chạy sau migrations, trong transaction, `ROLLBACK` cuối file):

| TC | Metadata | Kỳ vọng |
|---|---|---|
| DB1 | `name` + `fridge_name` hợp lệ | 1 profile đúng tên, 1 settings, 1 tủ, member `OWNER`, `active_fridge_id` = tủ đó |
| DB2 | `fridge_name = "   "` | Có profile/settings, **0** tủ, `active_fridge_id IS NULL` |
| DB3 | `fridge_name` 120 ký tự | Tên tủ dài đúng 100 ký tự |
| DB4 | Không có `name`/`full_name` | `profiles.name = ''` |
| DB5 | `full_name` và `name` cùng có | Ưu tiên `full_name` |

### 7.6. Smoke test với Supabase thật (Definition of Done)

1. Dùng email test riêng (không dùng email cá nhân). Đăng ký qua app debug.
2. Trên Supabase SQL Editor, kiểm tra `profiles`, `user_settings`, `fridges`, `fridge_members` của user mới đúng như DB1.
3. Thử E1/E2 với cùng email; thử E7 bằng chế độ máy bay.
4. Lưu ảnh màn hình (che email) và log vào `docs/evidence/f02/`. Xóa user test sau khi xong.

## 8. Truy vết acceptance criteria

| Tiêu chí SCRUM-11 | Đáp ứng tại |
|---|---|
| Workflow happy-path + ≥ 2 edge cases | §3.1, §3.2 (E1–E11) |
| DTO + API contract / Supabase data access | §4, §5 |
| Test cases/fixtures | §7, `supabase/tests/f02_sign_up_trigger.sql` |

## 9. Câu hỏi cần nhóm chốt khi review

1. **Thêm ô Họ tên** vào form đăng ký (D3)? Nếu không, `profiles.name` rỗng và tủ mặc định (OAuth) sẽ có tên "Tủ lạnh của bạn".
2. **Confirm email** trên Supabase project đang bật hay tắt? Ảnh hưởng E1/E2 và màn "Kiểm tra email".
3. **Độ dài mật khẩu tối thiểu = 8** cho cả đăng ký và đăng nhập (nhánh F15-A đang dùng 6); cấu hình "Minimum password length" trong Supabase Auth phải khớp.
4. Có cần **lưu thời điểm đồng ý điều khoản** không? Nếu có, cần thêm cột vào schema (ngoài phạm vi v1).
5. Khi PL-03 merge, sửa ví dụ `/auth/register` trong `backend/openapi.yaml`: request example đang thiếu `fridge_name`, và response example (`user`, `active_fridge_id`) không khớp schema `CreateFridgeResult` (`fridge_id`, `name`, `role`).
