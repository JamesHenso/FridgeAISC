# F11–F15 — Quét OCR Hóa Đơn & Nhãn Sản Phẩm (Product & UX Design Document)

- **Mã phân hệ:** `FW-OCR-P1` (Màn hình `#11`–`#15` trong bản đồ 25 màn hình FridgeWise)
- **Phạm vi phát hành:** **Pha 1 — Core OCR Receipt & Product Label End-to-End**
- **Ngôn ngữ hiển thị:** Tiếng Việt (theo quy ước [`CLAUDE.md`](../../CLAUDE.md))
- **Tài liệu liên kết:**
  - Thiết kế kỹ thuật chi tiết: [`2026-11-25-ocr-intake-design.md`](../superpowers/specs/2026-11-25-ocr-intake-design.md)
  - Kế hoạch triển khai TDD: [`2026-11-25-ocr-intake-phase1.md`](../superpowers/plans/2026-11-25-ocr-intake-phase1.md)
  - Hợp đồng dữ liệu & API: [`DATA_MODEL.md`](../DATA_MODEL.md), [`API_CONTRACTS.md`](../API_CONTRACTS.md), [`DESIGN_SYSTEM.md`](../DESIGN_SYSTEM.md), [`UI_REFERENCE.md`](../UI_REFERENCE.md)

---

## 1. Bối cảnh & Mục tiêu sản phẩm

### 1.1. Bài toán thực tế tại Việt Nam
Người dùng mục tiêu của FridgeWise (hộ gia đình, sinh viên, người đi làm tại Việt Nam) thường đi chợ tại các hệ thống siêu thị/cửa hàng thực phẩm đặc thù trong nước và gặp 4 rào cản lớn khi nhập liệu vào tủ lạnh:

1. **Nhập tay 10–30 món sau mỗi lần đi siêu thị quá tốn thời gian** → người dùng bỏ app sau 3–5 ngày.
2. **Hóa đơn bán lẻ tại Việt Nam rất đa dạng & khó đọc đối với OCR truyền thống:**
   - **Bách Hóa Xanh (MWG):** in nhiệt k80 có dấu, hàng cân ký tới 3 chữ số thập phân (`0.356 kg` / `0,214 kg`), ghi chú xuất xứ `(NK)`/`(K)`, tách riêng dòng hàng tặng `0đ`, có túi tự hủy sinh học.
   - **WinMart / WinMart+ (WinCommerce):** nhiều cửa hàng in **CHỮ HOA KHÔNG DẤU + viết tắt cực ngắn** (`ST TT VNM K.DUONG 1L`, `THIT BA ROI HEO MEATDELI 400G`), có dòng chiết khấu **Hội viên WiN `-20%`** in ngay dưới từng món và in lặp lại tổng chiết khấu ở chân bill.
   - **GO! / Big C / Tops Market / Co.opmart / Lotte Mart / AEON:** hóa đơn đi chợ cuối tuần **rất dài (15–40 món, 40–80 cm)**, mỗi dòng kèm mã vạch 13 số, dễ bị vỡ nét/mất dấu nếu chụp 1 tấm toàn bill; trộn lẫn nhiều đồ phi thực phẩm (dầu gội, nước giặt, túi môi trường).
   - **Maxidi & cửa hàng thực phẩm tươi sống (Kingfoodmart, Sói Biển, Bác Tôm, Farmers Market, tạp hóa POS KiotViet/Sapo):** tỷ lệ thịt cắt tươi & rau củ cân ký rất cao (60–80%), khổ giấy k58 hẹp dễ gãy dòng.
   - **Đơn đi chợ online (App BHX, GrabMart, ShopeeFood Mart):** người dùng trẻ không có bill giấy mà có **ảnh chụp màn hình đơn hàng (screenshot)**.
3. **Nỗi đau "khớp nguyên liệu nấu ăn" & "quy đổi đơn vị":**
   - Nếu chỉ lưu tên thô như `"ST TT VNM K.DUONG 1L | SL: 2"` mà không tách quy cách `1L` → `2000 ml` và không khớp về `ingredient_id` có công thức trong catalog (`1.385` nguyên liệu / `588` nguyên liệu có công thức), người dùng sẽ không nhận được gợi ý món ăn và không trừ kho FEFO được.
4. **Hóa đơn không in hạn sử dụng (HSD):**
   - Hóa đơn chỉ cung cấp tên hàng, số lượng, giá và ngày mua — tuyệt đối **không được tự bịa ngày hết hạn**. Tuy nhiên, người dùng có thể quét riêng **nhãn/tem cân siêu thị** (MEATDeli, WinMart, GO!) có in `NSX` / `HSD` qua chế độ `Nhãn sản phẩm`.

### 1.2. Mục tiêu & Chỉ số thành công Pha 1

