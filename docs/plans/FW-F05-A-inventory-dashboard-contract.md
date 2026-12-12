# FW-F05-A — Tổng hợp tồn kho theo tủ hiện hành

> **Sprint:** FW-W2 · **Feature:** F05 · **Trạng thái:** Đặc tả nghiệp vụ và hợp đồng dữ liệu để peer review. Đây là contract cho triển khai; OpenAPI inventory hiện là design-time và Express chưa có route inventory tương ứng.

## 1. Mục tiêu và phạm vi

Màn hình Inventory hiển thị tổng quan cùng danh sách các lô thực phẩm trong tủ hiện hành. Người dùng có thể chuyển giữa bốn nhóm `Đang có`, `Dùng hôm nay`, `Sắp hết hạn`, `Cần dọn`, tìm theo tên và xem các trạng thái loading, lỗi, rỗng. Task này đặc tả hành vi và data contract; không thêm endpoint giả hay thay đổi schema/migration.

## 2. Quy tắc nghiệp vụ

### 2.1. Ngày tham chiếu và lựa chọn tủ

- Ngày tham chiếu `today` lấy theo ngày địa phương trong `user_settings.timezone` của người dùng; mặc định schema là `Asia/Ho_Chi_Minh`. So sánh với `foods.expiry_date` kiểu `date`, không chuyển ngày expiry thành timestamp.
- Tải `user_settings.active_fridge_id` trước/đồng thời với danh sách các tủ user có membership. Nếu ID đã lưu có trong danh sách được phép truy cập, dùng tủ đó.
- Nếu ID là `NULL`, không còn trong danh sách, hoặc không đọc được do không còn quyền, chọn tủ đầu tiên trong danh sách được phép truy cập theo thứ tự ổn định `created_at ASC, id ASC`, rồi cập nhật `user_settings.active_fridge_id` ngay. Nếu PATCH cập nhật thất bại, dừng tải và báo lỗi có thể thử lại để giữ state nhất quán với backend; không hiển thị nhầm thành tủ trống.
- Nếu danh sách tủ rỗng, hiển thị empty state yêu cầu tạo hoặc tham gia tủ. Không gọi inventory bằng `fridge_id` null.

### 2.2. Nhóm tổng hợp

Chỉ các lô `foods.status = 'ACTIVE'` được đưa vào bốn nhóm. Các nhóm là tập lọc chồng lấp khi phù hợp, ngoại trừ `Cần dọn` được tách khỏi nhóm còn hạn:

| Nhóm UI | Quy tắc | Ngày hết hạn null |
|---|---|---|
| `Đang có` | `status = ACTIVE` và (`expiry_date IS NULL` hoặc `expiry_date > today + threshold_days`) | Có |
| `Dùng hôm nay` | `status = ACTIVE` và `expiry_date = today` | Không |
| `Sắp hết hạn` | `status = ACTIVE` và `today < expiry_date <= today + threshold_days` | Không |
| `Cần dọn` | `status = ACTIVE` và `expiry_date < today` | Không |

`threshold_days` là hằng số **3 ngày** trong dashboard, không lưu vào database hay Settings. `user_settings.reminder_lead_days` (3/5/7) vẫn chỉ dành cho thông báo. Nhóm `Sắp hết hạn` gồm hạn từ ngày mai đến hết `today + 3`; ngày hôm nay được xếp riêng vào `Dùng hôm nay`.

Các nhóm loại trừ nhau theo công thức trên; tổng số item của bốn nhóm bằng tổng `ACTIVE` trong tủ. Nếu UX muốn “Dùng hôm nay” cũng nằm trong “Sắp hết hạn”, cần đổi công thức và cách tính tổng trước khi triển khai.

`CONSUMED` và `DISCARDED` không xuất hiện trong dashboard, summary hoặc search inventory mặc định. Chúng thuộc lịch sử/đã bỏ. Quá hạn không tự đổi trạng thái thành `DISCARDED`; chỉ hành động bỏ qua stock mutation mới ghi nhận việc đã bỏ.

### 2.3. Tìm kiếm, lọc, sắp xếp

