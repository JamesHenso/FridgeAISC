# Hợp đồng API v1 — FridgeWise

> **Trạng thái:** Hợp đồng thiết kế cho 25 màn hình theo [Data Model](DATA_MODEL.md), được định nghĩa chi tiết trong [OpenAPI](../backend/openapi.yaml). Hiện Express đã triển khai health routes và nhóm route Quản lý tủ lạnh/Cài đặt (`FW-F06`: `/api/v1/fridges*`, `/api/v1/settings`); các route nghiệp vụ còn lại trong OpenAPI là contract-only (xem mục 10).
>
> **Nguồn dữ liệu:** Schema, RLS, Storage policy và 14 RPC được khai báo trong `supabase/migrations/`. Nội dung ở đây dựa trên các migration trong repo; không khẳng định chúng đã được deploy lên Supabase production.

## 1. Ranh giới giữa API, backend và database

- Express hiện có `GET /health`, `GET /api/v1/health/live` và `GET /api/v1/health`. OpenAPI biểu diễn route root và route versioned bằng server tương ứng.
- `backend/openapi.yaml` là hợp đồng HTTP cho Android và backend. Các route nghiệp vụ trong file cần handler trước khi có thể gọi qua Express.
- Nghiệp vụ ghi tồn kho, gia đình và báo cáo đã có một số SQL RPC atomic trong migrations. Backend tương lai phải gọi đúng RPC bằng JWT người dùng; không tạo logic ghi kho thứ hai hoặc ghi trực tiếp vào `foods`, `stock_events`, `cooking_sessions`.
- Supabase Auth quản lý phiên và tài khoản. Supabase Storage xử lý upload ảnh vào bucket private `receipts`. Trong v1, nhắc hạn chạy trên Android `WorkManager`; cài đặt nhắc được đồng bộ qua `user_settings`.
- Hai phần còn thiếu trong repo là OCR worker/provider và logic matching/gợi ý công thức. OpenAPI đánh dấu các luồng này; không coi mock fixture là chức năng đang chạy.

## 2. Bản đồ 25 màn hình

Bảng này thống nhất tên màn hình trong Data Model với các path và nguồn dữ liệu trong OpenAPI. `Contract-only` nghĩa là đã có hợp đồng, chưa có Express handler. RPC ghi “migration” đã có định nghĩa SQL trong repo.

