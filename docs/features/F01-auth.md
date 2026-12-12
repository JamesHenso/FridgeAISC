# F01-A — Đăng nhập và session

- **Sprint:** `FW-W1`
- **Phạm vi:** Đăng nhập email/password và Google OAuth; khôi phục session; xử lý trạng thái UI và chặn màn hình nghiệp vụ khi chưa đăng nhập.
- **Ngoài phạm vi:** Đăng ký tài khoản, quên/đặt lại mật khẩu, gửi lại email xác nhận.
- **Kiến trúc:** Android Compose/ViewModel/Repository gọi Supabase Kotlin SDK trực tiếp. Không tạo endpoint Auth giả trong Express.

## 1. Workflow

### Email/password

1. App khởi động ở `AuthSessionState.Loading`; Supabase SDK đọc session đã lưu và tự refresh token.
2. Khi không có session (`AuthSessionState.SignedOut`) hoặc refresh thất bại (`AuthSessionState.RefreshFailure`), app hiển thị màn hình đăng nhập; khi thiếu cấu hình Supabase (`AuthSessionState.ConfigurationError`), app hiển thị `AuthUiState.Unavailable` có kiểm soát.
3. Người dùng nhập email và mật khẩu. Client trim/validate email (`ValidateAuthInputUseCase`), kiểm tra mật khẩu không rỗng và tối thiểu 6 ký tự, rồi gọi `signInWith(Email)` với password nguyên văn.
4. Khi Supabase trả session (`AuthSessionState.Authenticated`), `AuthViewModel` gọi RPC `ensure_default_fridge()` idempotent (tự hủy nếu đăng xuất giữa chừng) và `FridgeWiseNavHost` chuyển sang `MainScaffold` được khóa theo `key(session.sessionId)`.

### Google OAuth

1. Người dùng chọn “Tiếp tục với Google”; Supabase SDK mở browser OAuth (PKCE).
2. Supabase redirect về `fridgewise://com.fridgewise.app`; `MainActivity` lọc đúng URI callback, tách bản sao `Intent` đưa vào `handleDeeplinks(..., onError = oauthDeeplinkCoordinator::onCallbackError)` và xóa `intent.data` ngay để không replay mã PKCE khi xoay màn hình.
3. Session được lưu bởi SDK; app thực hiện cùng xử lý authenticated và RPC mặc định như luồng email.

### Đăng xuất và truy cập

- `signOut()` xóa session qua Supabase SDK; session state chuyển về `AuthSessionState.SignedOut`, hủy tác vụ `ensureActiveFridge()` đang chạy và `FridgeWiseNavHost` hủy toàn bộ `MainScaffold` (xóa sạch ViewModel/back stack của tài khoản cũ).
- Guest chỉ thấy `AuthNavHost`. Màn hình chính chỉ hiển thị ở trạng thái `AuthUiState.Authenticated`.

## 2. Edge cases và UI

| Trường hợp | Xử lý |
|---|---|
| Email/mật khẩu sai (`invalid_credentials`) | Tắt loading, giữ email, hiển thị thông báo chung “Email hoặc mật khẩu sai.” |
| Email chưa xác nhận (`email_not_confirmed`) | Tắt loading, hướng dẫn xác nhận qua liên kết trong email. Không có luồng gửi lại trong phạm vi này. |
| Mất mạng / rate limit | Hiển thị thông báo có thể thử lại; không mất nội dung đã nhập. |
| User đóng luồng Google | Trở về màn đăng nhập, không hiện lỗi đỏ. |
| Refresh token hết hạn/bị thu hồi | SDK đưa session về trạng thái guest; điều hướng về đăng nhập và xóa back stack nghiệp vụ. |
| URL/key thiếu | Giữ app build được; adapter báo trạng thái cấu hình Supabase chưa có khi người dùng thử đăng nhập. |

## 3. Validation, DTO và API contract

### Validation phía client

- Email bắt buộc, trim khoảng trắng ngoài, khớp định dạng email.
- Mật khẩu đăng nhập bắt buộc, không trim hoặc đổi nội dung.

### Trạng thái & contract thống nhất (`feature/auth/`)