| Mục tiêu sản phẩm | Chỉ số đo lường (Target) |
|---|---|
| Rút ngắn thời gian nhập 1 hóa đơn 15 món | `< 45 giây` từ lúc mở tab Scan đến lúc xác nhận xong vào tủ |
| Không làm mất thực phẩm thật của người dùng | Tỷ lệ lọc nhầm thực phẩm thành Non-Food (`Food False-Drop`) `< 1%`, và mọi dòng bị lọc đều khôi phục được trong 1 chạm |
| Giữ dữ liệu tài chính & tồn kho chính xác | `100%` hóa đơn `RECEIPT` tuân thủ `expiry_date = NULL`, `expiry_source = 'NONE'`; `0` double-write nhờ `Idempotency-Key` + `UNIQUE(source_scan_item_id)` |
| Giảm thao tác duyệt thủ công | Chỉ đẩy dòng có vấn đề lên nhóm *"Cần kiểm tra"*; dòng sạch tự đánh dấu sẵn `APPROVED` |
| An toàn ngân sách & quyền riêng tư | `0` API key/secret trong APK; giới hạn `20 lượt quét / tủ / ngày`; không log ảnh hay SĐT hội viên |

---

## 2. Phân tách phạm vi (In-Scope vs Out-of-Scope)

| Trong phạm vi Pha 1 (`FW-OCR-P1`) | Ngoài phạm vi (Chủ động đẩy sang Pha 2 / Pha 3 — YAGNI) |
|---|---|
| **Màn #11:** Quét hóa đơn (`RECEIPT`) hỗ trợ chụp 1–4 đoạn bill dài (ML Kit Document Scanner + fallback CameraX) và chọn ảnh thư viện / screenshot đơn hàng online | Quét nhanh HSD bằng camera on-device (ML Kit Text Recognition) ngay bên trong từng dòng của màn Review *(Pha 2)* |
| **Màn #12:** Quét nhãn sản phẩm / tem cân (`PRODUCT_LABEL`) trích xuất tên, khối lượng tịnh, đơn giá, thành tiền, `NSX`, `HSD` | Chip gợi ý HSD nhanh `ESTIMATED` (`+2 / +4 / +7 ngày`) *(Pha 2)* |
| **Màn #13:** Màn hình Review bản nháp 3 tầng (*Cần kiểm tra* / *Đã nhận diện tốt* / mục thu gọn *Đã loại bỏ*), xem zoom ảnh bill gốc, BottomSheet sửa chi tiết & tìm kiếm nguyên liệu catalog | Giải mã mã vạch cân điện tử nội bộ đầu `20` / `21` / `22` *(Pha 2)* |
| **Màn #14:** Xác nhận nhập kho atomic (`confirm_scan`) kèm `Idempotency-Key`, tạo lô `foods` + `stock_events('PURCHASE')` | Chống quét trùng hóa đơn bằng `receipt_fingerprint` / QR cho tủ gia đình *(Pha 2)* |
| **Màn #15:** Lịch sử quét (`ScanHistoryScreen`) theo tủ lạnh hiện tại (mở lại draft `NEEDS_REVIEW`, thử lại `FAILED`, xem lại bill `CONFIRMED`) | Tự học `ingredient_aliases` qua SQL view thống kê `USER_MATCHED` *(Pha 3)* |
| AI Extraction bằng **Google Gemini API** (Primary `gemini-3.6-flash` → Auto-Fallback `gemini-3.5-flash`) + Deterministic Math Audit + Recipe-Aware Catalog Matcher + Gợi ý `location` (`FRIDGE` / `FREEZER` / `PANTRY`) | Hỗ trợ import file PDF/XML hóa đơn điện tử *(Bỏ — YAGNI)*; Hỗ trợ Azure Document Intelligence *(Gỡ bỏ theo quyết định chốt Gemini)* |

---

## 3. Phân quyền theo vai trò tủ lạnh (`fridge_members.role`)

| Hành động | `OWNER` | `EDITOR` | `VIEWER` | Ghi chú thực thi |
|---|:---:|:---:|:---:|---|
| Xem lịch sử quét (`ScanHistory`) & chi tiết bill `CONFIRMED` | ✅ | ✅ | ✅ | RLS `scans_select_member` |
| Mở camera chụp / chọn ảnh / upload lên bucket `receipts` | ✅ | ✅ | ❌ | UI hiện trạng thái chỉ đọc cho `VIEWER`; Storage RLS chặn `INSERT` |
| Tạo scan, chạy `process`, sửa `scan_items`, bấm `Xác nhận nhập tủ` | ✅ | ✅ | ❌ (`403`) | Express + RLS `scans_*_writer`, `scan_items_*_writer`, RPC `confirm_scan` |
| Hủy bản nháp scan (`CANCELLED`) chưa xác nhận | ✅ | ✅ | ❌ (`403`) | RLS `scans_update_writer` (không xóa được scan đã `CONFIRMED`) |

---

## 4. Hành trình người dùng (End-to-End User Flows)