| # | Màn hình/luồng | Hợp đồng hoặc nguồn dữ liệu | Trạng thái hiện tại |
|---:|---|---|---|
| 1 | Splash / khôi phục phiên | Supabase Auth SDK; backend có `POST /fridges/default` khi cần bảo đảm tủ mặc định | Express đã nối RPC `ensure_default_fridge`; luồng quản lý tủ có thể hiển thị Empty |
| 2 | Đăng nhập | `/auth/login`, `/auth/oauth/{provider}`; OAuth Google | Contract-only; Supabase Auth là nguồn xác thực |
| 3 | Đăng ký | `/auth/register`; Auth trigger tạo profile/settings và tủ OWNER khi có `fridge_name` | Trigger có trong migration; Express route chưa có |
| 4 | Quên/đặt lại mật khẩu | `/auth/forgot-password`, `/auth/reset-password` | Contract-only trên Express; Android xử lý qua Supabase Auth (`fridgewise://reset-password`) |
| 5 | Dashboard tồn kho | Supabase PostgREST `foods` với user JWT/RLS; `GET /settings` + `PATCH /settings` cho active fridge/ngưỡng | Android đọc foods thật và tính summary theo timezone + dashboard threshold; OpenAPI inventory routes còn design-time, Express handlers chưa có |
| 6 | Tìm kiếm tồn kho | Dữ liệu `foods` đã tải từ PostgREST; match tên hiển thị và tên OCR ở Android | Local filter không tạo API riêng; tìm kiếm alias/catalog chưa nằm trong F05-B |
| 7 | Quản lý/chuyển tủ | `/fridges`, `/fridges/{fridge_id}`, `/fridges/default`, `user_settings.active_fridge_id` | Đã triển khai end-to-end (`FW-F06`) qua Express + Supabase RPC |
| 8 | Chia sẻ tủ/thành viên | `GET/POST /fridges/{fridge_id}/invite-code`, `POST /fridges/join`, Supabase RPC `get_fridge_members` | Invite/join có trên Express và Android (FW-F06). Express `/members` là thiết kế. RPC roster có sẵn, UI quản lý thành viên và Realtime kho xem [thiết kế F09-A](features/f09/WORKFLOW.md). |
| 9 | Thêm thực phẩm thủ công | Android → `add_manual_food` | Inventory gọi RPC trực tiếp. Express route ở mức hợp đồng. |
| 10 | Chi tiết/sửa/thay đổi lượng | `GET/PATCH /fridges/{fridge_id}/inventory/{item_id}`, `POST /fridges/{fridge_id}/inventory/{item_id}/stock` | `update_food_details`, `mutate_food_stock` có; không xóa cứng food/ledger. Android gọi trực tiếp PostgREST/RPC theo [F23_FOOD_DETAIL_EDIT.md](contracts/F23_FOOD_DETAIL_EDIT.md) (F23-B đã triển khai); Express route giữ contract-only |
| 11 | Quét hóa đơn | `POST /fridges/{fridge_id}/scans` + upload Storage `receipts` (1–4 ảnh) + `POST /scans/{scan_id}/process` | Đã triển khai Phase 1 end-to-end (Express + Android) theo [spec OCR](superpowers/specs/2026-11-25-ocr-intake-design.md) |
| 12 | Quét nhãn sản phẩm/hạn dùng | Scan `PRODUCT_LABEL` / `EXPIRY_LABEL` qua cùng luồng `POST /scans/{scan_id}/process`; `EXPIRY_LABEL` ghi HSD vào lô có sẵn bằng `update_food_details` | `PRODUCT_LABEL` đã triển khai Phase 1 end-to-end (Express + Android). `EXPIRY_LABEL` mới có ở DB/backend/domain, **chưa có lối vào trên Android**. Phần riêng cho nhãn (NSX, tem HSD cho lô có sẵn, nhập tay khi lỗi) theo [F11_LABEL_SCAN.md](contracts/F11_LABEL_SCAN.md) — FW-F11-B |
| 13 | Review OCR draft | `GET /scans/{scan_id}`, `PATCH /scans/{scan_id}/items/{item_id}`, `POST /scans/{scan_id}/cancel`, `GET /ingredients?q=...` | Đã triển khai Phase 1 (Express + Android) |
| 14 | Xác nhận nhập kho | `POST /scans/{scan_id}/confirm` → `confirm_scan` (bắt buộc `Idempotency-Key`) | Đã triển khai Phase 1 (Express + RPC `confirm_scan` + Android) |
| 15 | Lịch sử quét | `GET /fridges/{fridge_id}/scans` (lọc `status`, cursor pagination) | Đã triển khai trên Express; UI lịch sử quét Android thuộc pha tiếp theo |
| 16 | Duyệt công thức | `/recipes` | Bảng recipes có; route chưa có |
| 17 | Tìm công thức/đối chiếu nguyên liệu | `/recipes`, `/recipes/suggestions` | Data có; logic matching/gợi ý chưa có |
| 18 | Chi tiết công thức | `/recipes/{recipe_id}` | Chi tiết đọc PostgREST; đối chiếu tủ qua RPC `get_recipe_availability` theo [F16_RECIPE_DETAIL.md](contracts/F16_RECIPE_DETAIL.md); route chưa có |
| 19 | Reels | `/reels`, lọc recipes có `video_id` | Data có; route chưa có |
| 20 | Yêu thích | `/favorites` | Bảng/RLS có; route chưa có |
| 21 | Danh mục công thức | `/recipe-categories`, lấy từ `recipes.category` | Không có bảng category riêng; route chưa có |
| 22 | Xác nhận nấu | `POST /recipes/{recipe_id}/cook` → `confirm_cooking` | RPC có trong migration; route chưa có |
| 23 | Báo cáo chi tiêu/lãng phí | `/fridges/{fridge_id}/reports` → `get_fridge_analytics` | RPC có trong migration; route chưa có |
| 24 | Nhắc hạn | Android `WorkManager` + `/settings/reminders` | Nhắc chạy local; cấu hình lưu qua `user_settings` |
| 25 | Hồ sơ/cài đặt | `/users/me`, `/settings` | Bảng/RLS có; route chưa có |

