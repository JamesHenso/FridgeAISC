# Đặc tả Chi tiết Nâng cấp UI "Quản lý tủ" (`FridgeManagementScreen` & `MainScaffold` Switcher) — Chuẩn Modern Mobile 2026

> **Lưu ý chuẩn UI hiện hành:** Đây là spec đã chốt của feature Quản lý tủ trước đó; mọi màn hình mới hoặc redesign tiếp theo tuân thủ [`docs/DESIGN_SYSTEM.md`](../DESIGN_SYSTEM.md) (bảng màu Xanh `#05A946` & Trắng `#FFFFFF` theo SignIn + font `Lexend`/`Be Vietnam Pro`, không dùng lại `Cream`/`#12664F`).
> **Kiến trúc thị giác chốt chọn:** Kết hợp **Bento Multi-Fridge Emerald Hub** ([`fridge_bento_emerald_hub_ref.png`](fridge_bento_emerald_hub_ref.png) & [`fridge_bento_add_tile_ref.png`](fridge_bento_add_tile_ref.png)) + **Plate Rescue Kitchen Language** ([`fridge_plate_rescue_kitchen_ref.png`](fridge_plate_rescue_kitchen_ref.png)) + **Pastel Role Pills** ([`fridge_pastel_pills_ref.png`](fridge_pastel_pills_ref.png)).
> **Ràng buộc bắt buộc:** Light-Only Mode (không dùng màu tối, đồng bộ `FridgeWiseTheme`, `ChompColors.Light` `#05A946` / `#F1FAF3` / `#E5F6EA` và typography `Lexend` + `Be Vietnam Pro`).

---

## 1. Tài nguyên có sẵn đã chuẩn bị trong Repo

### 1.1. Ảnh tham chiếu cho Worker 2 đối chiếu qua ADB
- [`docs/references/fridge_bento_emerald_hub_ref.png`](fridge_bento_emerald_hub_ref.png) — Mẫu Hero Summary Card + Bento 2 cột có Card Active phủ xanh Emerald chữ trắng.
- [`docs/references/fridge_bento_add_tile_ref.png`](fridge_bento_add_tile_ref.png) — Mẫu lưới Bento có ô `+ Add` viền nét đứt nằm trực tiếp ở cuối lưới.
- [`docs/references/fridge_plate_rescue_kitchen_ref.png`](fridge_plate_rescue_kitchen_ref.png) — Mẫu bố cục bếp/tủ lạnh, nút pill thanh mảnh, Bottom Sheet và banner Emerald đậm.
- [`docs/references/fridge_pastel_pills_ref.png`](fridge_pastel_pills_ref.png) — Mẫu sắc thái badge pastel (Mint, Lilac, Amber nhạt) đồng điệu với 4 pill Splash mới.

### 1.2. Bộ Vector Drawables XML mới đã tạo trong `app/src/main/res/drawable/`
Tất cả icon `24dp × 24dp` dùng nét `strokeWidth="1.8"` bo tròn (`round`) khớp chuẩn `ic_nav_*.xml`, hỗ trợ `tint` qua Compose `Icon(painterResource(...), tint = ...)`. Illustration chính thay thế ảnh raster kem 3D `illu_fridge_mini.png` (có thể giữ `illu_fridge_mini.png` lại hoặc xóa nếu kiểm tra chắc không còn nơi nào khác tham chiếu).