```mermaid
flowchart TD
  A["Mở tab Quét (nút giữa BottomBar)"] --> B{"Kiểm tra tủ active & role"}
  B -- "Chưa có tủ" --> B1["Empty state: Tạo/Chọn tủ (mở F06)"]
  B -- "VIEWER" --> B2["Chế độ chỉ đọc: chỉ xem Lịch sử quét"]
  B -- "OWNER / EDITOR" --> C["ScannerScreen (#11-#12)"]

  C --> C1["Chọn chế độ: Hóa đơn | Nhãn sản phẩm"]
  C --> C2["Bấm Lịch sử quét (TopBar) -> ScanHistoryScreen (#15)"]

  C1 --> D1["Bấm 'Chụp bằng máy quét' -> ML Kit Document Scanner (1-4 trang; fallback CameraX)"]
  C1 --> D2["Bấm 'Chọn từ thư viện / Ảnh chụp đơn online' -> Photo Picker (1-4 ảnh)"]

  D1 --> E["Nén ảnh client: xoay EXIF + max-width 1600px JPEG (giữ nguyên chiều cao)"]
  D2 --> E

  E --> F["Overlay xử lý 2 bước: (1) Đang tải ảnh lên... -> (2) Đang đọc hóa đơn bằng AI..."]
  F -- "Thành công (NEEDS_REVIEW)" --> G["ScanReviewScreen (#13-#14) toàn màn hình"]
  F -- "Lỗi OCR (FAILED / 504 / 429)" --> F1["Thẻ lỗi có nút 'Thử lại' (gọi lại /process) hoặc 'Chụp lại'"]

  G --> G1["Tầng 1: Cần kiểm tra (PENDING - viền Amber)"]
  G --> G2["Tầng 2: Đã nhận diện tốt (APPROVED sẵn)"]
  G --> G3["Tầng 3: Đã loại bỏ (SKIPPED - thu gọn, 1 chạm Khôi phục)"]
  G --> G4["Xem ảnh hóa đơn gốc (Modal zoom) / Đổi ngày mua"]

  G1 -- "Chạm dòng" --> H["ItemEditBottomSheet: sửa tên, tìm nguyên liệu, SL/ĐVT, vị trí, HSD, giá -> Lưu (APPROVED) hoặc Bỏ qua (SKIPPED)"]
  G2 -- "Chạm dòng / Vuốt bỏ" --> H
  G3 -- "Bấm 'Khôi phục'" --> H

  G --> I{"Còn dòng PENDING?"}
  I -- "Còn > 0" --> I1["Nút đáy disabled: 'Còn N món cần kiểm tra' -> bấm cuộn tới dòng PENDING đầu tiên"]
  I -- "0 dòng PENDING & >= 1 APPROVED" --> J["Bấm 'Xác nhận nhập X món vào tủ' (gửi Idempotency-Key)"]
  I -- "0 dòng APPROVED" --> I2["Cho phép 'Hủy phiếu quét' hoặc khôi phục ít nhất 1 món"]

  J -- "200 OK" --> K["Snackbar 'Đã thêm X thực phẩm vào tủ' -> Chuyển sang tab Kho / Lịch sử"]
  J -- "Lỗi mạng" --> J1["Giữ nguyên màn hình & giữ nguyên Idempotency-Key để retry an toàn"]
```

---

## 5. Đặc tả chi tiết 5 màn hình & Thiết kế giao diện (Design System Compliant)

> Toàn bộ màn hình tuân thủ tuyệt đối [`DESIGN_SYSTEM.md`](../DESIGN_SYSTEM.md) và [`UI_REFERENCE.md`](../UI_REFERENCE.md): nền chính `background` (`Cream`/`Night`), card dùng **`FridgeWiseCard`** (`surfaceContainerLowest` + viền `1.dp` `outlineVariant`, tuyệt đối không dùng `Card()` mặc định màu xám), nút chính bo pill `primary` (`Green40`/`Green80`), cảnh báo dùng `tertiaryContainer`/`tertiary` (`Amber`) và `errorContainer`/`error` (`Red`). Hỗ trợ đầy đủ Light/Dark theme và Edge-to-Edge `WindowInsets`.

### 5.1. Màn #11 & #12 — `ScannerScreen` (Capture Hub trong tab `Quét`)

Do tích hợp **Google ML Kit Document Scanner API** (chạy Activity toàn màn hình riêng của Play Services với tính năng tự cắt viền, làm phẳng phối cảnh, khử bóng đổ và chụp nhiều đoạn `setPageLimit(4)`), `ScannerScreen` đóng vai trò **trạm khởi chạy gọn, trực quan và siêu nhanh** (đồng thời có fallback CameraX toàn màn hình giữ nguyên bố cục [`06-scan-receipt-camera.png`](../../assets/06-scan-receipt-camera.png) cho thiết bị không có Google Play Services).