## 3. Quy ước transport và DTO

- Base path Express: `/api/v1`; JSON UTF-8. DTO request/response dùng `snake_case` theo schema SQL. `requestId` giữ camelCase để khớp backend hiện có.
- ID trong schema v1 là UUID. Timestamp dùng RFC 3339/ISO-8601 có timezone; server trả UTC. Ngày hạn dùng dạng `YYYY-MM-DD`. Tiền VND là số nguyên `bigint`; số lượng dùng decimal tương ứng `numeric(14,4)`.
- Success response của Express: `{ "success": true, "data": ..., "meta"?: ... }`. Danh sách rỗng trả `data: []`; phân trang dùng `meta.next_cursor` (null khi hết trang).
- DTO tạo thực phẩm chỉ nhận metadata do client nhập như `ingredient_id`, `name`, `location`, `qty_display`, `unit_display`, `expiry_date`, `purchased_at` và giá. `qty_base`, `base_unit`, `conversion_status`, `status`, `source_type` là dữ liệu được xác định phía server/RPC.
- Luồng **Thêm thực phẩm** trong Inventory gọi trực tiếp Supabase RPC `add_manual_food(p_fridge_id, p_payload, p_idempotency_key)` với phiên người dùng. Android gửi `name`, `qty_display` và `unit_display`. Khi có dữ liệu, Android gửi thêm `expiry_date` dạng ISO và `price_vnd` dạng số nguyên. RPC mặc định vị trí `FRIDGE`, ngày nhập là thời điểm lưu và đặt `expiry_source` thành `USER_INPUT` khi có hạn sử dụng hoặc `NONE` khi bỏ trống. Tầng RPC xác thực quyền `OWNER`/`EDITOR` và ghi lô cùng sự kiện `PURCHASE` trong một transaction.
- Sửa metadata qua `update_food_details`; thay lượng, tiêu thụ, bỏ đi hoặc điều chỉnh qua `mutate_food_stock`. Không dùng PATCH metadata để đổi `qty_*` hay `status`.
- `user_settings` dùng các cột hiện có: `expiry_reminder_enabled`, `reminder_lead_days` (`3`, `5`, `7`), `quiet_hours_start`, `quiet_hours_end`, `timezone`, `active_fridge_id`. Ngưỡng dashboard hiện cố định 3 ngày và không dùng setting nhắc hạn.
- DTO chi tiết, enum, required/null semantics và examples là nguồn chuẩn tại `backend/openapi.yaml`.

## 4. Xác thực và phân quyền

- Route người dùng nhận `Authorization: Bearer <Supabase access token>`. Backend phải xác minh chữ ký JWT bằng Supabase JWKS/project config và kiểm tra issuer, audience, expiry, subject. Danh tính lấy từ claim đã xác minh, không nhận `user_id` do client gửi làm căn cứ xác thực.
- Không đưa service-role key vào Android. Nếu client gọi Supabase trực tiếp, dùng user JWT và public anon/publishable key; RLS vẫn bắt buộc.
- Auth lỗi/mất/hết hạn token trả `401 UNAUTHORIZED`. User đã xác thực nhưng không đủ quyền trả `403 FORBIDDEN`. Quyền trên tủ phải kiểm tra membership/role ở backend và vẫn được RLS bảo vệ.

| Vai trò trong `fridge_members.role` | Quyền chính |
|---|---|
| `OWNER` | Quản trị tủ/mã mời/thành viên; xóa tủ; đọc và ghi tồn kho, OCR, nấu |
| `EDITOR` | Đọc/ghi tồn kho; tạo/review/xác nhận scan; nấu; tự rời tủ; không quản trị thành viên hoặc mã mời |
| `VIEWER` | Chỉ đọc tồn kho, công thức, lịch sử scan và báo cáo |

`profiles.email` chỉ chủ tài khoản được đọc. Danh sách thành viên lấy qua `get_fridge_members` và không trả email. Các cột `fridges.invite_code*` không đọc trực tiếp; lấy mã qua RPC dành cho OWNER.

