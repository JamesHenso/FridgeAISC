# FridgeWise — Supabase Migrations & Kiểm thử Schema

Thư mục này chứa các migration Supabase PostgreSQL cho **Data Model v1** ([docs/DATA_MODEL.md](../docs/DATA_MODEL.md)) và bộ test chạy độc lập trên PostgreSQL 17 local.

## 1. Thứ tự Migrations (`supabase/migrations/`)

1. [`20261118000001_init_extensions_and_schemas.sql`](migrations/20261118000001_init_extensions_and_schemas.sql): Tạo schema `extensions`, `private`, cài `pgcrypto`, `pg_trgm`, `unaccent`, và các trigger helpers (`private.set_updated_at`, `private.sync_search_text`).
2. [`20261118000002_core_tables_and_constraints.sql`](migrations/20261118000002_core_tables_and_constraints.sql): Tạo đủ 18 bảng v1 (`16 public.*` + `2 private.*`), PK/FK, `CHECK`, `UNIQUE` (bao gồm `UNIQUE NULLS NOT DISTINCT` phân biệt hoa/thường cho `M` vs `m`), indexes (FEFO, GIN trigram), và triggers (`on_auth_user_created`, `guard_last_owner`).
3. [`20261118000003_rls_and_storage_policies.sql`](migrations/20261118000003_rls_and_storage_policies.sql): Tạo helper `private.is_fridge_member` / `private.has_fridge_role`, bật RLS toàn bộ bảng, `REVOKE SELECT (invite_code*)` trên `public.fridges`, các RLS policy theo `OWNER`/`EDITOR`/`VIEWER`, và bucket private `receipts` (`10 MB`, `jpeg/png/webp`).
4. [`20261118000004_atomic_rpcs.sql`](migrations/20261118000004_atomic_rpcs.sql): Cài đặt 14 RPC atomic & idempotent (`create_fridge`, `ensure_default_fridge`, `rotate_fridge_invite_code`, `get_fridge_invite_code`, `join_fridge_by_invite_code`, `get_fridge_members`, `update_fridge_member_role`, `remove_or_leave_fridge`, `add_manual_food`, `update_food_details`, `confirm_scan`, `confirm_cooking`, `mutate_food_stock`, `get_fridge_analytics`).
5. [`20261119000005_recipe_search_name_and_method.sql`](migrations/20261119000005_recipe_search_name_and_method.sql): Mở rộng `recipes.search_text` để tìm không dấu theo cả tên món và cách nấu, đồng thời backfill catalog hiện có.
6. [`20261129000001_repair_recipe_search_text.sql`](migrations/20261129000001_repair_recipe_search_text.sql): Sửa các dòng có `search_text` lệch chuẩn và đồng bộ lại trường này khi import ghi trực tiếp vào cột.
7. [`20261130000001_food_detail_price_and_status_guard.sql`](migrations/20261130000001_food_detail_price_and_status_guard.sql): FW-F23-B — `update_food_details` nhận thêm `p_price_vnd` (chỉ khi lô chưa bị dùng/bỏ phần nào, nếu không báo `PRICE_LOCKED`) và báo `FOOD_NOT_ACTIVE` với lô không còn `ACTIVE`. Kiểm tra sau khi chạy: [`tests/f23_food_detail_checks.sql`](tests/f23_food_detail_checks.sql).
8. [`20261201000001_recipe_availability_rpc.sql`](migrations/20261201000001_recipe_availability_rpc.sql): Thêm RPC đọc `public.get_recipe_availability` (FW-F16-A, SECURITY INVOKER) đối chiếu nguyên liệu công thức với tủ đang dùng theo [docs/contracts/F16_RECIPE_DETAIL.md](../docs/contracts/F16_RECIPE_DETAIL.md).

> **Lưu ý:** Các file test trong `supabase/tests/` (`00_local_supabase_compat.sql` và `verify_schema_and_rpcs.sql`) **chỉ dùng cho PostgreSQL local**; **không** chạy `00_local_supabase_compat.sql` lên Supabase production.

## 2. Triển khai lên Supabase (khi đã được owner phê duyệt)

