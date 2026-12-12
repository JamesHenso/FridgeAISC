# Báo cáo Kiểm chứng Schema, Migrations & Import Catalog (Phase 3)

> **Trạng thái:** **PASS 100%** trên **PostgreSQL 17.11 local** (container `postgres_db`, DB tạm cô lập `fridgewise_verify_tmp`, đã dọn sạch sau kiểm chứng). **Chưa ghi hay deploy lên Supabase thật** (chỉ chạy dry-run `--supabase-rest`).

---

## 1. Các thành phần đã tạo & kiểm chứng

### 1.1. Supabase SQL Migrations (`supabase/migrations/`)
1. [`20261118000001_init_extensions_and_schemas.sql`](../supabase/migrations/20261118000001_init_extensions_and_schemas.sql): Tạo schema `extensions`, `private`; cài `pgcrypto`, `pg_trgm`, `unaccent`; tạo `private.set_updated_at()` và `private.sync_search_text()` (sử dụng `extensions.unaccent('extensions.unaccent'::regdictionary, ...)` + thay thế `đ`/`Đ` an toàn dưới `SET search_path = ''`).
2. [`20261118000002_core_tables_and_constraints.sql`](../supabase/migrations/20261118000002_core_tables_and_constraints.sql): Tạo đủ 18 bảng v1 (`16 public.*` + `2 private.*`), PK/FK (`ON DELETE` / `ON UPDATE`), `CHECK`, `UNIQUE` (bao gồm `UNIQUE NULLS NOT DISTINCT (ingredient_id, btrim(from_unit), to_base_unit)` phân biệt hoa/thường `'M'` vs `'m'`), indexes (FEFO, GIN trigram), và triggers (`on_auth_user_created`, `guard_last_owner`).
3. [`20261118000003_rls_and_storage_policies.sql`](../supabase/migrations/20261118000003_rls_and_storage_policies.sql): Tạo `private.is_fridge_member` / `private.has_fridge_role` (cấp `USAGE` schema `private` + `EXECUTE` riêng 2 helper này cho `authenticated`, giữ `REVOKE ALL` trên toàn bộ bảng `private.*`), bật RLS 18 bảng, khóa cột `invite_code*` trên `public.fridges`, policy theo `OWNER`/`EDITOR`/`VIEWER`, và bucket private `receipts` (`10 MB`, `jpeg/png/webp`).
4. [`20261118000004_atomic_rpcs.sql`](../supabase/migrations/20261118000004_atomic_rpcs.sql): Cài đặt 14 RPC (`SECURITY DEFINER SET search_path = ''`) + `private.idempotency_records` (`pg_advisory_xact_lock` + `request_hash`) và `private.invite_join_attempts` (trả JSON status có kiểm soát để không rollback log attempt).

### 1.2. Test Harness & Pipeline Import
- [`supabase/README.md`](../supabase/README.md): Hướng dẫn tiếng Việt quy trình migration, import và kiểm thử local.
- [`supabase/tests/00_local_supabase_compat.sql`](../supabase/tests/00_local_supabase_compat.sql): Shim local giả lập `auth`, `storage` và roles `anon`/`authenticated`/`service_role` (chỉ dùng local).
- [`supabase/tests/verify_schema_and_rpcs.sql`](../supabase/tests/verify_schema_and_rpcs.sql): Bộ test `ASSERT` tự động trên PostgreSQL 17.
- [`data/import_catalog.py`](import_catalog.py) → sinh [`data/cleaned/seed_catalog.sql`](cleaned/seed_catalog.sql).

---

## 2. Kết quả chạy kiểm chứng thực tế

### 2.1. Pipeline Local PostgreSQL 17 (`python3 data/import_catalog.py --verify-docker`)
- **Bước 1:** Tạo DB tạm cô lập `fridgewise_verify_tmp` trong `postgres_db` (`PostgreSQL 17.11`).
- **Bước 2–3:** Chạy `00_local_supabase_compat.sql` và toàn bộ 4 migration files (`000001` → `000004`) thành công (`0` lỗi).
- **Bước 4:** Nạp `seed_catalog.sql` (`5.293` dòng) **2 lần liên tiếp** để chứng minh tính idempotent (`ON CONFLICT (id) DO UPDATE`) — thành công `0` lỗi:
  - `ingredients`: **1.385** dòng
  - `ingredient_aliases`: **397** dòng
  - `unit_conversions`: **16** dòng (`M` = `15 ml`, `m` = `5 ml` cùng tồn tại)
  - `recipes`: **218** dòng
  - `recipe_details`: **218** dòng
  - `recipe_ingredients`: **3.059** dòng (`0` orphan FK)
