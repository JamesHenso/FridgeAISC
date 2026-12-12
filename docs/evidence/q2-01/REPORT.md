# FW-Q2-01 — Kết quả kiểm thử

## Kiểm tra tự động

| Kiểm tra | Kết quả |
|---|---|
| `spotlessCheck lintDebug assembleDebug` | PASS. Lint báo 0 lỗi. |
| `testDebugUnitTest` | 357 test pass, 0 lỗi. Trên Windows, chạy lại với JAR SDK của Robolectric ở đường dẫn cache không có khoảng trắng để tránh lỗi đường dẫn `%20` trong các test ảnh. |
| `connectedDebugAndroidTest` với `ManualFoodFlowTest` | 1 test pass trên `Medium_Phone` (Android 17). Form báo lỗi cho ngày 31/02/2028. Sửa thành ngày 29/02/2028 thì luồng gửi giá trị chuẩn hóa và tải lại danh sách. Test dùng repository trong bộ nhớ. |
| `npm run typecheck` trong `backend` | PASS. |

```text
ManualFoodFlowTest: tests=1 failures=0 errors=0 skipped=0
rejectsInvalidDateThenAddsNormalizedFoodAndRefreshesInventory
```

## Smoke PostgreSQL cục bộ

Đã chạy [`q2_01_manual_food_smoke.sql`](../../../supabase/tests/q2_01_manual_food_smoke.sql) trên container PostgreSQL 16.6 riêng, sau khi áp dụng shim Supabase và các migration trên nhánh. SQL chạy với role `authenticated`, gọi RPC thật, đọc lại lô và đếm sự kiện. Giao dịch được rollback ở cuối.

```text
default_fridge_ready = t
NOTICE: PASS FW-Q2-01: normalized values persisted and retry kept one PURCHASE event
ROLLBACK
```

## Supabase triển khai

Smoke Android → Supabase triển khai cần tài khoản test đã xác thực và tủ test theo [checklist](../../TESTING.md#feature-checklist--fw-q2-01-nhập-thực-phẩm).