```text
+--------------------------------------------------+
| [Tủ: Tủ nhà ▼]     Quét thực phẩm     [🕒 Lịch sử]|
+--------------------------------------------------+
|                                                  |
|   +------------------------------------------+   |
|   | [  Hóa đơn (active)  ] [ Nhãn sản phẩm ] |   |  <- SegmentedPillTabs
|   +------------------------------------------+   |
|                                                  |
|   +------------------------------------------+   |
|   |              (Illustration)              |   |  <- FridgeWiseCard (shapes.large)
|   |       Quét hóa đơn đi chợ siêu thị       |   |
|   |  Tự tách món, lọc đồ gia dụng, quy đổi   |   |
|   |  khối lượng. Hỗ trợ hóa đơn dài 1–4 đoạn |   |
|   |                                          |   |
|   |  [ 📷  Chụp hóa đơn (1–4 đoạn)       ]   |   |  <- Pill Primary CTA (52.dp)
|   |                                          |   |
|   |  [ 🖼  Chọn ảnh / Ảnh chụp đơn online ]   |   |  <- Pill Outlined/Tonal Button
|   +------------------------------------------+   |
|                                                  |
|   +------------------------------------------+   |  <- surfaceContainerLow info card
|   | 💡 Mẹo quét rõ nét                       |   |
|   | • Đặt bill phẳng, đủ sáng, tránh bóng đổ |   |
|   | • Bill dài GO!/Co.opmart: chụp nối tiếp  |   |
|   |   2–4 đoạn, chừa trùng 1–2 dòng ở mép    |   |
|   | • Đơn BHX/GrabMart online: chọn screenshot|  |
|   +------------------------------------------+   |
|                                                  |
|   Bản nháp chưa duyệt (1)                        |  <- Quick resume nếu có NEEDS_REVIEW
|   +------------------------------------------+   |
|   | Bách hóa XANH · 12 món · Còn 2 cần duyệt |   |
|   | Hôm nay 18:30              [Tiếp tục ->] |   |
|   +------------------------------------------+   |
+--------------------------------------------------+
|  [Công thức] [Yêu thích] (Quét) [Kho] [Báo cáo]  |
+--------------------------------------------------+
```

**Hành vi theo 2 chế độ:**
- **Chế độ `Hóa đơn` (`RECEIPT`):**
  - ML Kit Document Scanner cấu hình `pageLimit = 4`, `scannerMode = SCANNER_MODE_FULL`, `galleryImportAllowed = false` (vì ảnh thư viện/screenshot đi nút riêng để **không bị Document Scanner cắt sai mép ảnh chụp màn hình**).
  - Nút *"Chọn ảnh / Ảnh chụp đơn online"* mở Android `PickMultipleVisualMedia(maxItems = 4)` → đi thẳng qua `ReceiptImageProcessor` (nén chiều ngang max `1600px`, giữ nguyên chiều cao).
- **Chế độ `Nhãn sản phẩm` (`PRODUCT_LABEL`):**
  - ML Kit Document Scanner cấu hình `pageLimit = 1`, hoặc chọn 1 ảnh từ thư viện; mô tả đổi sang *"Quét tem cân thịt/rau (MEATDeli, WinMart, GO!) hoặc bao bì có in NSX & HSD"*.
- **Trạng thái đang xử lý (`Uploading` → `Processing`):**
  - Hiển thị thẻ tiến trình 2 bước rõ ràng (không spinner vô định):
    1. `"Đang tải ảnh hóa đơn lên (1/2)..."`
    2. `"AI đang đọc và đối chiếu nguyên liệu..."` (ước tính 3–8 giây) + nút `"Hủy"` (cho phép thoát về màn Scan, scan đã tạo vẫn xem lại được trong Lịch sử).

### 5.2. Màn #13 & #14 — `ScanReviewScreen` (Full-screen Overlay trên `rootNavController`)

Màn hình mở **toàn màn hình không có BottomBar** để dành toàn bộ diện tích cho danh sách duyệt và thanh xác nhận cố định ở đáy.