- Tìm kiếm theo tên hiển thị `foods.name` và `raw_name` để hỗ trợ tên OCR; chuẩn hóa tiếng Việt không dấu. F05-B chưa tìm qua ingredient aliases/catalog. Không tìm theo món đã `CONSUMED`/`DISCARDED` trong view dashboard này.
- Trim khoảng trắng đầu/cuối của query. Query rỗng tương đương không có search. Ký tự `%` và `_` phải được escape nếu truy vấn dùng `ILIKE` để chúng được hiểu là ký tự nhập, không phải wildcard.
- Filter là một trong `stock_ok`, `use_today`, `expiring_soon`, `expired`; map tương ứng với bốn nhóm ở trên. `filter` không truyền nghĩa là danh sách `ACTIVE` đầy đủ.
- Thứ tự ổn định mặc định: `expiry_date ASC NULLS LAST, created_at ASC, id ASC`; filter `expired` cũng ưu tiên hạn cũ nhất trước.
- **Triển khai F05-B:** PostgREST đọc đủ các dòng `ACTIVE` theo các range tối đa 1.000 dòng, sau đó tính summary và áp filter/search trên Android; chưa có phân trang hiển thị. Nếu lượng dữ liệu thực tế lớn hoặc cần load-more, chuyển query/filter sang server/RPC có phân trang trước khi mở rộng phạm vi.

## 3. Workflow

### Happy path

1. Người dùng mở Inventory; UI vào loading và lấy settings + danh sách tủ được phép.
2. App dùng `active_fridge_id` hợp lệ đã lưu. Nếu cần fallback, chọn tủ đầu tiên theo thứ tự ổn định và lưu lại ID.
3. App tải các dòng `ACTIVE` theo từng range; tính summary/ngày tham chiếu theo timezone của user và ngưỡng dashboard.
4. UI hiển thị 4 số tổng hợp và danh sách mặc định `Đang có`.
5. Người dùng chọn nhóm hoặc nhập query; repository lọc local trên dữ liệu đã tải và UI thể hiện kết quả.

### Edge cases

1. **Tủ trống / chưa có tủ:** nếu user có tủ nhưng không có food `ACTIVE`, hiển thị “Tủ này chưa có thực phẩm” và CTA thêm món. Nếu user không có tủ, hiển thị CTA tạo/tham gia tủ. Đây là các empty state khác nhau.
2. **Không có kết quả tìm kiếm/lọc:** hiển thị “Không tìm thấy thực phẩm phù hợp”, giữ query/filter hiện tại và cho phép xóa query hoặc chọn `Đang có`.
3. **Tủ active mất quyền giữa lúc tải:** Supabase RLS có thể trả danh sách rỗng/không tìm thấy resource. Tải lại fridge list/settings một lần; nếu còn tủ khác, fallback và đồng bộ active ID. Nếu không còn tủ, về empty state quản lý tủ; không lộ dữ liệu cũ.
4. **Mất mạng/lỗi đồng bộ active ID:** hiển thị lỗi có thể thử lại. Không biến lỗi fetch thành empty list. Có thể giữ nội dung đã tải trước đó trong cùng session với chỉ báo stale, nếu cache đã có.
5. **Hạn null hoặc nhiều múi giờ/ngày chuyển tiếp:** món không có hạn chỉ nằm trong `Đang có`; `today` được xác định theo user timezone để không lệch ngày do UTC.

## 4. Data access và API contract

### 4.1. Phương án nguồn dữ liệu

Schema/RLS đã có đủ bảng và quyền đọc: `user_settings`, `fridges`, `fridge_members`, `foods`, `ingredients`, `ingredient_aliases`. User JWT + RLS là bắt buộc; chỉ member của tủ mới đọc được foods. `OWNER`, `EDITOR`, `VIEWER` đều được đọc. Không dùng `service_role` trong Android.

OpenAPI hiện mô tả:

- `GET /fridges/{fridge_id}/inventory/summary` — contract summary tính từ foods; chưa có RPC summary riêng.
- `GET /fridges/{fridge_id}/inventory?q=&filter=&cursor=&limit=` — contract list; `filter` enum hiện tại.

Các route này hiện **contract-only**, không phải Express endpoint đã chạy. F05-B query Supabase trực tiếp bằng session user như F15; không thêm Express endpoint vì RLS bảo vệ truy vấn đọc và client tính summary/list từ cùng dataset, `today`, `timezone`, cùng ngưỡng cố định 3 ngày.