1. Áp dụng các migration chưa được ghi nhận trong `supabase/migrations/` theo thứ tự timestamp, sử dụng quy trình migration của môi trường đích.
2. Sinh dữ liệu catalog từ `data/cleaned/*.csv` và kiểm tra trước bằng chế độ dry-run:
   ```bash
   python3 data/import_catalog.py --supabase-rest
   ```
   Hoặc chạy script SQL `data/cleaned/seed_catalog.sql` trên SQL Editor; khi sẵn sàng nạp qua PostgREST (dùng `.env` với `SUPABASE_URL` và `SUPABASE_API_KEY`), truyền thêm `--apply`.

## 3. Kiểm thử độc lập trên PostgreSQL 17 Local (`postgres_db`)

Kiểm thử riêng F15 trên một database PostgreSQL 17 trống và dùng một lần. Script tự nạp migrations, tạo dữ liệu mẫu và rollback ở cuối.

```bash
psql -X -d fridgewise_f15_test -f supabase/tests/verify_f15_recipe_search.sql
```

Kiểm thử riêng F16 (RPC `get_recipe_availability`, cases T1–T10 trong contract §9.1) trên một database trống dùng một lần; script tự nạp migrations, fixture và rollback ở cuối:

```bash
psql -X -d fridgewise_f16_test -f supabase/tests/f16_recipe_availability.sql
```

Sau khi triển khai F15 lên môi trường đích, owner kiểm tra lịch sử và catalog trong SQL Editor.

```sql
SELECT version
FROM supabase_migrations.schema_migrations
WHERE version IN ('20261119000005', '20261129000001')
ORDER BY version;

SELECT count(*) AS recipes,
       count(*) FILTER (
         WHERE search_text IS DISTINCT FROM private.recipe_search_text(name, method)
       ) AS mismatches
FROM public.recipes;
```

Kết quả mong đợi là cả hai version đã được ghi nhận, số dòng bằng kích thước catalog của môi trường và `mismatches = 0`. Smoke test bằng tài khoản thử nghiệm trên app với từ khóa `hap/tiem` và kiểm tra kết quả có Bánh ít trần nếu catalog môi trường có món này.

Chạy toàn bộ pipeline kiểm chứng trên database tạm cô lập `fridgewise_verify_tmp` (tự tạo, chạy migrations + seed catalog + test RLS/RPC/FEFO/idempotency, rồi xóa sạch database tạm):

```bash
python3 data/import_catalog.py --verify-docker
```

Tất cả các kiểm chứng bao gồm:
- Khớp số lượng catalog (`1.385` ingredients, `397` aliases, `16` unit conversions có cả `M=15ml` & `m=5ml`, `218` recipes, `218` recipe_details, `3.059` recipe_ingredients), `0` orphan FK.
- Trigger `auth.users` → `profiles` + `user_settings` + `ensure_default_fridge`.
- Bảo mật `fridges.invite_code` (bị chặn `SELECT *` & `SELECT invite_code`), phân quyền `OWNER`/`EDITOR`/`VIEWER`, rate-limit 5 lần sai trong `join_fridge_by_invite_code` (log attempt không bị rollback), `get_fridge_members` không lộ `email`, trigger `guard_last_owner`.
- RLS chặn ghi trực tiếp lên `foods`, `stock_events`, `cooking_sessions`, và chặn client tự set `scans.status = 'CONFIRMED'`.
- `confirm_scan` idempotency retry & `IDEMPOTENCY_KEY_CONFLICT`, `confirm_cooking` FEFO + `settled_value_vnd` + rollback khi thiếu tồn, `mutate_food_stock` (`DISCARD` ≠ `EXPIRED`, `ADJUSTMENT_IN`), `update_food_details`, và `get_fridge_analytics`.

## 4. Kiểm tra dataset công thức trên production (chỉ đọc)

[`tests/q2_03_recipe_dataset_checks.sql`](tests/q2_03_recipe_dataset_checks.sql) chỉ gồm `SELECT`, chạy được trực tiếp trên SQL Editor của Supabase production để đo số món, nguyên liệu, dữ liệu thiếu và ảnh. Kết quả và giải thích: [`docs/RECIPE_DATASET.md`](../docs/RECIPE_DATASET.md).
