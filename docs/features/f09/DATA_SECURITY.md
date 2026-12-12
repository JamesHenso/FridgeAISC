# FW-F09-A · Dữ liệu và phân quyền

## Mô hình hiện có

```mermaid
erDiagram
    AUTH_USERS ||--o| PROFILES : has
    PROFILES ||--o| USER_SETTINGS : owns
    PROFILES ||--o{ FRIDGES : primary_owner
    PROFILES ||--o{ FRIDGE_MEMBERS : joins
    FRIDGES ||--o{ FRIDGE_MEMBERS : grants_access
    FRIDGES o|--o{ USER_SETTINGS : active_for
    FRIDGES ||--o{ FOODS : contains
    FRIDGES ||--o{ STOCK_EVENTS : scopes
    FOODS ||--o{ STOCK_EVENTS : tracks
```

Các cột dưới đây mặc định NOT NULL, trừ khi ghi “nullable”. Dùng schema trong [migration 02](../../../supabase/migrations/20261118000002_core_tables_and_constraints.sql), [migration RLS](../../../supabase/migrations/20261118000003_rls_and_storage_policies.sql) và [RPC](../../../supabase/migrations/20261118000004_atomic_rpcs.sql).

| Bảng | Cột, mặc định và quan hệ | Ràng buộc và index |
|---|---|---|
| `profiles` | `id uuid` PK/FK auth.users, delete/update CASCADE. `email text`; `name text` mặc định rỗng; `avatar_url text` nullable; `created_at/updated_at timestamptz` now() | Email trim khác rỗng. Hồ sơ được tạo qua trigger Auth. |
| `fridges` | `id uuid` PK sinh UUID; `owner_id uuid` FK profiles, delete RESTRICT; `name text`; `invite_code text`, `invite_code_expires_at/invite_code_rotated_at timestamptz` nullable; hai timestamps now() | Tên 1–100 ký tự sau trim. Mã 6–16, mã và expiry cùng null hoặc cùng có. Unique index có điều kiện trên `upper(btrim(invite_code))`, index `owner_id`. |
| `fridge_members` | `fridge_id/user_id uuid` FK fridges/profiles, CASCADE; `invited_by uuid` nullable FK profiles SET NULL; `role text`; `joined_at timestamptz` now() | PK cặp (fridge_id,user_id). Role OWNER/EDITOR/VIEWER. Index (user_id,fridge_id), (fridge_id,role). |
| `user_settings` | `user_id uuid` PK/FK profiles CASCADE; `active_fridge_id uuid` nullable FK fridges SET NULL; `expiry_reminder_enabled bool` true; `reminder_lead_days smallint` 3; `quiet_hours_start/end time` 20:00/08:00; `timezone text` Asia/Ho_Chi_Minh; hai timestamps now() | Lead days 3/5/7, timezone khác rỗng. Index active fridge khi khác null. FK xác nhận tủ tồn tại, RLS kiểm tra membership. |
| `foods` | `id uuid` PK sinh UUID; `fridge_id uuid` FK CASCADE; `name/unit_display text`, `raw_name text` nullable; `initial_qty_display/qty_display numeric(14,4)`, `initial_qty_base/qty_base numeric(14,4)` nullable; `base_unit text` nullable; `fallback_category text` Khác, `location text` FRIDGE, `status text` ACTIVE, `conversion_status text` UNKNOWN, `expiry_source text` NONE, `source_type text` MANUAL; `expiry_date date`, `purchased_at timestamptz`, `unit_price_vnd/price_vnd bigint` nullable; `settled_value_vnd bigint` 0; hai timestamps now(). `ingredient_id/source_scan_item_id/created_by uuid` nullable FK đến ingredients/scan_items/profiles, SET NULL; `source_scan_item_id` unique. | Số lượng ban đầu dương, ACTIVE có lượng dương, CONSUMED/DISCARDED có lượng 0. Ràng buộc location, base unit, quy đổi và giá. Index fridge/status, active FEFO, active ingredient/fridge và ngày mua. |
| `private.invite_join_attempts` | `id bigint` identity PK; `user_id uuid`; `attempted_at timestamptz` now(); `success bool` | Index (user_id, attempted_at DESC). Không có FK. App không đọc/ghi trực tiếp. |
| `private.idempotency_records` | `scope_id uuid`, `operation/idempotency_key/request_hash text`, `response_payload jsonb`, `created_at timestamptz` now() | PK (scope_id, operation, idempotency_key), index created_at. Chưa có TTL trong schema. |