## 5. Error contract

Express dùng một envelope thống nhất; code ổn định để Android chọn thông điệp UI. `details` dành cho dữ liệu máy đọc được, không chứa stack trace, SQL, JWT, secrets hoặc PII.

| HTTP | `error.code` | Trường hợp |
|---:|---|---|
| 400 | `VALIDATION_ERROR` | JSON, body, query hoặc path không hợp lệ; mã mời sai/hết hạn sau khi backend ánh xạ kết quả RPC |
| 401 | `UNAUTHORIZED` | Token thiếu, sai, hết hạn hoặc không xác minh được |
| 403 | `FORBIDDEN` | Token hợp lệ nhưng thiếu membership/role |
| 404 | `NOT_FOUND` | Resource không tồn tại hoặc bị ẩn theo policy |
| 409 | `CONFLICT` | Xung đột state, `IDEMPOTENCY_KEY_CONFLICT`, `INSUFFICIENT_STOCK` hoặc scan không còn trạng thái hợp lệ |
| 413 | `PAYLOAD_TOO_LARGE` | Payload vượt giới hạn |
| 415 | `UNSUPPORTED_MEDIA_TYPE` | Content type không hỗ trợ |
| 429 | `RATE_LIMITED` | Vượt giới hạn thử mã mời (5 lần sai trong 15 phút theo RPC hiện tại) |
| 500 | `INTERNAL_ERROR` | Lỗi không dự kiến; không trả chi tiết nội bộ |
| 503 | `SERVICE_UNAVAILABLE` | Dependency cần thiết chưa sẵn sàng |

```json
{
  "success": false,
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Request validation failed",
    "details": [{ "location": "body", "path": "name", "message": "Required" }],
    "requestId": "req_01JCV5M2K8J8Q6X7P4Z3N1A0BC"
  }
}
```

`requestId` trong body phải trùng response header `x-request-id`. Backend chuẩn hóa SQL/PostgREST errors trước khi trả ErrorEnvelope. Các Supabase Auth/Storage/PostgREST calls trực tiếp có response body riêng; Android repository phải map chúng sang cùng app-level error codes trước khi ViewModel/UI nhận lỗi.

## 6. Request ID

- Express `requestIdMiddleware` hiện tái sử dụng `x-request-id` inbound nếu khớp `[A-Za-z0-9._-]{1,128}`; nếu thiếu hoặc sai format, tạo UUID.
- Mọi response Express phải echo header `x-request-id`; khi lỗi, đặt cùng giá trị ở `error.requestId`.
- Client có thể gửi UUID để nối log client/server; không nhét token, email hay PII vào ID.
- Supabase Auth/Storage/PostgREST trực tiếp không cam kết cùng middleware/header của Express. Adapter Android ghi correlation ID trong log ứng dụng và chuẩn hóa lỗi; không giả định Supabase echo request ID.

## 7. Idempotency

HTTP command có side effect nhận header `Idempotency-Key` (1–128 ký tự; Android nên sinh UUID). Backend chuyển key thành `p_idempotency_key` của RPC tương ứng.

| RPC | HTTP contract | Scope trong SQL |
|---|---|---|
| `create_fridge` | Bắt buộc key ở OpenAPI; tham số SQL hiện có default NULL | `auth.uid()` |
| `add_manual_food` | Bắt buộc | `fridge_id` |
| `confirm_scan` | Bắt buộc | `scan.fridge_id` |
| `confirm_cooking` | Bắt buộc | `fridge_id` |
| `mutate_food_stock` | Bắt buộc; function từ chối key rỗng | `food.fridge_id` |

- Cùng scope + operation + key + payload đã chuẩn hóa: trả lại `response_payload` đã lưu.
- Cùng key nhưng payload khác: HTTP `409`, `CONFLICT`, `details.reason = IDEMPOTENCY_KEY_CONFLICT`.
- Side effect và bản ghi idempotency phải nằm trong cùng transaction RPC. Client retry timeout phải dùng lại key cũ; command mới dùng key mới. GET và thao tác thuần đọc không cần key.
- `private.idempotency_records` hiện có `created_at` nhưng chưa có TTL hoặc cleanup job. Không tuyên bố thời hạn lưu key cho đến khi có policy cleanup.
- `join_fridge_by_invite_code` không nhận idempotency key; RPC hiện trả `ALREADY_MEMBER` nếu user đã tham gia, nên retry không tạo membership trùng.