```text
+--------------------------------------------------+
| [←]  Duyệt hóa đơn          [🖼 Xem bill] [⋮]    |  <- Menu ⋮: Hủy phiếu quét
+--------------------------------------------------+
| +----------------------------------------------+ |
| | Bách hóa XANH · 20/11/2026                   | |  <- Header Summary Card
| | Tổng trên bill: 146.104 đ · ✅ Khớp tổng tiền| |  <- Hoặc badge Amber: "⚠️ Lệch 12.000 đ"
| | 6 dòng: 2 cần kiểm tra · 2 sẵn sàng · 2 bỏ   | |
| +----------------------------------------------+ |
|                                                  |
| ⚠️ CẦN KIỂM TRA (2)                              |  <- Tầng 1: PENDING (viền Amber/tertiary)
| +----------------------------------------------+ |
| | [!] Thịt ba chỉ heo nhập khẩu      56.604 đ  | |
| |     Gốc: Thit ba chi heo (NK)                | |
| |     0.356 kg (356 g) · [Tủ mát]              | |
| |     [Chip Amber: Đã tự chỉnh dấu phẩy cân ký]| |
| |                 [Bỏ qua]    [Sửa / Duyệt ✓]  | |
| +----------------------------------------------+ |
| +----------------------------------------------+ |
| | [!] Nước ngọt Coca Cola            22.000 đ  | |
| |     Gốc: COCA COLA LON 320ML                 | |
| |     2 lon (640 ml) · [Tủ mát]                | |
| |     [Chip Amber: Chưa khớp công thức]        | |
| |     [Chọn nguyên liệu]  [Giữ không cần khớp] | |
| +----------------------------------------------+ |
|                                                  |
| ✅ ĐÃ NHẬN DIỆN TỐT (2)                          |  <- Tầng 2: APPROVED sẵn
| +----------------------------------------------+ |
| | [✓] Cà chua beef                   18.000 đ  | |
| |     Gốc: Ca chua beef (KG) · Khớp: Cà chua   | |
| |     0.45 kg (450 g) · [Tủ mát]               | |
| +----------------------------------------------+ |
| +----------------------------------------------+ |
| | [✓] Trứng gà                       32.500 đ  | |
| |     Gốc: Trung ga CP vi 10 qua               | |
| |     1 vỉ (10 pcs) · [Tủ mát]                 | |
| +----------------------------------------------+ |
|                                                  |
| ▸ Đã loại bỏ — Không phải thực phẩm (2)         |  <- Tầng 3: SKIPPED (mặc định thu gọn)
|   (Mở ra hiện từng dòng kèm lý do & nút        |
|    [Khôi phục] 1 chạm)                         |
|   - Nước rửa chén Sunlight 750g · Đồ gia dụng  |
|     37.000 đ                       [Khôi phục] |
|   - Túi tự hủy sinh học lớn · Túi & phụ phí    |
|     2.000 đ                        [Khôi phục] |
+--------------------------------------------------+
| [   Còn 2 món cần kiểm tra (Chạm để xem)    ]   |  <- Hoặc khi 0 PENDING:
| [   Xác nhận nhập 4 món vào tủ (129.104 đ)  ]   |  <- Primary Pill CTA (52.dp)
+--------------------------------------------------+
```

**Chi tiết tương tác cốt lõi trên `ScanReviewScreen`:**
1. **Giữ không cần khớp công thức (1 chạm cho món bán lẻ như Coca-Cola, bánh snack):**
   - Với dòng `PENDING` chỉ có duy nhất cờ `UNMATCHED_INGREDIENT` (đã có đủ số lượng, đơn vị và khớp toán), cung cấp ngay nút phụ **"Giữ nguyên (không cần khớp)"** → gọi `PATCH` set `review_status = 'APPROVED'`, `ingredient_id = null`. Người dùng không bị kẹt bắt buộc phải ép Coca-Cola vào một nguyên liệu nấu ăn!
2. **Xem ảnh hóa đơn gốc (`Xem bill`):**
   - Mở Dialog/Modal toàn màn hình hỗ trợ pinch-to-zoom (`detectTransformGestures`) và vuốt chuyển trang `1/N` (tải signed URL ngắn hạn từ Supabase Storage bucket `receipts` bằng JWT user).
3. **`ItemEditBottomSheet` (khi chạm vào bất kỳ dòng nào để chỉnh sửa):**
   - **Tên hiển thị (`name`):** bắt buộc 1–120 ký tự; hiển thị dòng phụ không sửa được `"Nguyên văn bill: <raw_name>"`.
   - **Nguyên liệu chuẩn (`ingredient_id`):** hiện tên nguyên liệu đã khớp + nút `"Đổi nguyên liệu"` (mở thanh tìm kiếm realtime gọi `GET /api/v1/ingredients?q=...`, debounce 250ms, hỗ trợ tiếng Việt không dấu) và nút `"Bỏ liên kết"` (`null`).
   - **Số lượng & Đơn vị (`qty_display`, `unit_display`):** ô số decimal (`> 0`) + dropdown/chip đơn vị phổ biến (`kg`, `g`, `lít`, `ml`, `hộp`, `gói`, `chai`, `lon`, `vỉ`, `quả`, `trái`, `củ`, `bó`, `khay`, `cái`).
   - **Vị trí lưu trữ (`location`):** 3 chip chọn 1 (`Tủ mát` / `Tủ đông` / `Tủ khô`).
   - **Hạn sử dụng (`expiry_date`):** mặc định trống (`Chưa đặt`) cho hóa đơn; bấm mở `DatePickerDialog` → khi user chọn ngày thủ công gửi `expiry_source = 'USER_INPUT'`; nút xóa ngày trả về `expiry_date = null, expiry_source = 'NONE'`.
   - **Giá tiền (`price_vnd`):** ô số nguyên VND (`>= 0`, cho phép `0` với hàng tặng).
   - **Hành động đáy BottomSheet:** `"Bỏ qua món này"` (`SKIPPED`, `skip_reason = 'USER_SKIPPED'`) | `"Lưu & Duyệt"` (`APPROVED`, validate `qty_display > 0` & `unit_display` không rỗng trước khi gọi `PATCH`).