Tạo tủ và ghi owner membership nằm cùng transaction. Cặp PK chặn join trùng. Tủ sở hữu kho bằng `foods.fridge_id`. Food mutations giữ scope lấy từ khóa ngoại của row. Trigger bảo vệ OWNER cuối, đồng bộ `fridges.owner_id` khi đổi người sở hữu chính. Nếu xóa tủ, FK xóa membership/foods và đặt active fridge null. Việc xóa cả tủ cần xác nhận nghiệp vụ riêng.

F06 giữ một mã nhiều lượt trên mỗi tủ trong các cột invite của `fridges`. RPC sinh 8 ký tự từ 32 ký tự không gây nhầm bằng `extensions.gen_random_bytes(8)`, khoảng 40 bit. Index chặn trùng với các tủ khác và RPC thử lại tối đa 5 lần. Cần xác nhận kiểm tra thêm với mã cũ của chính tủ khi rotate để bảo đảm mã đổi. TTL mặc định 7 ngày giữ tương thích F06. Chưa có max uses hoặc bảng `fridge_invites`.

## Ma trận quyền hiện có và UI đề xuất

O = OWNER, E = EDITOR, V = VIEWER, X = đăng nhập nhưng ngoài tủ. Ẩn thao tác ở UI là phản hồi theo role. JWT, kiểm tra RPC và RLS thực thi quyền. Người chưa đăng nhập bị từ chối các thao tác nghiệp vụ bên dưới.

| Quyền | O | E | V | X | Android | Backend/database |
|---|---|---|---|---|---|---|
| Tạo tủ / nhập mã còn hiệu lực | Có | Có | Có | Có | Form hợp lệ, có phiên | Create/join RPC lấy UID, kiểm tra đúng mã, join cấp EDITOR |
| Xem thông tin, kho và thành viên | Có | Có | Có | — | Chỉ render scope hợp lệ | RLS SELECT membership, `get_fridge_members` kiểm membership |
| Thêm/sửa/bỏ thực phẩm | Có | Có | — | — | Hiện thao tác ghi khi có role | RPC lấy scope và kiểm OWNER/EDITOR; bỏ tương ứng đổi trạng thái/ledger |
| Đọc/chia sẻ/sinh/đổi mã | Có | — | — | — | Chỉ sheet OWNER; chia sẻ mã hợp lệ | RPC owner, cột mã bị hạn chế |
| Thu hồi mã | Rotate | — | — | — | Xác nhận tạo mã mới | Rotate vô hiệu mã cũ; thu hồi mà không cấp mã mới đang chờ duyệt |
| Đổi tên tủ | Có | — | — | — | Form OWNER nếu có | REST + RLS UPDATE name |
| Đổi tủ đang dùng | Tủ mình | Tủ mình | Tủ mình | — | Chọn từ danh sách | Settings own + membership WITH CHECK |
| Xóa người khác / đổi role | Có điều kiện | — | — | — | Đề xuất, chưa mở UI | RPC hoặc RLS owner; bảo vệ OWNER cuối |
| Rời tủ | Nếu còn OWNER | Bản thân | Bản thân | — | Đề xuất | RPC self hoặc policy owner/self, bảo vệ OWNER cuối |
| Xóa tủ / chuyển OWNER | Có điều kiện | — | — | — | Đề xuất, cần reviewer chốt | DELETE có grant + owner RLS. Có primitive đổi role, chưa có contract chuyển chính chủ riêng |

