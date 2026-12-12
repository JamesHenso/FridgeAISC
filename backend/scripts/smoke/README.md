# FW-Q3-03 — API smoke scripts

Bộ script smoke chạy lại được (re-runnable) nhằm kiểm chứng tích hợp giữa **Express API**, **Supabase thật** (PostgREST + GoTrue + RLS) và **seed dataset** (catalog món ăn/monngonmoingay + nguyên liệu), dùng **tài khoản test sẵn có**.

## Nguyên tắc an toàn

- **Không phá hủy dữ liệu**: toàn bộ lời gọi là read-only hoặc negative case. Write duy nhất: `PATCH /settings` **gửi lại đúng giá trị hiện tại** (no-op) và `PATCH /profiles` **đổi tên rồi khôi phục ngay giá trị gốc** (round trip + restore).
- Không tạo/đổi tên/join/rotate tủ, không tạo scan, không mutation dữ liệu món ăn.
- Không dùng `service_role`, không endpoint mới, không API giả.
- Không bao giờ log token / anon key / mật khẩu; email được mask (`t***@gmail.com`) trong `SMOKE_LOG.md`. UUID tủ của tài khoản test được phép xuất hiện.

## Điều kiện chạy

1. Backend đang chạy: `npm run dev` (mặc định `http://localhost:3000`).
2. `backend/.env` có đủ (chỉ liệt kê **tên** biến, không ghi giá trị):
   - `SUPABASE_URL`, `SUPABASE_ANON_KEY`
   - `SMOKE_EMAIL`, `SMOKE_PASSWORD` — tài khoản test, phải là `OWNER` hoặc `EDITOR` của ≥ 1 tủ
   - `SMOKE_API_URL` (tùy chọn, mặc định `http://localhost:3000/api/v1`)
   - `SMOKE_EXPECT_RECIPES`, `SMOKE_EXPECT_CATEGORIES` (tùy chọn — assert đúng số lượng seed)
3. Thiếu biến bắt buộc → script in **tên biến thiếu** và thoát với exit code `2`.

## Lệnh chạy (PowerShell)

```powershell
cd backend
npm run smoke                              # chạy tất cả scenario
npm run smoke -- --only=health,ingredients # chạy một số scenario
npm run smoke -- --only=profile --log=docs/evidence/f04c/SMOKE_PROFILE.md # ghi log ra đường dẫn khác
```

## Các scenario

| Scenario           | Feature     | Kiểm tra                                                                                                                                                                                                                                                                       |
| ------------------ | ----------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `health`           | F00/Shared  | `GET /health/live` 200; `GET /health` 200\|503 envelope; route không tồn tại → 404 `NOT_FOUND` + echo `requestId`                                                                                                                                                              |
| `auth`             | F01/Shared  | không token → 401 `UNAUTHORIZED`; bearer rác → 401; JWT thật → 200                                                                                                                                                                                                             |
| `fridges-settings` | F06         | `GET /fridges` ≥1 tủ không trùng id; `GET /settings`; `PATCH` no-op giá trị hiện tại; `reminder_lead_days=4` → 400; `GET /fridges/:id/invite-code` 200 nếu OWNER (403 nếu không); uuid sai → 400                                                                               |
| `ingredients`      | F21         | `GET /ingredients?q=ca chua` khớp "cà chua"; `limit=999` → 400; `q` rỗng → 200                                                                                                                                                                                                 |
| `profile`          | F04         | `GET /profiles` hàng của chính mình (email khớp); không filter → chỉ thấy hàng mình (RLS); `PATCH name` round trip + khôi phục; `PATCH email` → 401/403 code `42501` (column grant); `PATCH` uuid người khác → 0 hàng                                                          |
| `recipe-detail`    | F16         | recipe + `recipe_details` non-empty; 12 dòng `recipe_ingredients` với `qty_base` số; RPC `p_servings=4` → `required_qty_base` ×2 đúng trên mọi dòng số; `p_servings=0` → `INVALID_SERVINGS`; recipe uuid lạ → `RECIPE_NOT_FOUND` (công thức cố định "Miến gà trộn", read-only) |
| `recipes-dataset`  | F15/F16/F20 | đếm recipes (`count=exact`) > 0 + categories > 0; tìm `search_text=ilike.*hap*` > 0; RPC `get_recipe_availability` 200 đúng shape (`fridge_status`/`summary`/`items`); RPC với tủ không phải member → lỗi `FORBIDDEN` theo SQL                                                 |
| `scans`            | F11-F15     | `GET /fridges/:id/scans?limit=5` 200 envelope list; `limit=1000` → 400; `GET /scans/<random>` → 404 `NOT_FOUND`; `POST` body sai → 400 (không tạo)                                                                                                                             |

## Exit code & log

- `0` — mọi step PASS; `1` — có FAIL (các step sau vẫn chạy tiếp); `2` — thiếu cấu hình/tham số sai.
- Bảng kết quả in ra console; log markdown ghi tại `docs/evidence/q3-03/SMOKE_LOG.md` (ngày, API host, run id, email đã mask, bảng step + request id 16 ký tự đầu). Đổi đường dẫn log bằng `--log=<path repo-root-relative>`.

## Thêm scenario cho feature mới

Tạo `scripts/smoke/scenarios/<ten>.ts` theo mẫu:

```ts
import { apiCall, expect, expectStatus } from '../lib/recorder.js';
import type { SmokeScenario } from '../lib/types.js';

const scenario: SmokeScenario = {
  name: 'my-feature',
  feature: 'F99',
  async run(ctx) {
    await ctx.rec.step('M1', 'F99', 'smoke', 'GET /my-endpoint -> 200', async () => {
      const res = await ctx.api('GET', '/my-endpoint', { token: ctx.session.accessToken });
      expectStatus(res, 200);
      return apiCall(res);
    });
  },
};

export default scenario;
```

Rồi đăng ký trong `SCENARIOS` ở `run.ts`. `ctx` cung cấp: `api` (Express, tự gắn `x-request-id`), `supa`+`session` (PostgREST/RPC với JWT user), `activeFridgeId`, `ownerFridgeId`, `config`.