- **Bước 5 (`verify_schema_and_rpcs.sql`):** Tất cả 7 nhóm `ASSERT` pass:
  - `[PASS] Test 1:` Đủ số lượng 6 bảng catalog, tồn tại đồng thời `M` (`15 ml`) & `m` (`5 ml`), tìm kiếm `search_text` không dấu (`dau xanh`), `0` orphan FK.
  - `[PASS] Test 2:` Trigger `auth.users` → `profiles` + `user_settings` + tủ đăng ký; `ensure_default_fridge` idempotent; `create_fridge` idempotency + `IDEMPOTENCY_KEY_CONFLICT`; `REVOKE SELECT (invite_code)` chặn `SELECT invite_code FROM public.fridges`; `rotate_fridge_invite_code` & `get_fridge_invite_code` chỉ cho `OWNER`; `join_fridge_by_invite_code` rate-limit sau 5 lần sai (xác nhận `5` bản ghi fail vẫn được commit trong `private.invite_join_attempts`); `get_fridge_members` không lộ `email` & RLS chặn `SELECT` profile người khác; `guard_last_owner` chặn hạ quyền `OWNER` cuối cùng nhưng vẫn cho phép cascade delete tủ; `VIEWER` bị từ chối `add_manual_food`.
  - `[PASS] Test 3 & 4:` RLS chặn đọc/gọi `private.*`; chặn `authenticated` ghi trực tiếp `foods`, `stock_events`, `scans(status='CONFIRMED')`; `add_manual_food` quy đổi đúng `2 M = 30 ml` & `2 m = 10 ml` (`ESTIMATED`), giữ `bó` ở `UNKNOWN` (`qty_base IS NULL`); `update_food_details` chỉ đổi metadata; `confirm_scan` chặn nếu còn `PENDING`, tạo lô `RECEIPT_OCR` khi `APPROVED`, retry idempotent & `SCAN_ALREADY_CONFIRMED`.
  - `[PASS] Test 5, 6 & 7:` `confirm_cooking` trừ đúng thứ tự FEFO (hết lô hạn gần `200 g / 60.000 đ` trước rồi sang lô sau `150 g / 45.000 đ`), retry idempotent & `IDEMPOTENCY_KEY_CONFLICT`, rollback toàn bộ khi `INSUFFICIENT_STOCK`; `mutate_food_stock` giữ nguyên bất biến `EXPIRED` ≠ `DISCARDED`, xử lý `ADJUSTMENT_IN`, và `DISCARD` lô về `0` chốt `settled_value_vnd = 90.000 = price_vnd`; `get_fridge_analytics` tách bạch `PURCHASE=250.000`, `CONSUME=115.000`, `DISCARD=45.000`, `active_expired_value_vnd=30.000`; Storage `receipts` cho phép member tủ và từ chối non-member lẫn path prefix không phải UUID.
- **Dọn dẹp:** `fridgewise_verify_tmp` đã được `DROP DATABASE` sạch sẽ (`psql -l` xác nhận chỉ còn 5 DB gốc của container).

### 2.2. Kiểm tra Dry-Run Supabase REST (`python3 data/import_catalog.py --supabase-rest`)
- Chế độ dry-run (không `--apply`) xác nhận đúng thứ tự 6 bảng (`5.293` dòng) và xử lý đúng endpoint `<SUPABASE_URL>/rest/v1/<table>?on_conflict=id`. **Không gửi request ghi dữ liệu lên Supabase thật.**

### 2.3. Ràng buộc cứng
- `app/` và `backend/` không bị chỉnh sửa.
- 11 file CSV gốc (`data/*_rows.csv`) nguyên vẹn 100%.