## 8. RPC và Storage hiện có

Các migration hiện khai báo 14 RPC: `create_fridge`, `ensure_default_fridge`, `rotate_fridge_invite_code`, `get_fridge_invite_code`, `join_fridge_by_invite_code`, `get_fridge_members`, `update_fridge_member_role`, `remove_or_leave_fridge`, `add_manual_food`, `update_food_details`, `confirm_scan`, `confirm_cooking`, `mutate_food_stock`, `get_fridge_analytics`.

`receipts` là bucket private, giới hạn 10 MB và MIME `image/jpeg`, `image/png`, `image/webp`. Path convention: `<fridge_id>/<scan_id>/<filename>`. Upload yêu cầu JWT user và membership OWNER/EDITOR. Upload chỉ lưu ảnh; repo hiện chưa có OCR worker xử lý ảnh thành `scan_items`.

## 9. Mock fixtures cho Android

OpenAPI chứa examples để làm fake repository/preview: inventory có dữ liệu và rỗng, danh sách công thức có dữ liệu và rỗng, scan draft (mock-only), recipe detail với trạng thái nguyên liệu, response settings/report, cùng lỗi 400/401/403/409. Các fixtures không phải dữ liệu thật và không có nghĩa route đã chạy.

## 10. Trạng thái các luồng đã triển khai

### FW-F01-A & FW-F02-B — Authentication (Supabase Auth trực tiếp)

- Android triển khai đăng nhập email/password, Google OAuth (PKCE deep link `fridgewise://com.fridgewise.app`), quên/đặt lại mật khẩu (PKCE recovery deep link `fridgewise://reset-password`) và đăng ký trực tiếp qua Supabase Kotlin SDK; gọi RPC `ensure_default_fridge` idempotent sau khi xác thực. Chi tiết xem [F01-auth.md](features/F01-auth.md) và [F02_SIGN_UP.md](contracts/F02_SIGN_UP.md).
- Không tạo REST endpoint `/auth/*` trong Express (các path `/auth/*` trong `backend/openapi.yaml` chỉ giữ vai trò contract tham chiếu). Backend Express xác minh `Authorization: Bearer <Supabase JWT>` cho các API nghiệp vụ (trả `401 UNAUTHORIZED` / `403 FORBIDDEN`).

### FW-F06 — Fridge Management (Express API)

- Express triển khai `GET/POST /api/v1/fridges`, `POST /api/v1/fridges/default`, `POST /api/v1/fridges/join`, `PATCH /api/v1/fridges/:fridge_id`, `GET/PATCH /api/v1/settings` bằng JWT người dùng để bảo toàn RLS. Chi tiết xem [FW-F06-A-fridge-management-contract.md](plans/FW-F06-A-fridge-management-contract.md).
- FW-F06-C: test tích hợp live với Supabase thật (`backend/test/live/f06.live.test.ts`, 2 tài khoản) xác nhận các mã `200/201/400/401/403/404/409` ở trên và RLS chặn đổi tên / chọn tủ khi gọi thẳng PostgREST. Ma trận và hạn chế idempotency của `POST /fridges`: hợp đồng F06 §8.
- FW-Q3-03: smoke không phá hủy (`backend/scripts/smoke/`, `npm run smoke`) chạy lại được trên tài khoản test sẵn có, kiểm tra `GET /health/live|/health`, auth `401`, `GET /fridges`, `GET/PATCH /settings` (PATCH no-op), `GET /fridges/:id/invite-code`, `GET /ingredients`, `GET /fridges/:id/scans`, `GET /scans/:id`, `GET/PATCH /profiles` (name round trip + RLS/column grant), và PostgREST/RPC `get_recipe_availability` trên seed dataset; chi tiết [scripts/smoke/README.md](../backend/scripts/smoke/README.md).
- FW-F06-D: `GET /api/v1/fridges/{fridge_id}/invite-code` (RPC `get_fridge_invite_code`) và `POST /api/v1/fridges/{fridge_id}/invite-code` body `{ttl_days?: 1..30}` (RPC `rotate_fridge_invite_code`), chỉ OWNER (`403` thành viên khác, `404` người ngoài tủ), đúng schema `GetInviteCodeResult`/`RotateInviteCodeResult` trong OpenAPI. Android hiện mã trong sheet chi tiết tủ, cho sao chép/chia sẻ/tạo mã mới.
- FW-F09-A mô tả [payload REST, DTO và data access](features/f09/API.md) theo runtime F06 và Supabase hiện tại, kèm [ma trận quyền/RLS](features/f09/DATA_SECURITY.md) và [Realtime đề xuất](features/f09/REALTIME.md). Roadmap danh sách thành viên và Broadcast không xác nhận route hoặc subscription đã triển khai.