4. **Hành vi nút Xác nhận cuối màn hình (`#14`):**
   - Nếu `pendingCount > 0`: nút hiển thị màu trung tính `"Còn X món cần kiểm tra"`, khi bấm sẽ `animateScrollToItem` cuộn mượt lên dòng `PENDING` đầu tiên (giúp người dùng biết ngay cần làm gì thay vì disable im lặng).
   - Nếu `pendingCount == 0` và `approvedCount > 0`: nút `primary` `"Xác nhận nhập X món vào tủ"` active; ViewModel sinh **1 `Idempotency-Key` (UUID v4) gắn với lần confirm này** và giữ nguyên key đó nếu gặp lỗi mạng để retry không bao giờ tạo đúp lô `foods`.
   - Nếu `pendingCount == 0` và `approvedCount == 0` (toàn bộ bill chỉ là đồ gia dụng/đã bỏ qua): nút chuyển thành `"Hủy phiếu quét này"` (chuyển trạng thái scan sang `CANCELLED`).

### 5.3. Màn #15 — `ScanHistoryScreen`

```text
+--------------------------------------------------+
| [←]  Lịch sử quét · Tủ nhà                       |
+--------------------------------------------------+
| [Tất cả] [Chờ duyệt] [Đã nhập kho] [Lỗi]         |  <- Filter chips (LazyRow)
+--------------------------------------------------+
| +----------------------------------------------+ |
| | Bách hóa XANH                    [Chờ duyệt] | |  <- Badge Amber (NEEDS_REVIEW)
| | Hóa đơn · 20/11/2026 · 146.104 đ             | |
| | Nhấn để tiếp tục duyệt ->                    | |
| +----------------------------------------------+ |
| +----------------------------------------------+ |
| | WinMart+                       [Đã nhập kho] | |  <- Badge Primary/Green (CONFIRMED)
| | Hóa đơn · 18/11/2026 · 152.800 đ             | |
| | Đã nhập 3 món vào tủ                         | |
| +----------------------------------------------+ |
| +----------------------------------------------+ |
| | GO! Thăng Long                         [Lỗi] | |  <- Badge Red (FAILED)
| | Hóa đơn · 17/11/2026                         | |
| | AI đang quá tải — Nhấn để thử lại            | |
| +----------------------------------------------+ |
+--------------------------------------------------+
```

- Phân trang bằng cursor (`meta.next_cursor`) khi cuộn cuối danh sách (`limit = 20`).
- Chạm vào item `NEEDS_REVIEW` → mở `ScanReviewScreen(scanId)` để tiếp tục duyệt.
- Chạm vào item `FAILED` → mở `ScanReviewScreen(scanId)` ở trạng thái lỗi có nút `"Thử xử lý lại"` (gọi lại `POST /scans/{id}/process` trên ảnh đã lưu sẵn trên Storage, **không cần chụp lại bill!**).
- Chạm vào item `CONFIRMED` → mở `ScanReviewScreen(scanId)` ở **chế độ chỉ đọc (Read-only)**: vẫn xem được ảnh bill gốc và danh sách các món đã nhập, ẩn nút sửa và thanh xác nhận.

---

## 6. Ma trận Edge Cases đầy đủ (18 tình huống bắt buộc xử lý)