## Chính sách theo operation

| Đối tượng | SELECT / USING | INSERT / WITH CHECK | UPDATE / USING + WITH CHECK | DELETE / USING |
|---|---|---|---|---|
| `profiles` | Chỉ `id = auth.uid()` | Trigger Auth | Chính chủ, grant name/avatar | Theo vòng đời Auth/FK |
| `user_settings` | Tự đọc | Tự ghi, active null hoặc thành viên | Dòng thuộc mình và active mới null hoặc thành viên | Không grant |
| `fridges` | Thành viên, không grant cột invite | Qua RPC | OWNER, chỉ grant name | OWNER, hiện có trực tiếp |
| `fridge_members` | Cùng thành viên tủ | Qua RPC create/join | OWNER trên tủ, chỉ grant role, trigger bảo vệ OWNER cuối | OWNER hoặc chính mình. RPC có thêm reconcile settings; đường DELETE trực tiếp có thể để settings cũ |
| `foods`, `stock_events`, `cooking_sessions` | Member theo fridge_id | Qua RPC có authorization | Không grant trực tiếp | Không grant trực tiếp |
| `scans`, `scan_items`, private bucket `receipts` | Thành viên theo tủ cha/UUID trong path | OWNER/EDITOR theo tủ cha/path; scan draft theo policy | OWNER/EDITOR theo trạng thái/policy, áp dụng cả scope trước/sau; bucket không có policy UPDATE | OWNER/EDITOR theo điều kiện draft hoặc path hiện hành |
| Bảng `private` | Không cho client | Chỉ hàm nội bộ | Chỉ hàm nội bộ | Bảo trì nội bộ |

Helper `private.is_fridge_member` và `private.has_fridge_role` dùng SECURITY DEFINER với `search_path=''` để truy vấn membership mà không đệ quy policy. RPC dùng định danh schema rõ ràng, bỏ EXECUTE PUBLIC/anon, lấy UID từ phiên và kiểm tra role theo đối tượng. Việc thay `fridge_id` không có quyền trên foods/memberships. Với scan/scan item, rà soát đường re-parent hợp lệ ở cả hai phía trước khi cam kết bất biến cho mọi bảng. Không dựa vào UI, UUID khó đoán, hoặc filter để thực thi authorization.

## Thay đổi đề xuất cho F09-B

1. Tái dùng RPC thay vì thêm bảng/endpoint. Chốt quy ước chuẩn hóa tên/mã tại ranh giới đáng tin cậy. Xác nhận replay create trước duplicate check và kiểm thử đồng thời nếu đưa sửa vào B.
2. Join, rotate và thay đổi membership phải tuần tự hóa theo tủ. Kiểm lại role và expiry tại điểm quyết định sau khi lấy lock; cân nhắc `clock_timestamp()` cho hết hạn thực tế sau chờ lock. Kiểm thử hai thứ tự commit join/rotate, giữ nguyên membership nếu join đã commit hợp lệ.
3. Audit và đồng bộ các đường DELETE/UPDATE trực tiếp, RPC, cascade và account lifecycle trước khi bật Realtime. Dùng migration riêng ở B khi thiết kế được duyệt, chạy fixture/RLS và test đồng thời trước.
4. Rate limit hiện có 5 lần thất bại/15 phút theo user. Chốt retention và có cần bổ sung hạn mức theo IP ở REST hay không. Giữ CSPRNG, hạn chế truy vấn cột mã. Hash chỉ phù hợp nếu thiết kế lại việc hiển thị mã cũ; nếu vẫn cần đọc lại, đánh giá mã hóa và quản lý khóa. Không đưa mã, token, email hoặc hàng thực phẩm vào event/log.