### FW-F04-A — Hồ sơ cá nhân & Đăng xuất (Supabase Auth/PostgREST trực tiếp)

- Android đọc/sửa `public.profiles` qua PostgREST với JWT user (`select=id,email,name,avatar_url&id=eq.{uid}`; `PATCH` chỉ gửi `name`), được bảo vệ bởi RLS `profiles_select_own` / `profiles_update_own` và column grant `UPDATE (name, avatar_url)`. Họ tên chuẩn hóa + validate 1..50 ở client.
- Đổi mật khẩu: xác thực lại bằng `POST /auth/v1/token?grant_type=password` (mật khẩu hiện tại) rồi `PUT /auth/v1/user`; chỉ hiện với identity `email`.
- Đăng xuất: `POST /auth/v1/logout?scope=local` best-effort, sau đó luôn `clearSession()` ở client (an toàn khi offline/5xx).
- Avatar chỉ hiển thị (không upload, không bucket Storage, không migration): `profiles.avatar_url` → metadata `avatar_url` → `picture` (Google) → chữ cái đầu.
- Không có endpoint Express mới. Chi tiết xem [F04_PROFILE_LOGOUT.md](contracts/F04_PROFILE_LOGOUT.md).
- FW-F04-C: kiểm thử trên project thật — `ProfileLiveTest` (androidTest, opt-in) L1–L7 và scenario `profile` của smoke suite (P1–P5) phủ đọc hồ sơ, đổi tên round trip + restore, đổi mật khẩu round trip + restore, `WrongCurrentPassword`/`SamePassword`, đăng xuất offline (EC-2), `getProfile` sau đăng xuất → 401, RLS `profiles` chỉ thấy hồ sơ mình, PATCH `email` bị từ chối `403`/`42501`; evidence [docs/evidence/f04c/](evidence/f04c/REPORT.md).

### F15 — Recipe Search (FW-F15-B trong proposal, FW-F15-A trong lịch sử repo)

- Android đọc trực tiếp, read-only qua Supabase PostgREST từ `recipes`, `recipe_details` và
  `recipe_ingredients`; không còn asset JSON hay repository mock trong production source.
- Migration `20261119000005` chuẩn hóa `recipes.search_text` từ `name` và `method`.
  Migration `20261129000001` sửa những dòng lệch chuẩn và duy trì trường dẫn xuất khi import
  truyền giá trị `search_text`.
  Android tìm chuỗi con không dấu trên cột này. Với từ khóa khớp một phần hoặc toàn bộ tên
  cách nấu đã biết, cùng truy vấn PostgREST chấp nhận thêm các giá trị `method` tương ứng.
  Nhánh này hỗ trợ catalog cũ còn lưu `search_text` chỉ từ tên món.
- Filter method và category vẫn so khớp chính xác, kết hợp AND với điều kiện text search.
  Phân trang dùng range và exact count trên cùng điều kiện, theo `name ASC, id ASC`.
- Lỗi mạng giữ thao tác thử lại. Retry trang đầu giữ từ khóa và bộ lọc, còn retry khi tải thêm
  giữ danh sách hiện tại và gọi lại trang lỗi. Khi API từ chối quyền truy cập ở bất kỳ trang nào,
  màn tìm kiếm xóa kết quả đang hiển thị và đưa người dùng về luồng đăng nhập qua nút **Đăng nhập lại**.