| ID | Tình huống | Xử lý phía Backend / DB | Xử lý phía Android UI |
|---|---|---|---|
| **EC-01** | Hóa đơn dài GO!/Co.opmart (2–4 đoạn chụp nối tiếp) | Nhận mảng 1–4 ảnh theo thứ tự trong `bill_storage_paths`, gửi cùng lúc trong 1 request Gemini để khử trùng mép; nếu tổng bill vẫn lệch thì gắn cờ `OVERLAP_SUSPECT` lên dòng lặp. | ML Kit Document Scanner `setPageLimit(4)` chụp nhiều trang; màn Review hiện badge cảnh báo nếu có `OVERLAP_SUSPECT`. |
| **EC-02** | Ảnh chụp màn hình đơn đi chợ online (cao, hẹp, định dạng PNG/JPEG) | Chấp nhận `image/jpeg`, `image/png`, `image/webp` tối đa 10 MB/ảnh. | Nút *"Chọn từ thư viện"* bỏ qua ML Kit Scanner, chỉ resize theo chiều ngang `<= 1600px`, **không** cắt chiều cao. |
| **EC-03** | Ảnh chụp điện thoại bị xoay 90°/270° trong EXIF | — | `ReceiptImageProcessor` đọc `ExifInterface` xoay đúng chiều dựng đứng trước khi nén JPEG & upload. |
| **EC-04** | Thiết bị không cài Google Play Services (emulator AOSP/Huawei) | — | Bắt ngoại lệ khả dụng của ML Kit Document Scanner và tự fallback sang màn chụp CameraX nội bộ (hoặc chọn ảnh thư viện). |
| **EC-05** | Bill WinMart in giảm giá WiN `-20%` từng món + lặp tổng giảm giá ở chân bill | Prompt + `OcrAuditService` gộp giảm giá dòng vào `price_vnd` ròng `>= 0` và phát hiện tổng chiết khấu chân bill trùng `SUM(line_discount_vnd)` để không trừ hai lần. | Banner tổng tiền hiển thị `"Khớp tổng tiền"`, giá từng món là giá thực trả (đúng cho Report chi tiêu). |
| **EC-06** | Hàng tặng khuyến mãi giá `0đ` (BHX, GO!) | `price_vnd = 0` hợp lệ (`CHECK price_vnd >= 0`), vẫn tạo lô `FOOD` với `price_vnd = 0` trong `foods`. | Hiển thị `0 đ` (nhãn `"Khuyến mãi"`), cho phép duyệt nhập tủ bình thường. |
| **EC-07** | OCR đọc nhầm dấu phẩy cân ký (`0,214 kg` → `214 kg`) | `OcrAuditService` kiểm chéo `qty × unit_price ≈ price_vnd`: chỉ tự chỉnh khi duy nhất 1 bậc `10/100/1000` khớp **và** tổng bill khớp (gắn `DECIMAL_SHIFT_CORRECTED`, giữ `PENDING`); ngược lại giữ nguyên số gốc + gắn `DECIMAL_SHIFT_SUSPECT` & `MATH_MISMATCH`. | Đẩy lên tầng *"Cần kiểm tra"* kèm chip giải thích rõ để user xác nhận 1 chạm. |
| **EC-08** | Thực phẩm bán lẻ không có trong catalog nấu ăn (Coca-Cola, Oreo) | `ingredient_id = null`, `match_status = 'UNMATCHED'`, `audit_flags = ['UNMATCHED_INGREDIENT']`, `review_status = 'PENDING'`. | Cho phép chọn nguyên liệu gần đúng **hoặc** bấm 1 chạm `"Giữ nguyên (không cần khớp)"` → nhập tủ bình thường (`fallback_category = 'Khác'`). |
| **EC-09** | Non-food / túi nilon bị AI lọc nhầm 1 món ăn (vd `"Mì ly"`) | Lưu ở `scan_items` với `review_status = 'SKIPPED'`, `skip_reason = 'NON_FOOD'` (không xóa mất). | User mở mục *"Đã loại bỏ"* bấm `"Khôi phục"` → mở BottomSheet chỉnh & duyệt. |
| **EC-10** | Toàn bộ hóa đơn chỉ mua đồ gia dụng (0 món ăn) | Tất cả dòng là `SKIPPED` → `approvedCount = 0`, `pendingCount = 0`. | Hiện thông báo `"Không tìm thấy thực phẩm nào trên hóa đơn này"`, cho phép mở mục *Đã loại bỏ* để khôi phục hoặc bấm `"Hủy phiếu quét"`. |
| **EC-11** | User bấm `Xử lý` / `Process` 2 lần song song (double-tap hoặc 2 thành viên cùng mở) | Claim trạng thái atomic `status=in.(UPLOADED,FAILED)` → `PROCESSING`; request thứ 2 nhận `409 CONFLICT` (`SCAN_ALREADY_PROCESSING`). | Nút bị khóa khi đang submit; nếu nhận `409 SCAN_ALREADY_PROCESSING` thì poll `GET /scans/{id}` thay vì báo lỗi đỏ. |
| **EC-12** | Gemini Primary (`gemini-3.6-flash`) trả `503` / `429` hoặc timeout | `FallbackOcrProvider` retry 1 lần rồi tự chuyển sang `gemini-3.5-flash` trong ngân sách timeout 45s. Nếu cả 2 đều lỗi → set `scans.status = 'FAILED'` + `error_message` an toàn. | Hiển thị màn lỗi thân thiện kèm nút `"Thử xử lý lại"` (không cần chụp lại ảnh). |
| **EC-13** | Tủ lạnh vượt quá hạn mức quét trong ngày (`20 scans/fridge/day`) | Đếm số lượt `scans` đã gọi xử lý trong 24h theo `fridge_id`; vượt ngưỡng trả `429 RATE_LIMITED` (`SCAN_DAILY_QUOTA_EXCEEDED`). | Hiện thông báo rõ *"Tủ này đã dùng hết 20 lượt quét hôm nay. Bạn vẫn có thể thêm thực phẩm thủ công."* |
| **EC-14** | User bấm `"Xác nhận nhập tủ"` 2 lần hoặc rớt mạng sau khi server đã commit | `confirm_scan` RPC dùng `private.idempotency_records` + `UNIQUE(foods.source_scan_item_id)`; gửi lại cùng `Idempotency-Key` trả nguyên kết quả cũ. | ViewModel giữ nguyên `confirmIdempotencyKey` cho đến khi rời màn hoặc sửa item; không tạo trùng lô `foods`. |
| **EC-15** | User sửa 1 item ngay trước khi retry `confirm_scan` | `confirm_scan` hash payload theo `scan_id`; nếu scan đã `CONFIRMED` rồi thì `PATCH` trả `409 SCAN_ALREADY_CONFIRMED`. | Khi nhận `409 SCAN_ALREADY_CONFIRMED`, tự reload màn hình sang chế độ Read-only và báo đã nhập thành công. |
| **EC-16** | User có role `VIEWER` trên tủ gia đình | Storage RLS, Express `requireFridgeRole(['OWNER','EDITOR'])`, và DB RLS đồng loạt trả `403 FORBIDDEN`. | Ẩn nút chụp/chọn ảnh trên `ScannerScreen`, chỉ hiện thông báo quyền và lối tắt xem `ScanHistoryScreen`. |
| **EC-17** | Ảnh upload lên không phải hóa đơn/nhãn (ảnh phong cảnh, mờ trắng hoàn toàn) | Gemini trả `lines = []`; backend chuyển `scans.status = 'FAILED'`, `error_message = 'NO_ITEMS_DETECTED'`. | Hiện gợi ý *"Không đọc được dòng hàng nào trên ảnh. Hãy chụp rõ hơn, đủ sáng và phẳng hóa đơn."* + nút `"Chụp lại"`. |
| **EC-18** | User thoát app giữa chừng lúc đang duyệt dở | Bản nháp `NEEDS_REVIEW` và các sửa đổi đã `PATCH` lưu bền vững trên Supabase. | Lần mở lại tab Quét hiện thẻ *"Bản nháp chưa duyệt"* và nằm trong `ScanHistoryScreen`. |