| File XML | Vai trò & Nơi sử dụng | Tint gợi ý |
|---|---|---|
| [`ic_fridge_kitchen.xml`](../../app/src/main/res/drawable/ic_fridge_kitchen.xml) | Icon tủ lạnh 2 cánh cho tủ bếp chính / tủ mặc định & Switcher Pill | Active: `#FFFFFF` (hoặc `#05A946` trên pill) · Inactive: `#12664F` |
| [`ic_fridge_dorm.xml`](../../app/src/main/res/drawable/ic_fridge_dorm.xml) | Icon tủ mini cho tên chứa *"trọ / mini / phụ / phòng"* hoặc preset chip | Active: `#FFFFFF` · Inactive: `#12664F` |
| [`ic_fridge_shared.xml`](../../app/src/main/res/drawable/ic_fridge_shared.xml) | Icon 2 người cho tủ được chia sẻ (`EDITOR` / `VIEWER`) hoặc chip lọc *"Được chia sẻ"* | Active: `#FFFFFF` · Inactive: `#4E6358` |
| [`ic_fridge_snowflake.xml`](../../app/src/main/res/drawable/ic_fridge_snowflake.xml) | Icon bông tuyết cho tên chứa *"đông / đá / mát / freezer"* hoặc preset chip | Active: `#FFFFFF` · Inactive: `#0284C7` / `#12664F` |
| [`ic_fridge_role_owner.xml`](../../app/src/main/res/drawable/ic_fridge_role_owner.xml) | Vương miện nhỏ trong badge `Chủ tủ` (`FridgeRole.OWNER`) | `#123C29` (Active badge: `#FFFFFF` hoặc `#123C29` trên Lime/Mint) |
| [`ic_fridge_role_editor.xml`](../../app/src/main/res/drawable/ic_fridge_role_editor.xml) | Bút chỉnh sửa nhỏ trong badge `Biên tập` (`FridgeRole.EDITOR`) | `#3F2A6B` trên Pastel Lilac `#E7D4FA` |
| [`ic_fridge_role_viewer.xml`](../../app/src/main/res/drawable/ic_fridge_role_viewer.xml) | Mắt outline mảnh trong badge `Chỉ xem` (`FridgeRole.VIEWER`) | `#4E6358` trên Mint/Sky nhạt `#EAF2EE` |
| [`ic_fridge_check_circle.xml`](../../app/src/main/res/drawable/ic_fridge_check_circle.xml) | Dấu check tròn ở góc trên phải Bento Card đang Active (`isActive`) | `#FFFFFF` trên nền Emerald Active (`#05A946`) |
| [`ic_fridge_chevron_down.xml`](../../app/src/main/res/drawable/ic_fridge_chevron_down.xml) | Mũi tên xuống nhỏ trong Fridge Switcher Pill ở `MainScaffold` TopBar | `#12664F` |
| [`ic_fridge_sliders.xml`](../../app/src/main/res/drawable/ic_fridge_sliders.xml) | Nút mở Chi tiết / Đổi tên (`onDetailsClick`) thay cho `KeyboardArrowRight` cũ | Active: `#FFFFFF` · Inactive: `#3F4945` |
| [`illu_fridge_emerald.xml`](../../app/src/main/res/drawable/illu_fridge_emerald.xml) | Illustration vector 96dp đa lớp (Trắng + Mint `#E5F6EA` + Emerald `#05A946` + Lime `#D5F56C`) thay thế hoàn toàn `illu_fridge_mini.png` trong `FridgeEmptyState` và `FridgeFormBottomSheet` | Giữ nguyên màu vector gốc (`Image(...)`, không tint) |

---

## 2. Hệ Tokens Màu & Typography cho Module `feature/fridge/`

Nên gom các token riêng của màn Quản lý tủ vào một object nội bộ `FridgeUiTokens` (trong `feature/fridge/FridgeUiTokens.kt` hoặc đầu file) bám theo hệ `Color.kt` + `ChompColors.Light` + `AuthColors.Light`:

- **Nền canvas màn hình:** Gradient đứng rất dịu từ `#F1FAF3` (`splashBgTop`) chuyển xuống `#FBF9F3` (`Cream` — đồng bộ `MaterialTheme.colorScheme.background`) hoặc `#F4FAF6`.
- **Hero / Card Active (Trạng thái đang chọn):**
  - Fill gradient nhẹ `#05A946` → `#038C39` (hoặc solid `#05A946` khớp Splash/Auth).
  - Chữ chính & icon: `#FFFFFF` (`Color.White`).
  - Pill phụ trên nền xanh Active (`"Đang sử dụng"`): nền `#FFFFFF.copy(alpha = 0.20f)` hoặc `#D5F56C` (pastel lime từ Splash) chữ `#123C29` / `#FFFFFF`.
  - Box tròn chứa icon tủ trên Active card: nền `#FFFFFF.copy(alpha = 0.22f)`, icon tint `#FFFFFF`.
