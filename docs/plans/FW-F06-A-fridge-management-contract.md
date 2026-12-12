# [FW-F06-A] Quản lý và chuyển đổi tủ lạnh — Data/API & UI Contract (v2 — Đồng bộ Data Model v1 & OpenAPI PL-03)

- **Owner:** Đặng Quang Huy (MSSV 24120322)
- **Sprint:** FW-W1
- **Feature:** F06 (Contract cho F06-A, triển khai full-stack cho F06-B)
- **Trạng thái:** Đã đồng bộ với `origin/develop` (PR #12 Backend, PR #13 Design System, PR #14 Supabase Schema/RLS/RPC) & `PL-03` OpenAPI 3.1

---

## 1. Phạm vi & Kiến trúc (Hướng kết hợp Express TypeScript + Supabase)

### 1.1. Phạm vi F06
- **Bao gồm:**
  - Xem danh sách các tủ lạnh user là thành viên (`OWNER`, `EDITOR`, `VIEWER`).
  - Tạo tủ lạnh mới (người tạo mặc định là `OWNER`, có `Idempotency-Key` chống tạo trùng khi retry/double-tap).
  - Đổi tên tủ lạnh (chỉ `OWNER` có quyền).
  - Chuyển đổi tủ lạnh hiện tại và **ghi nhớ bền vững** qua `public.user_settings.active_fridge_id` trên Supabase (đảm bảo nhất quán sau refresh/relogin).
  - Hiển thị màn hình `Empty` để user tự bấm tạo tủ khi danh sách tủ trống.
  - Phân quyền truy cập theo thành viên (`OWNER` vs `EDITOR` vs `VIEWER`) ở cả UI, Express API và Supabase RLS.
- **Ngoài phạm vi F06 (để sang task Family/Sharing):**
  - Mời thành viên qua `invite_code`, tham gia tủ bằng mã, đổi role/kick thành viên, xóa tủ lạnh.

### 1.2. Phân chia trách nhiệm
- **Supabase Auth:** Xác thực người dùng, cấp JWT (`access_token`).
- **Supabase PostgreSQL + RLS + RPC (`supabase/migrations/`):** Lưu trữ `fridges`, `fridge_members`, `user_settings`; thực thi `public.create_fridge`, `public.ensure_default_fridge`, và RLS.
- **Node.js/Express TypeScript (`backend/`):** Xác thực JWT người dùng (`Authorization: Bearer <jwt>`), validate input bằng Zod, kiểm tra rule **không trùng tên tủ** (`409 CONFLICT`), và chuyển tiếp lời gọi sang Supabase PostgREST/RPC bằng **JWT của chính user** (không dùng `service_role` để giữ nguyên RLS).
- **Android Client (`app/`):** Theo Clean Architecture (`FridgeScreen` → `FridgeViewModel` → UseCases → `FridgeRepository` → `FridgeApiService` Retrofit), dùng Design System chính thức (`FridgeWiseTheme`, `FridgeWiseCard`, `FridgeWiseShapes`, `Typography`).

---

## 2. Data Model & Validation Rules

### 2.1. Database Schema (theo `supabase/migrations/20261118000002_core_tables_and_constraints.sql`)
- `public.fridges`: `id (uuid)`, `owner_id (uuid)`, `name (text, 1..100)`, `invite_code (text, ẩn khỏi SELECT *)`, `created_at`, `updated_at`.
- `public.fridge_members`: `(fridge_id, user_id)` PK, `role IN ('OWNER', 'EDITOR', 'VIEWER')`, `invited_by`, `joined_at`.
- `public.user_settings`: `user_id (uuid PK)`, `expiry_reminder_enabled`, `reminder_lead_days (3|5|7)`, `quiet_hours_start`, `quiet_hours_end`, `timezone`, `active_fridge_id (uuid NULLABLE, FK -> fridges(id) ON DELETE SET NULL)`.

### 2.2. Validation Rules (Enforce ở cả Android Client và Express Server)
1. **`name` (Tên tủ lạnh):**
   - Trim khoảng trắng đầu/cuối; gộp nhiều khoảng trắng liên tiếp thành 1 khoảng trắng.
   - Độ dài sau chuẩn hóa: **`1..100` ký tự**.
   - **Không cho phép trùng tên** (so sánh `LOWER(TRIM(name))`, không phân biệt hoa/thường) trong danh sách các tủ user đang tham gia (`OWNER` / `EDITOR` / `VIEWER`).
     - Khi đổi tên: kiểm tra `id != current_fridge_id` (đổi hoa/thường hoặc giữ nguyên tên của chính tủ đó được phép).
2. **`fridge_id` / `active_fridge_id`:** UUID hợp lệ (hoặc `null` cho `active_fridge_id`).
3. **`Idempotency-Key` (Header cho `POST /api/v1/fridges`):** Bắt buộc, 1..128 ký tự (Android sinh UUID v4).

---

## 3. Ma trận phân quyền (Authorization Matrix)

| Hành động | `OWNER` | `EDITOR` | `VIEWER` | Người ngoài tủ | Nơi kiểm tra |
|---|:---:|:---:|:---:|:---:|---|
| Xem danh sách tủ của mình | ✅ | ✅ | ✅ | ❌ | Supabase RLS (`fridge_members.user_id = auth.uid()`) |
| Chọn / chuyển làm tủ hiện tại | ✅ | ✅ | ✅ | ❌ (`403`) | Express service + RLS `user_settings_update_own` |
| Tạo tủ mới | ✅ | ✅ | ✅ | ✅ (tự thành `OWNER`) | Auth JWT + Express + RPC `create_fridge` |
| Đổi tên tủ | ✅ | ❌ (`403`) | ❌ (`403`) | ❌ (`404`/`403`) | UI ẩn nút + Express check + RLS `fridges_update_owner` |
| Xem / tạo mã mời (F06-D) | ✅ | ❌ (`403`) | ❌ (`403`) | ❌ (`404`) | UI chỉ hiện cho OWNER + Express check + RPC `has_fridge_role(OWNER)` |
| Tham gia bằng mã mời | — | — | — | ✅ (thành thành viên theo RPC) | RPC `join_fridge_by_invite_code` (khóa tạm sau 5 lần sai) |

---

## 4. API & DTO Contract (Đồng bộ `backend/openapi.yaml` & `backend/src/utils/apiResponse.ts`)

Mọi endpoint yêu cầu header `Authorization: Bearer <supabase_jwt>`.

### 4.1. Response Envelope chuẩn
- **Thành công:** `{ "success": true, "data": ... }`
- **Lỗi:**
```json
{
  "success": false,
  "error": {
    "code": "CONFLICT",
    "message": "Tên tủ lạnh đã tồn tại. Vui lòng chọn tên khác.",
    "details": { "field": "name", "reason": "FRIDGE_NAME_DUPLICATE" },
    "requestId": "req-uuid"
  }
}
```

### 4.2. Endpoints
1. **`GET /api/v1/fridges`**
   - Response `200 OK`: `{ "success": true, "data": [{ "id": "uuid", "name": "Tủ nhà", "role": "OWNER" }] }`
2. **`POST /api/v1/fridges`**
   - Header: `Idempotency-Key: <uuid>` (bắt buộc)
   - Body: `{ "name": "Tủ phòng trọ" }`
   - Logic: Validate `1..100` → Check trùng tên (`409 CONFLICT`, `reason: FRIDGE_NAME_DUPLICATE`) → gọi RPC `public.create_fridge(p_name, p_idempotency_key)`.
   - Response `201 Created`: `{ "success": true, "data": { "fridge_id": "uuid", "name": "Tủ phòng trọ", "role": "OWNER" } }`
3. **`POST /api/v1/fridges/default`**
   - Gọi RPC `public.ensure_default_fridge()`.
   - Response `200 OK`: `{ "success": true, "data": { "created": false, "fridge_id": "uuid" } }`
4. **`PATCH /api/v1/fridges/{fridge_id}`**
   - Body: `{ "name": "Tủ bếp tầng 2" }`
   - Logic: Check membership & `role === 'OWNER'` (`404`/`403`) → Validate `1..100` → Check trùng tên với tủ khác (`409 CONFLICT`) → Update `public.fridges.name`.
   - Response `200 OK`: `{ "success": true, "data": { "id": "uuid", "name": "Tủ bếp tầng 2", "role": "OWNER" } }`
5. **`GET /api/v1/settings`**
   - Response `200 OK`: `{ "success": true, "data": { "user_id": "uuid", "expiry_reminder_enabled": true, "reminder_lead_days": 3, "quiet_hours_start": "20:00:00", "quiet_hours_end": "08:00:00", "timezone": "Asia/Ho_Chi_Minh", "active_fridge_id": "uuid-or-null" } }`
6. **`PATCH /api/v1/settings`**
   - Body: `{ "active_fridge_id": "uuid" }` (hoặc các trường setting khác)
   - Logic: Kiểm tra user là thành viên của `active_fridge_id` (`403 FORBIDDEN` nếu không) → Update `public.user_settings`.
   - Response `200 OK`: `{ "success": true, "data": UserSettings }`
7. **`GET /api/v1/fridges/{fridge_id}/invite-code`** (FW-F06-D)
   - Logic: Check membership & `role === 'OWNER'` (`404`/`403`) → RPC `public.get_fridge_invite_code(p_fridge_id)`.
   - Response `200 OK`: `{ "success": true, "data": { "fridge_id": "uuid", "invite_code": "ABCD2345" | null, "expires_at": "ISO" | null, "rotated_at": "ISO" | null, "is_expired": false } }` — mã hết hạn hoặc chưa có trả `invite_code: null`, `is_expired: true`.
8. **`POST /api/v1/fridges/{fridge_id}/invite-code`** (FW-F06-D)
   - Body (tùy chọn): `{ "ttl_days": 7 }` (số nguyên `1..30`, mặc định 7; sai → `400`).
   - Logic: Check membership & `role === 'OWNER'` (`404`/`403`) → RPC `public.rotate_fridge_invite_code(p_fridge_id, p_ttl_days)`; mã cũ hết hiệu lực ngay.
   - Response `200 OK`: `{ "success": true, "data": { "fridge_id": "uuid", "invite_code": "ABCD2345", "expires_at": "ISO", "rotated_at": "ISO" } }`

---

## 5. Quy tắc đồng bộ `active_fridge_id` & UI State (`FridgeListUiState`)

1. Khi mở màn Quản lý tủ (`loadFridges()`): gọi `GET /api/v1/fridges` và `GET /api/v1/settings`.
2. Nếu danh sách tủ **rỗng**: hiển thị trạng thái **`Empty`** để user tự bấm tạo tủ mới.
3. Nếu danh sách tủ có dữ liệu:
   - Nếu `settings.active_fridge_id` nằm trong danh sách → dùng làm `activeFridgeId`.
   - Nếu `settings.active_fridge_id` là `null` hoặc **không còn nằm trong danh sách** (bị xóa/kick) → tự động fallback chọn `fridges.first().id`, gọi `PATCH /api/v1/settings` cập nhật lại server và hiện thông báo nhẹ (Snackbar).
4. Khi user chọn chuyển tủ: gọi `PATCH /api/v1/settings` với `active_fridge_id` mới; nếu thành công cập nhật UI ngay; nếu lỗi `403`/mạng giữ trạng thái cũ và hiện lỗi.
5. Khi user tạo tủ mới thành công: tải lại hoặc chèn tủ mới vào danh sách, đặt `activeFridgeId` sang tủ mới và đồng bộ `PATCH /api/v1/settings` để nhất quán sau refresh/relogin.

---

## 6. Workflows & Edge Cases
- **Happy Path:** Load list + active fridge → Tạo tủ mới → Chuyển tủ → Đổi tên tủ (`OWNER`) → Refresh / Relogin vẫn giữ đúng tủ active.
- **EC-1 (Trùng tên):** `"  tủ nhà  "` trùng `"Tủ nhà"` → chặn ở client + server trả `409 CONFLICT` (`FRIDGE_NAME_DUPLICATE`).
- **EC-2 (Active fridge mất quyền / bị xóa):** `active_fridge_id` không nằm trong `fridges` → fallback sang tủ đầu tiên + sync `PATCH /settings` + Snackbar thông báo; nếu list rỗng → `Empty`.
- **EC-3 (`EDITOR` / `VIEWER` cố đổi tên):** UI ẩn nút đổi tên; nếu gọi API trực tiếp server/RLS trả `403 FORBIDDEN`.
- **EC-4 (Validation / Double-tap / Mất mạng):** Tên rỗng hoặc > 100 ký tự → lỗi inline; `isSubmitting = true` khóa nút submit; gửi `Idempotency-Key` chống tạo đúp; lỗi mạng giữ dialog & nội dung để bấm thử lại.

---

## 7. Checklist Kiểm thử & DoD (FW-F06-B/C)
- [x] Backend: Unit tests (`FridgeService`, `SettingsService`) + Supertest integration tests (`GET/POST/PATCH /fridges`, `GET/PATCH /settings`, 400/401/403/404/409) → `npm run typecheck`, `lint`, `test`, `build` PASS.
- [x] Backend live (F06-C): `backend/test/live/f06.live.test.ts` chạy với Express + Supabase thật, 2 tài khoản (OWNER/MEMBER), 11/11 bước PASS — log `docs/evidence/f06c/api_live_log.md`.
- [x] Android: Unit tests (`ValidateFridgeNameUseCase`, `FridgeManagementViewModelTest` 22 ca gồm 5 ca F06-C) + Compose UI test (`FridgeManagementScreenTest`) → `.\gradlew.bat spotlessCheck lintDebug testDebugUnitTest assembleDebug assembleDebugAndroidTest` PASS.
- [x] Smoke test end-to-end với Express local + Supabase thật trên Emulator (ảnh + logcat `docs/evidence/f06c/smoke/`).
- [x] Không hardcode secrets / `service_role` key trong repo hay APK (tài khoản test chỉ truyền qua biến môi trường).

Báo cáo F06-C: [`docs/evidence/f06c/REPORT.md`](../evidence/f06c/REPORT.md).

## 8. Kiểm thử tích hợp & hướng dẫn sử dụng (FW-F06-C)

### 8.1. Ma trận kiểm thử

| ID | Loại | Kịch bản | Kỳ vọng | Nơi kiểm |
|---|---|---|---|---|
| T-H1 | Happy | OWNER tạo tủ → đổi tên → chọn làm tủ hiện tại → đọc lại `/settings` | `201` → `200` → `active_fridge_id` = tủ mới, đọc lại vẫn đúng | Live S2, S4, S5 |
| T-H2 | Happy | Thành viên tham gia bằng mã mời (có khoảng trắng, chữ thường) rồi chọn tủ đó | `JOINED` (vai trò khác OWNER), lần 2 `ALREADY_MEMBER`, chọn tủ `200` | Live S8, S10 |
| T-H3 | Happy | Ghi nhớ tủ hiện tại qua khởi động lại app | Mở lại app vẫn đúng tủ đã chọn | Smoke 06–08, VM test (a) |
| T-E1 | Edge | Trùng tên (khác hoa thường/khoảng trắng), tên rỗng, thiếu `Idempotency-Key` | `409 FRIDGE_NAME_DUPLICATE`, `400`, `400` | Live S3 |
| T-E2 | Edge | Người ngoài tủ chọn tủ làm tủ hiện tại (qua API và gọi thẳng PostgREST) | `403`; RLS chặn, giá trị không đổi | Live S6 |
| T-E3 | Edge | Thành viên không phải OWNER đổi tên (qua API và gọi thẳng PostgREST) | `403`; RLS cập nhật 0 dòng, tên không đổi | Live S9, VM test (c) |
| T-E4 | Edge | `fridge_id` sai định dạng / không tồn tại | `400` / `404` | Live S7 |
| T-E5 | Edge | Mã mời sai | `400 INVALID_OR_EXPIRED` | Live S8 |
| T-E6 | Edge | Không có hoặc sai token | `401` | Live S11 |
| T-E7 | Edge | Chuyển tủ lỗi mạng | Giữ tủ cũ + báo lỗi | VM test (b) |
| T-E8 | Edge | Đổi tên trùng tên tủ khác | Lỗi inline trong sheet | VM test (d) |
| T-E9 | Edge | Chọn lại tủ đang dùng | Không gọi API | VM test (e) |

### 8.2. Chạy lại test live

Chỉ chạy khi cần evidence; test tạo 1–2 tủ tạm và tự xóa, tự trả lại tủ đang dùng ban đầu của cả 2 tài khoản.

```powershell
cd backend
$env:F06_LIVE = '1'
$env:F06_OWNER_EMAIL = '<email chủ tủ>';   $env:F06_OWNER_PASSWORD = '<mật khẩu>'
$env:F06_MEMBER_EMAIL = '<email thành viên>'; $env:F06_MEMBER_PASSWORD = '<mật khẩu>'
npm run test:live
```

`SUPABASE_URL`/`SUPABASE_ANON_KEY` đọc từ `backend/.env`. Không ghi email/mật khẩu vào file; thiếu biến môi trường thì test tự bỏ qua (CI không chạy).

### 8.3. Hướng dẫn sử dụng màn Quản lý tủ

- **Mở:** Tài khoản → *Quản lý tủ lạnh*, hoặc nút *Quản lý tủ* ở màn Tủ lạnh.
- **Tạo tủ:** ô *Tạo tủ mới* → nhập tên (1–100 ký tự, không trùng) → tủ mới tự thành tủ đang dùng.
- **Tham gia tủ:** ô *Nhập mã mời* (hoặc tab *Được chia sẻ*) → nhập mã 6–16 ký tự do chủ tủ gửi. Sai 5 lần sẽ bị khóa tạm 15 phút.
- **Chuyển tủ:** chạm thẻ tủ hoặc nút chọn ở góc phải. Tủ đang dùng được lưu trên server nên đăng nhập lại / mở lại app vẫn giữ.
- **Đổi tên:** nút cài đặt trên thẻ → sửa tên. Chỉ chủ tủ (OWNER) đổi được; thành viên chỉ xem.
- **Mời thành viên (F06-D):** chủ tủ mở nút cài đặt trên thẻ → mục *Mời thành viên* hiện mã mời và ngày hết hạn. *Sao chép* để dán cho người khác, *Chia sẻ* để gửi qua Zalo/Messenger…, *Tạo mã mới* khi lỡ gửi nhầm (mã cũ hết hiệu lực ngay). Tủ chưa có mã hoặc mã hết hạn thì bấm *Tạo mã mời*. Mã có hạn 7 ngày.

### 8.4. Lỗi đã sửa & hạn chế đã biết

- **Đã sửa (F06-D):** `GET /fridges` trước đây không lọc `user_id`, nên khi tủ có từ 2 thành viên, RLS trả cả dòng thành viên của người khác → danh sách lặp tủ (app crash do trùng key) và vai trò lấy nhầm dòng `OWNER` của chủ tủ. Repository giờ lọc `user_id=eq.<uid>`; Android bỏ trùng theo `id` để phòng thủ. Live test S8 kiểm không trùng id và vai trò đúng.

- **Gửi lại `POST /fridges` cùng `Idempotency-Key` trả `409` thay vì trả lại tủ đã tạo**, vì Express kiểm tra trùng tên trước khi gọi RPC `create_fridge` (RPC vẫn idempotent — đã kiểm bằng live test S2). Ảnh hưởng: khi client retry sau timeout, người dùng thấy lỗi trùng tên dù tủ đã được tạo; tải lại danh sách sẽ thấy tủ. Hướng sửa: chuyển kiểm tra trùng tên vào RPC (cần migration, để task sau).
