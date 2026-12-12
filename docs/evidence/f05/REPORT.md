# FW-F05-A-B — Bằng chứng triển khai dashboard tồn kho

- **Ngày:** 2026-11-28
- **Branch:** `feature/FW-F05-A`
- **Kiểu data access:** foods đọc trực tiếp bằng Supabase Auth user session + RLS; danh sách tủ/settings qua Express F06.

## 1. Tự động kiểm tra

| Lệnh | Kết quả |
|---|---|
| `./gradlew.bat :app:spotlessKotlinCheck :app:testDebugUnitTest :app:assembleDebug` | ✅ PASS; Kotlin style, unit tests và APK debug build |
| `./gradlew.bat :app:lintDebug` | ✅ PASS |
| `npm run typecheck` | ✅ PASS |
| `npm run build` | ✅ PASS |
| `npm run lint` | ✅ PASS |
| `npm run test` | ✅ PASS — 42 tests |
| Prettier trên các file TypeScript đã sửa | ✅ PASS |

Các test F05 mới xác nhận ranh giới expiry với ngưỡng dashboard cố định 3 ngày, tìm kiếm không dấu, empty/no-fridge và lỗi tải phân biệt với dữ liệu trống. Không có cấu hình ngưỡng dashboard trong API Settings.

## 2. Hợp đồng và dữ liệu

- Ngưỡng nhóm `Sắp hết hạn` cố định 3 ngày; không thêm cột database và không thay đổi `reminder_lead_days`.
- RLS inventory không đổi: select `foods` vẫn yêu cầu fridge membership; app lọc `status = ACTIVE`, không ghi trực tiếp bảng stock.
- Không tạo Express inventory endpoint vì truy vấn là đọc PostgREST có RLS và tính summary trên client.

## 3. Smoke test thật và ảnh chụp màn hình

Đã chạy smoke test trên app Android kết nối Supabase thật + Express backend local (tủ `Tủ chính 2551`, 6 món `ACTIVE` thuộc đủ 4 nhóm và 1 món `DISCARDED` bị loại khỏi dashboard). Các ảnh chụp màn hình lưu tại `docs/evidence/f05/`:

| Ảnh | Nội dung kiểm chứng |
|---|---|
| [`01-dashboard-stock-ok.png`](01-dashboard-stock-ok.png) | Dashboard tổng 6 món (ngưỡng 3 ngày): `Đang có: 2`, `Dùng hôm nay: 1`, `Sắp hết hạn: 2`, `Cần dọn: 1`; danh sách `Đang có` gồm `Gạo ST25` (28/12) và `Muối tinh` (Không có hạn). |
| [`02-filter-expiring-soon.png`](02-filter-expiring-soon.png) | Lọc nhóm `Sắp hết hạn`: hiển thị `Rau cải ngọt` (29/11) và `Ức gà phi lê` (01/12, ranh giới `today + 3`). |
| [`03-search-results.png`](03-search-results.png) | Tìm kiếm tiếng Việt không dấu `muoi` khớp `Muối tinh`. |
| [`04-empty-inventory.png.png`](04-empty-inventory.png.png) | Trạng thái tủ trống (`Tổng 0 món · ngưỡng 3 ngày`, `"Tủ này chưa có thực phẩm"`). |
| [`05-empty-search.png.png`](05-empty-search.png.png) | Trạng thái không có kết quả tìm kiếm (`thit bo` → `"Không tìm thấy thực phẩm phù hợp"`). |
| [`06-offline-or-error.png`](06-offline-or-error.png) | Trạng thái lỗi kết nối máy chủ kèm nút `Thử lại`, tách biệt với empty state. |

Backend `npm run check` nguyên bộ chưa xanh vì `prettier --check .` đang báo nhiều file có sẵn trong repo, bao gồm cấu hình và source không thuộc task; các file TypeScript đã sửa đều qua Prettier check, ESLint, TypeScript typecheck, build và tests riêng.