- DTO transport được ánh xạ sang domain `Recipe` trong repository; UI/ViewModel không phụ thuộc SDK.
- RLS yêu cầu session Supabase Auth thuộc role `authenticated`; client chỉ nhận publishable key,
  tuyệt đối không dùng service-role key trong APK.
- Đây là Supabase read contract đã chốt bởi Data Model v1, không phải endpoint Node/Express.

### FW-F16-A — Recipe Detail & Pantry Availability

- Chi tiết công thức đọc trực tiếp qua PostgREST như F15; đối chiếu nguyên liệu với tủ đang dùng qua RPC `public.get_recipe_availability` (SECURITY INVOKER, STABLE) trong migration `20261201000001`. Contract: [F16_RECIPE_DETAIL.md](contracts/F16_RECIPE_DETAIL.md).
- FW-F16-B: Android UI đã triển khai (tab `Đang có`/`Cần thêm`, stepper khẩu phần 1–max(20, base), refresh theo `ON_RESUME`); bằng chứng [docs/evidence/f16](evidence/f16/REPORT.md).
- FW-F16-C: kiểm thử trên project thật — `RecipeDetailLiveTest` (androidTest, opt-in `f16Live`) phủ RPC `get_recipe_availability` (tủ rỗng/đủ/thiếu/scale servings/hết hạn/không quy đổi/dùng hết/cách ly tủ/không `ingredient_id`) + mapping `RecipeDetailError`; smoke `recipe-detail` (PostgREST detail + 12 dòng + scale ×2 + `INVALID_SERVINGS`/`RECIPE_NOT_FOUND`); evidence [docs/evidence/f16/c/](evidence/f16/c/REPORT.md).

### FW-F05-B — Inventory Dashboard

- Android đọc `foods` bằng Supabase user session; RLS chỉ cho membership đọc, và truy vấn chỉ lấy `status = ACTIVE`.
- Nhóm `Sắp hết hạn` dùng ngưỡng cố định 3 ngày; `reminder_lead_days` chỉ dành cho thông báo.
- `today` tính theo `user_settings.timezone`. Bốn nhóm tách nhau; item `CONSUMED`/`DISCARDED` không xuất hiện trong dashboard.
- Tủ hiện hành lấy từ `/api/v1/settings` và danh sách `/api/v1/fridges`; nếu ID lưu không hợp lệ, app fallback và lưu lại bằng PATCH settings trước khi hiển thị kho.
- Không thêm Express endpoint inventory trong F05-B: chỉ đọc rows và tính nhóm ở Android, với RLS là ranh giới quyền. Các path inventory trong OpenAPI là contract tham khảo cho một triển khai backend tương lai.

### FW-F21-B/C — Danh mục nguyên liệu

- Android tìm theo tên chuẩn hóa hoặc bí danh đã duyệt trên PostgREST, đọc đơn vị từ `unit_conversions` và mở công thức theo `recipe_ingredients.ingredient_id`.
- Biểu mẫu thêm thực phẩm gọi RPC `add_manual_food` bằng JWT người dùng. RPC kiểm tra quyền tủ và ghi lô thực phẩm cùng sự kiện kho trong một giao dịch.
- `GET /ingredients` trong OpenAPI là thiết kế tham chiếu. Hợp đồng triển khai và checklist nằm trong [F21_INGREDIENT_CATALOG.md](contracts/F21_INGREDIENT_CATALOG.md).

## 11. Tài liệu liên quan

- [OpenAPI 3.1](../backend/openapi.yaml) — paths, DTOs, examples và trạng thái contract-only.
- [Data model](DATA_MODEL.md) — schema, RLS và ma trận 25 màn hình.
- [Architecture](ARCHITECTURE.md) — ranh giới Android, Express và Supabase.
- [Supabase migrations](../supabase/migrations/) — nguồn SQL/RPC có version trong repo.
- [Backend README](../backend/README.md) — trạng thái Express scaffold và error utilities.