### 4.2. Request

```http
GET /api/v1/fridges/{fridge_id}/inventory/summary
Authorization: Bearer <supabase_user_jwt>
```

```http
GET /api/v1/fridges/{fridge_id}/inventory?q={query}&filter={stock_ok|use_today|expiring_soon|expired}&cursor={opaque}&limit=20
Authorization: Bearer <supabase_user_jwt>
```

Validation: `fridge_id` UUID; user có membership; `q` tối đa 100 ký tự sau trim; `filter` thuộc enum hoặc bỏ trống; `limit` từ 1–100 (mặc định 20); cursor phải do server/repository phát hành, sai định dạng trả `400 VALIDATION_ERROR`. GET không cần `Idempotency-Key`.

### 4.3. Response DTO

Summary theo contract hiện có (mở rộng `stock_ok` thành nghĩa `Đang có` theo quy tắc 2.2):

```json
{
  "success": true,
  "data": {
    "as_of_date": "2026-11-28",
    "timezone": "Asia/Ho_Chi_Minh",
    "threshold_days": 3,
    "total_items": 12,
    "stock_ok": 7,
    "use_today": 1,
    "expiring_soon": 2,
    "expired": 2
  }
}
```

`total_items` là tổng ACTIVE; bốn bộ đếm loại trừ nhau và phải cộng bằng `total_items`. `threshold_days` trong summary luôn là 3, không lấy từ Settings hay database.

Danh sách dùng `SuccessEnvelope<List<InventoryItem>>` kèm `CursorPageMeta`. `InventoryItem` dùng DTO đã có trong OpenAPI: `id`, `fridge_id`, `ingredient_id?`, `name`, `raw_name?`, `fallback_category`, `location`, `qty_display`, `unit_display`, `expiry_date?`, `expiry_source`, `status`; các trường khối lượng/giá hiện hữu vẫn giữ theo schema. Dashboard list chỉ trả `status = ACTIVE`.

Trong F05-B, PostgREST chỉ chọn projection cần cho dashboard (`id`, `fridge_id`, `name`, `raw_name`, `qty_display`, `unit_display`, `expiry_date`, `location`); đây là subset của DTO OpenAPI, và UI/domain không phụ thuộc SDK transport.

Empty list là `200 {"success":true,"data":[],"meta":{"next_cursor":null}}`, không phải 404. Lỗi dùng envelope chung: `400 VALIDATION_ERROR`, `401 UNAUTHORIZED`, `403 FORBIDDEN` (hoặc 404 nếu chính sách che giấu resource), `503 SERVICE_UNAVAILABLE`/lỗi mạng có thể retry. Android adapter chuẩn hóa PostgREST errors sang app-level error model.

## 5. UI state và quyền

`InventoryUiState` tối thiểu:

- `Loading` — đang xác định active fridge / tải summary và trang đầu.
- `Content(fridgeId, summary, selectedFilter, query, items, nextCursor, isRefreshing, isLoadingMore)`.
- `EmptyNoFridges` — không có tủ truy cập được.
- `EmptyInventory` — có tủ nhưng total ACTIVE = 0.
- `EmptyResults` — filter/query không có kết quả.
- `Error(message, requiresSignIn)` — lỗi đọc, xác thực hoặc đồng bộ; `401` bỏ nội dung cũ và hiện nút “Đăng nhập lại”, `403/404` bỏ nội dung tủ cũ và cho phép thử lại. Chỉ lỗi mạng hoặc rate limit được giữ `Content` kèm cảnh báo stale.
- Refresh mới hủy request trước; chỉ generation mới nhất được cập nhật state, kể cả khi request cũ không hợp tác với cancellation. Đổi filter/search không làm mất `isRefreshing`, cảnh báo stale hay query mới nhập.
- Trạng thái mở search được lưu qua configuration change; query còn tồn tại luôn có ô tìm kiếm hiển thị để xem/xóa bộ lọc.