---

## 7. Danh mục chuỗi tiếng Việt chuẩn (`strings.xml`)

| Key gợi ý | Nội dung tiếng Việt |
|---|---|
| `scan_title` | `Quét thực phẩm` |
| `scan_mode_receipt` | `Hóa đơn` |
| `scan_mode_label` | `Nhãn sản phẩm` |
| `scan_action_camera_receipt` | `Chụp hóa đơn (1–4 đoạn)` |
| `scan_action_camera_label` | `Chụp nhãn / tem cân` |
| `scan_action_gallery` | `Chọn ảnh / Ảnh chụp đơn online` |
| `scan_action_history` | `Lịch sử` |
| `scan_progress_uploading` | `Đang tải ảnh lên (%1$d/%2$d)...` |
| `scan_progress_processing` | `AI đang đọc và đối chiếu nguyên liệu...` |
| `scan_review_title` | `Duyệt hóa đơn` |
| `scan_review_section_pending` | `Cần kiểm tra (%1$d)` |
| `scan_review_section_approved` | `Đã nhận diện tốt (%1$d)` |
| `scan_review_section_skipped` | `Đã loại bỏ (%1$d)` |
| `scan_review_math_ok` | `Khớp tổng tiền hóa đơn` |
| `scan_review_math_mismatch` | `Tổng dòng lệch %1$s đ so với hóa đơn` |
| `scan_review_action_keep_unmatched` | `Giữ nguyên` |
| `scan_review_action_restore` | `Khôi phục` |
| `scan_review_cta_pending` | `Còn %1$d món cần kiểm tra` |
| `scan_review_cta_confirm` | `Xác nhận nhập %1$d món vào tủ` |
| `scan_review_confirm_success` | `Đã nhập %1$d thực phẩm vào tủ lạnh` |
| `scan_error_quota` | `Tủ lạnh này đã dùng hết %1$d lượt quét trong hôm nay.` |
| `scan_error_no_items` | `Không đọc được mặt hàng nào. Hãy đặt hóa đơn phẳng, đủ sáng và chụp lại.` |
| `scan_error_viewer_only` | `Bạn đang có quyền Xem trên tủ này nên không thể quét nhập thực phẩm.` |

---

## 8. Tiêu chí nghiệm thu (Definition of Done — Pha 1)

- [ ] Migration `20261125000006_ocr_intake_phase1.sql` chạy sạch trên Supabase và không phá vỡ bất kỳ constraint/RLS/RPC nào đã có.
- [ ] Backend Express triển khai đủ 7 endpoint (`/fridges/:id/scans` GET/POST, `/scans/:id` GET, `/scans/:id/process` POST, `/scans/:id/items/:itemId` PATCH, `/scans/:id/confirm` POST, `/ingredients` GET) khớp 100% [`backend/openapi.yaml`](../../backend/openapi.yaml); `cd backend && npm run check` PASS 100% (unit + Supertest integration).
- [ ] Android triển khai trọn gói `feature/intake/` cho 5 màn `#11`–`#15`, nối trực tiếp vào tab `Quét` giữa trong `MainScaffold`, tuân thủ Design System Light/Dark; `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` PASS 100%.
- [ ] Smoke test end-to-end thành công trên thiết bị/emulator với ảnh hóa đơn Việt Nam thật (BHX / WinMart / GO! nhiều đoạn / screenshot đơn online): upload private Storage → Gemini extraction → Review 3 tầng → `confirm_scan` → kiểm tra lô `foods` và `stock_events('PURCHASE')` trên Supabase.
- [ ] Kiểm tra bảo mật: `0` secret/API key trong APK hay log; không log nội dung ảnh/SĐT hội viên.