- `AuthSessionState`: `Loading`, `SignedOut`, `ConfigurationError`, `RefreshFailure`, `Authenticated(sessionId, email)` (với `sessionId` là user ID ổn định, không đổi khi refresh JWT).
- `AuthUiState`: `Loading`, `SignedOut(isSubmitting, errorMessage)`, `Unavailable(message)`, `Authenticated(sessionId, email, errorMessage)`.
- `AuthRepository` (`SupabaseAuthRepositoryImpl`): `sessionState`, `signIn`, `signInWithGoogle`, `signUp`, `ensureActiveFridge`, `signOut`.
- `OAuthDeeplinkCoordinator`: kiểm tra URI callback (`fridgewise://com.fridgewise.app`) và phát lỗi PKCE callback về `AuthViewModel`.
- `ValidateAuthInputUseCase`: chuẩn hóa & kiểm tra email/mật khẩu đăng nhập.
- Cấu hình build hỗ trợ `SUPABASE_PUBLISHABLE_KEY` (ưu tiên) và fallback sang `SUPABASE_ANON_KEY`.

### Supabase request/response

| Nghiệp vụ | Supabase API dùng bởi SDK | Request chính | Response |
|---|---|---|---|
| Email/password | `POST /auth/v1/token?grant_type=password` | `{ "email": string, "password": string }` | Session (`access_token`, `refresh_token`, `expires_at`, `user`) hoặc lỗi Auth |
| Google OAuth | `/auth/v1/authorize?provider=google` + browser callback | OAuth PKCE; không gửi password | SDK đổi callback thành session và persist |
| Fridge mặc định | `POST /rest/v1/rpc/ensure_default_fridge` | `{}` cùng bearer session | `{ "created": boolean, "fridge_id": uuid }` |
| Đăng xuất | `POST /auth/v1/logout?scope=local` | Bearer session | `204` |

Client dùng URL và publishable/anon key từ cấu hình local; không dùng service-role key. Backend nghiệp vụ (nếu có) xác thực `Authorization: Bearer <access_token>`. Không tạo API đăng nhập Express.

## 4. Quyền truy cập và dữ liệu

- Session hợp lệ là điều kiện vào Home/màn nghiệp vụ; guest bị chặn bởi navigation state.
- Supabase RLS dùng `auth.uid()` cho truy cập dữ liệu user. RPC `ensure_default_fridge()` là migration hiện hữu, idempotent và được gọi khi user authenticated.
- F01-A không thêm schema/migration hay endpoint backend mới.

## 5. Test cases và evidence

### Automated tests

| ID | Kịch bản | Kết quả mong đợi |
|---|---|---|
| TC-01 | Email sai định dạng | Validation lỗi, không gọi repository |
| TC-02 | Mật khẩu rỗng | Validation lỗi, không gọi repository |
| TC-03 | Email/password hợp lệ | Repository được gọi, session authenticated, loading kết thúc |
| TC-04 | Sai credentials | Giữ email, hiển thị lỗi chung, loading kết thúc |
| TC-05 | Email chưa xác nhận | Hiển thị hướng dẫn xác nhận email |
| TC-06 | User hủy Google OAuth | Không hiện banner lỗi |
| TC-07 | Fixture session/error | Các fixture hợp đồng tồn tại và parse được |

### Smoke test Supabase

- **Đã xác nhận email/password:** log project ghi nhận RPC `ensure_default_fridge` trả `200`, với JWT `authenticated` và `amr_methods: ["password"]`; danh tính user và dấu vết request đã được lược bỏ khỏi tài liệu.
- **Google OAuth:** chưa smoke test vì project owner chưa có quyền bật/cấu hình provider.
- Build và unit tests đã chạy pass: `:app:testDebugUnitTest`, `:app:assembleDebug`.

### Cấu hình còn lại

1. Đã có `SUPABASE_URL`, `SUPABASE_ANON_KEY` ở cấu hình local và Email provider đã bật.
2. Khi có quyền Google: bật provider ở Supabase Dashboard, cấu hình OAuth credentials phía Dashboard và allow-list `fridgewise://com.fridgewise.app`.
3. Chạy Google OAuth trên emulator/device và ghi nhận kết quả sau khi cấu hình provider.