Mọi membership role có quyền đọc dashboard. Nếu session hết hạn: cần đăng nhập lại (`401`). Nếu không còn membership: không hiển thị dữ liệu tủ, fallback sang tủ khác được phép; không có quyền ghi stock trong task read-only này. `foods` direct insert/update/delete vẫn bị RLS chặn; thay đổi tồn dùng RPC nghiệp vụ ở feature tương ứng.

## 6. Test cases/fixtures để triển khai

Ngày cố định fixture `today = 2026-11-28`, timezone `Asia/Ho_Chi_Minh`, `threshold_days = 3`:

| Food | Status | Expiry | Nhóm mong đợi |
|---|---|---|---|
| Sữa | ACTIVE | 2026-11-28 | `use_today` |
| Rau | ACTIVE | 2026-11-29 | `expiring_soon` |
| Thịt | ACTIVE | 2026-12-01 | `expiring_soon` (ranh giới bao gồm today + 3) |
| Gạo | ACTIVE | 2026-12-02 | `stock_ok` |
| Gia vị | ACTIVE | null | `stock_ok` |
| Đồ quá hạn | ACTIVE | 2026-11-27 | `expired` |
| Đã bỏ | DISCARDED | 2026-11-28 | không xuất hiện |
| Đã dùng | CONSUMED | null | không xuất hiện |

Checklist test:

- Happy path active fridge persisted → tải summary/list đúng fridge.
- `active_fridge_id` null, stale hoặc không member → chọn và PATCH fridge đầu tiên được phép; không có fridge → `EmptyNoFridges`.
- Tính 4 nhóm chính xác tại ranh giới ngày, ngưỡng 0/3 và timezone; tổng nhóm bằng tổng ACTIVE.
- Search có dấu/không dấu, khoảng trắng, ký tự `%`/`_`; filter và query kết hợp.
- List empty vs dashboard empty vs empty search có UI state riêng.
- RLS: member OWNER/EDITOR/VIEWER đọc được; user ngoài không nhận dữ liệu; revoked member không thấy cache mới.
- Loading, retry, 401, 403/404, offline; lỗi không bị map thành empty.
- Đọc kho nhiều hơn 1.000 dòng qua các range liên tục; thứ tự ổn định và không lặp/bỏ dòng.
- Ngưỡng dashboard thay đổi không sửa `reminder_lead_days` và ngược lại.

## 7. Dependency, điểm cần đồng bộ và DoD phù hợp

- `FW-PL-02` (schema/migrations), `FW-PL-03` (API conventions), `FW-PL-05` (Supabase/RLS) không có hồ sơ task riêng trong repo; các nền tảng tương ứng đã hiện diện ở migrations, `DATA_MODEL.md`, `API_CONTRACTS.md`, `backend/openapi.yaml`.
- Ngưỡng dashboard cố định 3 ngày; không dùng hoặc thay đổi `reminder_lead_days`.
- Summary đếm bốn nhóm loại trừ nhau; `stock_ok` là `Đang có`, và tổng các nhóm bằng tổng `ACTIVE`.
- F05-A/B đã có contract, UI/VM/repository, RLS-based reads và fixture/tests. Ngưỡng 3 ngày là quy tắc client-side, không cần schema migration. Android style/unit/build/lint cùng backend typecheck/build/tests đã chạy thành công; chi tiết ở [`evidence/f05/REPORT.md`](../evidence/f05/REPORT.md).
- Smoke test với dữ liệu Supabase thật và ảnh chụp màn hình runtime đã được bổ sung tại [`evidence/f05/REPORT.md`](../evidence/f05/REPORT.md); PR review thực hiện khi mở PR.

## Tài liệu nguồn

- [`DATA_MODEL.md`](../DATA_MODEL.md) — schema, expiry semantics, roles.
- [`API_CONTRACTS.md`](../API_CONTRACTS.md) — envelope, auth, error conventions và trạng thái route.
- [`backend/openapi.yaml`](../../backend/openapi.yaml) — contract inventory hiện tại.
- [`UI_REFERENCE.md`](../UI_REFERENCE.md) — dashboard/search reference.
- [`FW-F06-A-fridge-management-contract.md`](FW-F06-A-fridge-management-contract.md) — active fridge fallback.
- `supabase/migrations/20261118000002_core_tables_and_constraints.sql`, `20261118000003_rls_and_storage_policies.sql` — foods/settings schema và read policies.