- **Bento Card Inactive (Các tủ khác):**
  - Fill: `#FFFFFF` (`surfaceContainerLowest`), viền `1.dp` `#DCE7E0` (`outlineVariant` pha nhẹ).
  - Box tròn/vuông bo `14.dp` chứa icon tủ: nền `#E5F6EA` (Mint nhạt), icon tint `#05A946` hoặc `#12664F`.
  - Chữ tên tủ: `#191C1A` (`Ink`), vai trò: pastel role pill gọn phía dưới.
- **Role Badge Pastel Pills (đồng điệu với 4 pill Splash & Top #3 `AI FridgeChef`):**
  - `OWNER` (`Chủ tủ`): Nền `#DDF5E6` (hoặc `#D5F56C` khi highlight), chữ & icon `#123C29`.
  - `EDITOR` (`Biên tập`): Nền `#EFE6FD` (Lilac rất nhạt), chữ & icon `#4A2E80`.
  - `VIEWER` (`Chỉ xem`): Nền `#E5F2FA` (Sky rất nhạt), chữ & icon `#1A4E6E`.
- **Ô `+ Tạo tủ mới` cuối lưới Bento:** Nền `#FFFFFF.copy(alpha = 0.55f)` hoặc `#F6FBF7`, viền nét đứt (`PathEffect.dashPathEffect(floatArrayOf(14f, 10f))`) màu `#05A946.copy(alpha = 0.55f)`, vòng tròn giữa `#E5F6EA` + dấu `+` `#05A946`.
- **Typography:**
  - Tiêu đề màn, Hero Fridge Name, Bento Card Title, Sheet Title: `DisplayFontFamily` (`Lexend` — `MaterialTheme.typography.headlineSmall` / `titleLarge` / `titleMedium`).
  - Role pill, metadata, label form, nút bấm, error/counter: `BodyFontFamily` (`Be Vietnam Pro` — `MaterialTheme.typography.bodyMedium` / `labelMedium` / `labelLarge`).

---

## 3. Phân rã chi tiết từng Phần Layout

### Phần A — Top Bar của `FridgeManagementScreen` (`FridgeManagementScreen.kt`)
- Nền trong suốt hòa vào gradient canvas `#F1FAF3` (khi scroll đổi nhẹ nền sang `#F4FAF6`).
- **Trái (`navigationIcon`):** Nút tròn `40.dp` (hoặc `48.dp` touch target) nền `#FFFFFF`, viền `1.dp` `#DCE7E0`, icon `ArrowBack` `#191C1A` (giữ `testTag("fwFridgesBack")`).
- **Giữa (`title`):** Cụm 2 dòng gọn: tiêu đề `"Tủ lạnh của tôi"` (`Lexend` Bold `19.sp`) + sub-pill đếm số tủ (vd: `"3 tủ khả dụng"` chữ `#3F4945` `12.sp`).
- **Phải (`actions`):** Nút tròn `40.dp` làm mới (`Refresh`), khi đang `isSubmitting` có thể xoay nhẹ icon.

### Phần B — Hero Active Fridge Spotlight Banner (Đầu `FridgeContentList`)
*(Lấy cảm hứng trực tiếp từ thẻ Summary + Living Room của `fridge_bento_emerald_hub_ref.png` & banner Emerald của `fridge_plate_rescue_kitchen_ref.png`)*
- Thẻ lớn bo `24.dp`, padding nội dung `20.dp`, nền gradient `#05A946` → `#038C39` với họa tiết vòng tròn mờ `#FFFFFF.copy(alpha = 0.08f)` ở góc trên phải.
- **Hàng trên:** Badge pill `"ĐANG SỬ DỤNG"` (nền `#D5F56C` chữ `#123C29` + icon `ic_fridge_check_circle` hoặc chấm xanh sáng) bên trái + nút icon tròn mở nhanh Bottom Sheet chi tiết tủ (`ic_fridge_sliders`, `contentDescription = "Chi tiết ${activeFridge.name}"` — hoặc giữ contentDescription này ở card bên dưới để không trùng semantics test node!) bên phải.
- **Phần giữa:** Row gồm Box kính mờ `52.dp` bo `16.dp` chứa icon tủ (tự map theo tên tủ: `ic_fridge_kitchen` / `ic_fridge_dorm` / `ic_fridge_snowflake` / `ic_fridge_shared`) + Tên tủ hiện tại (`Lexend` Bold `22.sp`, tối đa 2 dòng, màu `#FFFFFF`) + dòng phụ hiển thị vai trò & số tủ còn lại (vd: `"Vai trò: Chủ tủ · Chạm thẻ bên dưới để chuyển nhanh"`).

### Phần C — Filter & Overview Bar (Thanh lọc nhanh giữa Hero và Lưới Bento)
- Row gồm 2 phần:
  1. Dải chip lọc ngang (nếu người dùng có nhiều vai trò hoặc ≥ 2 tủ):
     - `"Tất cả (${fridges.size})"` · `"Tủ của tôi (${ownerCount})"` · `"Được chia sẻ (${sharedCount})"`
     - Chip active nền `#123C29` hoặc `#05A946` chữ `#FFFFFF`; chip inactive nền `#FFFFFF` viền `#DCE7E0` chữ `#3F4945`.
     - *(Filter chạy hoàn toàn local trên `fridges` sẵn có ở UI, không cần sửa API hay database; mặc định luôn chọn `"Tất cả"` nên không ảnh hưởng unit/UI test mặc định).*
  2. Chữ đếm hoặc nút nhỏ bên phải `"Chạm để đổi tủ"`.

### Phần D — Lưới Bento 2 Cột (`BentoFridgeGrid`) + Ô `+ Tạo tủ mới`
*(Tham khảo trực tiếp `fridge_bento_emerald_hub_ref.png` & `fridge_bento_add_tile_ref.png`)*
- Bố cục **2 cột** đều nhau (`horizontalArrangement = Arrangement.spacedBy(12.dp)`, `verticalArrangement = Arrangement.spacedBy(12.dp)`), triển khai sạch bằng `LazyVerticalGrid(columns = GridCells.Fixed(2))` hoặc `chunked(2)` bên trong `LazyColumn` (dùng `LazyColumn` bọc `Hero` -> `FilterRow` -> các hàng 2 cột `Row` bằng `spacedBy(12.dp)` giúp chiều cao từng hàng khớp nhau hoàn hảo `IntrinsicSize.Max` và dễ test scroll!).
- **Cấu trúc từng Bento Card (`minHeight ~ 148.dp`, bo `20.dp`):**
  - **Nếu `isActive == true`:** Nền `#05A946` (chữ trắng `#FFFFFF`), border `0.dp` hoặc `1.5.dp` `#038C39`, bóng mờ xanh rất nhẹ; góc trên phải hiển thị icon `ic_fridge_check_circle` + nút `IconButton` chi tiết (`ic_fridge_sliders` tint `#FFFFFF` với `semantics { contentDescription = "${stringResource(R.string.fridge_action_details)} ${fridge.name}" }` — **lưu ý chỉ gắn `contentDescription` này đúng 1 lần cho mỗi tủ** để `FridgeManagementScreenTest` tìm `onNodeWithContentDescription("Chi tiết ...")` không bị lỗi multiple nodes!).
  - **Nếu `isActive == false`:** Nền `#FFFFFF`, viền `1.dp` `#DCE7E0`. Góc trên trái là ô icon `42.dp` bo `12.dp` màu Mint `#E5F6EA` + icon tủ tương ứng; góc trên phải là `IconButton` chi tiết (`ic_fridge_sliders` tint `#4E6358`, `semantics { contentDescription = "Chi tiết ${fridge.name}" }`).
  - **Giữa Card:** Tên tủ (`fridge.name`, `Lexend` SemiBold `15.5.sp`, `maxLines = 2`, ellipsis).
  - **Đáy Card:** Row gồm **Role Pastel Pill** (`icon` + `Chủ tủ` / `Biên tập` / `Chỉ xem`) + nếu `isActive == true` hiển thị nhãn nhỏ `stringResource(R.string.fridge_badge_active)` (`"Đang sử dụng"` — **bắt buộc hiển thị rõ trên UI** để giữ contract UX và test `assertIsDisplayed()`!).
- **Ô cuối cùng của lưới Bento — Tile `+ Tạo tủ mới` (`AddFridgeBentoTile`):**
  - Vẽ viền nét đứt bằng `drawBehind` với `Stroke(width = 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(...))` bo góc `20.dp`.
  - Ở giữa có vòng tròn `44.dp` nền `#E5F6EA` chứa icon `+` (`#05A946`) và chữ `"Tạo tủ mới"` (`Lexend` SemiBold `14.sp`, màu `#123C29`).
  - Ngoài ra ở đáy màn hình có thể bỏ nút thanh dài cũ thô kệch **nếu** đã có tile `+ Tạo tủ mới` + nút tròn/pill gọn trong `topBar` hoặc FAB nhỏ (hoặc giữ 1 `FloatingActionButton` / Extended Pill `"Tạo tủ mới"` gọn góc dưới nếu danh sách dài nhiều hàng — kiểm tra test xem chỉ cần text `"Tạo tủ mới"` vẫn hiện rõ!). **An toàn nhất & đẹp nhất:** đặt Tile `+ Tạo tủ mới` ngay trong lưới Bento (khi <= 6 tủ thấy liền trên 1 màn) **hoặc** dùng nút Floating Pill gọn thanh lịch khi cuộn sâu, miễn không lặp duplicate text gây mơ hồ test!

### Phần E — `FridgeEmptyState`, `Loading` & `Error` State
- **`FridgeEmptyState`:**
  - Card bo `28.dp` nền `#FFFFFF`, viền `1.dp` `#DCE7E0`, padding `28.dp`, đặt giữa nền gradient `#F1FAF3`.
  - Thay `illu_fridge_mini.png` bằng `painterResource(R.drawable.illu_fridge_emerald)` kích thước `112.dp` (có nhịp thở `scale` nhẹ `0.97f -> 1f` hoặc halo pulse tinh tế).
  - Giữ nguyên strings `fridge_empty_title` (`"Bạn chưa có tủ lạnh nào"`), `fridge_empty_subtitle`, và nút pill `#05A946` cao `52.dp` chứa `fridge_action_create_first` (`"Tạo tủ lạnh đầu tiên"`).
- **`Loading` State:** Dùng skeleton shimmer dạng 1 Hero Card + 2 Bento Card nhấp nháy nhẹ (nền `#E5F6EA` / `#FFFFFF`) thay cho 1 vòng xoay `CircularProgressIndicator` đơn độc giữa màn trống! (Giữ `LocalInspectionMode` an toàn cho test/preview).
- **`Error` State:** Card bo `24.dp`, icon cảnh báo trong ô tròn pastel đỏ nhạt `#FFDAD6`, thông báo lỗi + nút `"Thử lại"` bo tròn `#05A946`.

### Phần F — `FridgeFormBottomSheet` (Tạo mới & Chi tiết/Đổi tên)
- Bo góc trên `28.dp`, nền `#FFFFFF` / `#FBFDFB`, thêm **Drag Handle** thanh mảnh (`36.dp × 4.dp`, màu `#C4D9CA`) ở chính giữa trên cùng cho đúng chuẩn Bottom Sheet 2026.
- Header: nút đóng tròn `36.dp` + tiêu đề (`"Tạo tủ lạnh mới"` / `"Chi tiết tủ lạnh"`).
- Illustration `illu_fridge_emerald` (`84.dp`) đặt gọn trong khung bo tròn nền Mint `#E5F6EA` (khi `Details`, kèm luôn Role Pastel Badge ngay dưới tên/ảnh!).
- **Nâng cấp UX Tạo mới (`isCreate`) & Sửa tên (`isEditable`):**
  - Thêm hàng **Gợi ý tên nhanh (Quick Preset Chips)** ngay trên/dưới ô nhập tên (ví dụ: `"Tủ bếp chính"`, `"Tủ phòng trọ"`, `"Tủ nhà ngoại"`, `"Ngăn đông"`) — bấm chip là điền ngay vào `onNameChange(...)` (100% dùng callback `onNameChange` có sẵn, không cần sửa ViewModel!).
  - Ô nhập liệu nâng cấp thành container bo `16.dp` nền `#F6FBF7`, viền thay đổi mượt bằng `animateColorAsState` (bình thường `#DCE7E0`, focus `#05A946` `1.5.dp`, lỗi `MaterialTheme.colorScheme.error`).
  - Nút CTA dưới cùng dùng màu `#05A946` chữ trắng cao `52.dp` bo `CircleShape`, có hiệu ứng nhấn co nhẹ `0.97f`.
- **Trường hợp Read-Only (`EDITOR` / `VIEWER` xem `Details`):**
  - Hiển thị `SheetInfoField` tinh gọn kèm icon tương ứng (`ic_fridge_kitchen` cho Tên tủ, `ic_fridge_role_editor`/`ic_fridge_role_viewer` cho Vai trò) và banner ghi chú nền `#F1FAF3` bo `14.dp` cho dòng `stringResource(R.string.fridge_details_readonly_note)`.

### Phần G — Nâng cấp Fridge Switcher Pill trên `MainScaffold.kt`
- Tại `MainScaffold.kt` (dòng 91–103), thay `TextButton("Quản lý tủ")` thô bằng **`FridgeTopBarSwitcherPill`**:
  - Pill bo tròn cao `38.dp` (`defaultMinSize`), nền `#E5F6EA`, viền `1.dp` `#B7E4C7`.
  - Bên trong gồm: icon `ic_fridge_kitchen` (`16.dp`, tint `#05A946`), chữ `stringResource(R.string.action_fridges)` (hoặc tên tủ active rút gọn + giữ semantics/label rõ ràng), icon `ic_fridge_chevron_down` (`14.dp`, tint `#12664F`).
  - Bắt buộc giữ nguyên `Modifier.testTag("fwFridges")` để không vỡ `AppNavigationTest`.

---

## 4. Đặc tả Animation & Micro-interactions (2026 Motion)

1. **Stagger Entrance Animation:** Khi chuyển vào `FridgeManagementUiState.Content`, Hero card trượt nhẹ lên + fade in (`320ms`), các Bento Card xuất hiện theo stagger nhẹ (`45ms` mỗi ô, an toàn với `LocalInspectionMode.current`).
2. **Active Fridge Morph (`animateColorAsState` + Spring Scale):** Khi bấm chuyển sang một tủ khác:
   - Nền card chuyển mượt `#FFFFFF` ↔ `#05A946` (`tween(260, FastOutSlowInEasing)`).
   - Viền, icon tint, và chữ chuyển đồng bộ (`240ms`).
   - Toàn thẻ nhún spring nhẹ khi nhấn (`scale 0.97f -> 1f`, `dampingRatio = 0.65f`) kèm `HapticFeedbackType.TextHandleMove`.
3. **Hero Card Crossfade (`AnimatedContent`):** Tên tủ trên Hero Spotlight tự trượt/crossfade mượt khi active fridge đổi.
4. **Filter Chip Transition:** Danh sách Bento dùng `animateItem()` (Compose Lazy item placement animation) khi lọc `"Tất cả"` / `"Tủ của tôi"` / `"Được chia sẻ"`.

---

## 5. Ràng buộc Test & Quality Gate
- **Bắt buộc giữ nguyên toàn bộ contract UI cho test hiện tại:**
  - `MainScaffold`: `testTag("fwFridges")`
  - `FridgeManagementScreen`: `testTag("fwFridgesBack")`, string `"Tủ lạnh của tôi"`, `"Đang sử dụng"`, `"Chi tiết ${fridge.name}"` (đúng 1 node `contentDescription` cho mỗi tủ), `"Chi tiết tủ lạnh"`, `"Chỉ chủ tủ mới có quyền đổi tên tủ lạnh này."`, `"Lưu thay đổi"` (không tồn tại khi read-only), `"Bạn chưa có tủ lạnh nào"`, `"Tạo tủ lạnh đầu tiên"`.
- **Quality gate bắt buộc của Worker 1:** `./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug`.