## 12. FW-F18-A — Favorites runtime contract (Supabase trực tiếp)

Contract runtime được chốt tại [`docs/features/f18/WORKFLOW.md`](features/f18/WORKFLOW.md). Android **không gọi** các path `/favorites` contract-only trong `backend/openapi.yaml` và FW-F18-A không tạo Express handler mới. Nguồn dữ liệu thực tế là `public.favorites` qua Supabase PostgREST bằng publishable key + JWT của user; RLS là ranh giới authorization.

| Nghiệp vụ | Data access thực tế | Idempotency |
|---|---|---|
| List | `SELECT recipe_id, created_at, recipes(...)` trên `favorites`, order `created_at DESC, recipe_id ASC`, limit 1..50 | Read-only |
| Status | `SELECT recipe_id` với `recipe_id = <uuid>`, `limit=1`; `[]` là false | Read-only |
| Add / desired=true | UPSERT `(user_id, recipe_id)` với conflict target PK và `ignoreDuplicates=true` | Gọi lặp vẫn một row |
| Remove / desired=false | DELETE theo current session user + `recipe_id` | Zero row vẫn là success |

- `recipe_id` required, UUID hợp lệ và phải tham chiếu recipe đang tồn tại. `user_id` không thuộc presentation/domain request; adapter lấy current session user và RLS vẫn kiểm tra `auth.uid() = user_id`.
- Bảng dùng PK `(user_id, recipe_id)`, FK cascade cho user/recipe, index `idx_favorites_recipe`; authenticated chỉ có `SELECT/INSERT/DELETE`, không có UPDATE.
- List rỗng trả `[]`. Pagination dùng cursor từ `(created_at, recipe_id)`; cursor là opaque với UI.
- Network/timeout, unauthorized/RLS, FK not found và decode error phải được map sang app error trước ViewModel. Timeout không xác định kết quả write phải reconcile bằng status/list, không toggle lại mù.
- OpenAPI `/favorites` hiện chỉ là thiết kế tham chiếu lịch sử; mô tả `409` cho add trùng không áp dụng cho runtime Supabase idempotent của F18. Nếu sau này chuyển sang Express, OpenAPI phải được sửa và handler phải giữ semantics desired-state/idempotent này.

### FW-F18-B — Tích hợp Android

- Recipe List, Detail và Favorites dùng chung trạng thái theo phiên. Android chỉ cập nhật sau xác nhận từ Supabase. Spinner và khóa thao tác chỉ áp dụng cho ID đang ghi.
- Adapter lọc `user_id` theo phiên hiện hành cho SELECT và DELETE, xác thực UUID trước khi gửi và đối chiếu phiên sau response. RLS áp dụng cho mọi truy vấn.
- Tab Favorites gọi `getFavorites` khi mở lần đầu. Mỗi trang có 20 món, adapter lấy dư một dòng để xác định còn trang. Nút Xem thêm gửi cursor gồm timestamp và UUID của dòng cuối, với điều kiện `created_at < cursor.time OR (created_at = cursor.time AND recipe_id > cursor.id)`. Lỗi tải thêm giữ nguyên danh sách và cursor để thử lại.
- Tập favorite ID đọc riêng từ PostgREST bằng `select=recipe_id`, lọc theo user hiện tại, sắp xếp `recipe_id ASC` và tải theo lô 100. Tập ID đầy đủ cung cấp trạng thái tim và tổng số món, kể cả với công thức ngoài trang hiện tại. Khi chưa xác định được tổng, tiêu đề chỉ ghi Yêu thích.
- Session mới tải tập ID. Kéo làm mới tải lại trang đầu cùng tập ID. Mở lại app từ nền giữ snapshot của phiên hiện tại. Kết quả đọc đang chờ được đối chiếu với các mutation đã xác nhận để tránh ghi đè trạng thái mới.
- Nếu mất phản hồi ghi, app đọc lại trạng thái của riêng công thức đó. Nếu đọc lại thất bại, chỉ tim tương ứng chuyển sang trạng thái chưa xác định và cho phép thử tải trạng thái. Khi phiên hết hạn, app xóa dữ liệu phiên và hiển thị nút đăng nhập lại tại màn recipe.
