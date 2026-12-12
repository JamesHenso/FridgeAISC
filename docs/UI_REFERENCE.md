# FridgeWise UI Reference — Legacy Archive & AI Prompt Guide

> [!WARNING]
> **TÀI LIỆU THAM KHẢO LỊCH SỬ (ARCHIVE / LEGACY):**
> Bộ 13 ảnh chụp màn hình trong [`assets/`](../assets/) và các mô tả bố cục/token cũ (`Green40 #12664F`, `Cream #FBF9F3`, `Sage*`, `Amber*`) trong tài liệu này chỉ mang tính **lưu trữ tham khảo lịch sử**.
> **KHÔNG** dùng bộ ảnh hoặc màu cũ trong file này để áp màu hay ép layout cho các tác vụ UI mới hoặc thiết kế lại (redesign).
>
> **Chuẩn UI hiện hành:** Xem [`docs/DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md) — **Light-Only Mode**, bảng màu **Xanh (`#05A946`) & Trắng (`#FFFFFF`)** + bộ font **`Lexend` / `Be Vietnam Pro`** theo màn hình SignIn ([`AuthDesignTokens.kt`](../app/src/main/kotlin/com/fridgewise/app/feature/auth/ui/AuthDesignTokens.kt) & [`Type.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Type.kt)), kết hợp trực tiếp với yêu cầu/mockup mới của người dùng cho từng màn hình.

> **Ranh giới dự án (theo [`CLAUDE.md`](../CLAUDE.md)):**
> - Đây là tài liệu tham chiếu giao diện, **không phải** hợp đồng API hay database schema đã duyệt.
> - Không tự bịa Retrofit endpoints, Supabase SDK calls hay SQL migrations khi implement UI; dùng `UiState` immutable + fake/sample data cho đến khi [`API_CONTRACTS.md`](API_CONTRACTS.md) và [`DATA_MODEL.md`](DATA_MODEL.md) được chốt.
> - Tuân thủ kiến trúc 1 chiều: `XxxRoute` (Hilt) → `XxxViewModel` (`StateFlow<XxxUiState>`) → `XxxScreen` (stateless Composable).

---

## 1. Lưu ý khi xem bộ ảnh Legacy trong `assets/` (Chỉ tham khảo lịch sử)

Nếu cần mở các ảnh cũ trong [`assets/`](../assets/) để đối chiếu ngữ cảnh nghiệp vụ, lưu ý:

1. **Bỏ qua UI hệ điều hành:** Không vẽ lại thanh trạng thái (Status bar) và thanh điều hướng 3 nút Android ở cạnh trên/dưới mỗi ảnh — thay bằng edge-to-edge `WindowInsets` chuẩn Compose.
2. **Bỏ qua overlay thiết bị:** Không vẽ lại nút nổi `"Bảng ở cạnh"` (Samsung Edge Panel) ở mép phải trong [`10-recipe-detail-steps.png`](../assets/10-recipe-detail-steps.png) và vòng xoay pull-to-refresh đang đè lên chữ `"FridgeWise"` ở [`05-inventory-search.png`](../assets/05-inventory-search.png) (chỉ giữ hành vi `PullToRefreshBox` Material 3).
3. **Không dùng trực tiếp ảnh logo bên thứ ba trong Splash mẫu:** Trong [`01-splash-screen.png`](../assets/01-splash-screen.png), hai túi đi chợ ở góc màn hình có chứa logo `"ah"` màu xanh (thương hiệu siêu thị bên ngoài). **Tuyệt đối không cắt/copy nguyên hình từ `assets/` vào `res/drawable/`**.
4. **Không ép màu hay layout từ 13 ảnh cũ:** Mọi màn hình mới hoặc redesign phải bám [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md) và brief/mockup mới do người dùng cung cấp.

---

## 2. Design System Tokens hiện hành (Xem [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md))

Toàn bộ quy chuẩn màu sắc, typography và nguyên tắc Compose linh hoạt đã được chuyển về một nguồn chuẩn duy nhất tại **[`docs/DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md)**. Tài liệu này không còn duy trì bảng ánh xạ `Green40` / `Cream` / `Sage` / `Amber` cũ.

Tóm tắt nhanh chuẩn đang áp dụng:
- **Chế độ hiển thị:** Light-Only Mode (`dynamicColor = false`, `android:forceDarkAllowed="false"`).
- **Bảng màu chuẩn (SignIn Green & White):**
  - Brand Primary: `#05A946` (`BrandGreen`), nhấn `#038C39`, chữ trên xanh `#FFFFFF`, badge xanh nhạt `#E6F6EC`.
  - Nền & bề mặt: trắng `#FFFFFF`, bề mặt phụ `#F2F2F2` (nhấn `#E6E6E6`), viền/divider `#E5E5E5`.
  - Chữ & icon: `#191C1A` (chính), `#8A8A8E` (phụ), `#A0A0A5` (icon phụ). Lỗi (khi cần): `#BA1A1A`.
  - Các token cũ (`Green40 #12664F`, `Cream* #FBF9F3`, `Sage*`, `Amber*`) là **DEPRECATED**, không dùng cho UI mới.
- **Typography:** `Lexend` (`DisplayFontFamily`) cho tiêu đề/số liệu nổi bật và `Be Vietnam Pro` (`BodyFontFamily`) cho nội dung/nhãn/button ([`Type.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Type.kt)).
- **UI Jetpack Compose linh hoạt (Flexible-first):** Tự do thiết kế layout, card, bo góc, spacing, elevation, gradient nhẹ hoặc token cục bộ (`XxxUiTokens`) theo thiết kế mới của người dùng cho từng màn hình; không ép dùng `FridgeWiseCard`.
- **Ngôn ngữ:** Tiếng Việt nhất quán, đặt toàn bộ chuỗi giao diện trong `app/src/main/res/values/strings.xml`.

---

## 3. Thành phần dùng chung hiện có (Gợi ý tùy chọn — `ui/components/`)

Các component trong `app/src/main/kotlin/com/fridgewise/app/ui/components/` có thể tái sử dụng khi phù hợp (không bắt buộc nếu màn hình có thiết kế riêng):

1. **`FridgeWiseCard`** ([`FridgeWiseCard.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/components/FridgeWiseCard.kt)): Helper card viền mảnh mặc định (tùy chọn).
2. **`FridgeWiseBottomBar`:** Thanh điều hướng 5 mục ở màn top-level (`Recipes`, `Favorite`, `Scan`, `Inventory`, `Report`).
3. **`FridgeWiseWordmark`:** Wordmark thương hiệu `"FridgeWise"`.
4. **`FridgeWiseLoadingState` / `FridgeWiseEmptyState` / `FridgeWiseErrorState`:** Các trạng thái chuẩn cho `UiState`.

---

## 4. Mục lục 13 màn hình tham chiếu lịch sử (Legacy Archive)

| # | Ảnh mẫu | Nhóm | Tên Screen gợi ý | Nội dung chính |
|---|---|---|---|---|
| 01 | [`01-splash-screen.png`](../assets/01-splash-screen.png) | Auth / Intro | `SplashScreen` | Màn hình chờ logo + minh họa túi thực phẩm |
| 02 | [`02-auth-sign-in.png`](../assets/02-auth-sign-in.png) | Auth | `SignInScreen` | Đăng nhập Email/Password + Google/Facebook |
| 03 | [`03-auth-sign-up.png`](../assets/03-auth-sign-up.png) | Auth | `SignUpScreen` | Tạo tài khoản kèm tên tủ (`Fridge name`) |
| 04 | [`04-inventory-dashboard.png`](../assets/04-inventory-dashboard.png) | Inventory | `InventoryScreen` | 4 thẻ thống kê + 4 tab trạng thái + danh sách lô |
| 05 | [`05-inventory-search.png`](../assets/05-inventory-search.png) | Inventory | `InventoryScreen` (Search state) | Thanh tìm kiếm mở rộng ngay dưới top bar |
| 06 | [`06-scan-receipt-camera.png`](../assets/06-scan-receipt-camera.png) | OCR / Intake | `ScannerScreen` | Camera quét hóa đơn / sản phẩm |
| 07 | [`07-recipes-browse.png`](../assets/07-recipes-browse.png) | Recipe | `RecipeBrowseScreen` | Danh sách công thức + chip lọc danh mục |
| 08 | [`08-recipes-by-ingredient.png`](../assets/08-recipes-by-ingredient.png) | Recipe | `RecipeByIngredientScreen` | Gợi ý món theo 1 nguyên liệu (`Món với Sả`) |
| 09 | [`09-recipe-detail-top.png`](../assets/09-recipe-detail-top.png) | Recipe | `RecipeDetailScreen` (Top) | Video YouTube, thông số, nguyên liệu `Đang có`/`Cần thêm` |
| 10 | [`10-recipe-detail-steps.png`](../assets/10-recipe-detail-steps.png) | Recipe | `RecipeDetailScreen` (Steps) | Accordion `Sơ chế`, `Thực hiện` theo bước, `Cách dùng` |
| 11 | [`11-favorites-list.png`](../assets/11-favorites-list.png) | Recipe | `FavoriteRecipesScreen` | Banner đếm số món đã lưu + danh sách yêu thích |
| 12 | [`12-analytics-report.png`](../assets/12-analytics-report.png) | Analytics | `ReportScreen` | Tổng chi tiêu, tỷ lệ hết hạn, donut chart nhóm |
| 13 | [`13-settings-notifications.png`](../assets/13-settings-notifications.png) | Settings | `SettingsScreen` | Bật/tắt nhắc hạn dùng & giải thích cơ chế nhắc |

---

## 5. Đặc tả chi tiết từng màn hình (Tham chiếu lịch sử — Legacy)

### 01. Splash Screen — `SplashScreen`

![Splash Screen](../assets/01-splash-screen.png)

- **Bố cục:** Nền `background` (`Cream`) toàn màn hình. Ở giữa căn logo `FridgeWise` (`Fridge` màu `tertiary` + `Wise` màu `primary`) và tagline `"Fresh food. Less waste."`. Hai góc trang trí illustration sạch (lưu ý mục 1.3: không dùng hình chứa logo `"ah"`).
- **Tương tác & State:** Tự động chuyển hướng sau khi kiểm tra trạng thái phiên đăng nhập (vào `SignIn` hoặc `Inventory`).

---

### 02. Sign In — `SignInScreen`

![Sign In Screen](../assets/02-auth-sign-in.png)

- **Bố cục từ trên xuống:**
  1. Banner đầu trang nền `primaryContainer` (`Green90`), bo 2 góc dưới `28.dp`–`32.dp`, chứa logo `FridgeWise` và tagline.
  2. `FridgeWiseCard(shape = MaterialTheme.shapes.extraLarge)` `"Sign in to your account"`: ô nhập Email (icon thư `primary`), ô nhập Password (icon khóa `primary` + nút mắt ẩn/hiện), hàng ngang gồm checkbox `"Remember me"` bên trái và text button `"Forgot Password?"` bên phải, nút pill `primary` `"Sign In"`.
  3. `FridgeWiseCard` phụ `"Or continue with"`: 2 nút vuông bo `shapes.small` cho Google và Facebook, bên dưới là dòng `"Don't have an account? Sign Up"`.
- **State gợi ý (`SignInUiState`):** `email`, `password`, `isPasswordVisible`, `rememberMe`, `isLoading`, `errorMessage`, `fieldErrors`.

---

### 03. Sign Up — `SignUpScreen`

![Sign Up Screen](../assets/03-auth-sign-up.png)

- **Bố cục từ trên xuống:**
  1. Banner đầu trang giống `SignInScreen`.
  2. `FridgeWiseCard(shape = MaterialTheme.shapes.extraLarge)` `"Create an account"`: 4 ô nhập (`Fridge name` với icon người, `Enter your email`, `Password`, `Confirm password`), checkbox đồng ý `"Terms & Conditions"` & `"Privacy Policy"` (link `primary`), nút pill `"Sign Up"`.
  3. `FridgeWiseCard` `"Or continue with"` chứa nút Google & Facebook.
- **Lưu ý domain:** Việc tạo `Fridge name` ngay lúc đăng ký liên kết với bảng `fridges` / `fridge_members` trong [`DATA_MODEL.md`](DATA_MODEL.md).

---

### 04. Inventory Dashboard — `InventoryScreen`

![Inventory Dashboard](../assets/04-inventory-dashboard.png)

- **Bố cục từ trên xuống:**
  1. **Top bar:** Trái icon kính lúp (mở search), giữa wordmark `FridgeWise`, phải icon bánh răng (`Settings`).
  2. **Lưới thống kê 2×2:** 4 `FridgeWiseCard` (`41 In stock` + hình túi rau củ; `0 Use today` + táo đỏ; `0 Use soon` + táo xanh; `3 Clean out` + lõi táo).
  3. **Segmented tabs 4 mục:** Track `surfaceContainer`, mục chọn dùng `primary` (`Stock`, `Today`, `Soon`, `Clean`).
  4. **Danh sách lô thực phẩm:** Mỗi item là `FridgeWiseCard` gồm ảnh vuông bo góc bên trái, tên nguyên liệu (`Sả`, `Chanh`), dòng phụ thời gian lưu (`203 days in`), góc trên phải hiển thị khối lượng (`0.18 kg`), góc dưới phải là action link `"Dùng món này"` màu `primary` (mở màn hình gợi ý món theo nguyên liệu như ảnh 08).
  5. **Bottom Navigation Bar** cố định (tab `Inventory` đang active).

---

### 05. Inventory Search (Trạng thái đang tìm kiếm) — `InventoryScreen`

![Inventory Search](../assets/05-inventory-search.png)

- **Khác biệt so với ảnh 04:**
  - Nút kính lúp ở góc trên trái đổi thành nút `X` để đóng chế độ tìm kiếm.
  - Xuất hiện ô tìm kiếm viền `primary` bo pill ngay dưới top bar (icon kính lúp, text nhập như `"Sả"`, nút `X` xóa nhanh text).
  - Danh sách bên dưới lọc realtime theo từ khóa đang nhập.

---

### 06. Receipt & Product Scanner — `ScannerScreen`

![Receipt Scanner](../assets/06-scan-receipt-camera.png)

- **Bố cục:** Camera preview toàn màn hình với overlay tối mờ (`Color.Black` kèm alpha, chữ/icon `Color.White` theo mục 3 của [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md)).
  - **Top bar:** Trái nút tròn `X` (đóng), giữa tiêu đề `"Quét hóa đơn"`, phải nút tròn bật/tắt đèn flash.
  - **Mode switcher:** 2 pill `"Hóa đơn"` (active nền `primaryContainer` chữ `onPrimaryContainer`) và `"Sản phẩm"` (nền tối viền mảnh) — phản ánh rõ quyết định tách loại dữ liệu receipt và expiry label trong [`DECISIONS.md`](DECISIONS.md).
  - **Khung quét giữa màn hình:** Viền chữ nhật bo góc màu `primaryContainer`, nhãn pill `"GIỮ HÓA ĐƠN TRONG KHUNG"` ở cạnh trên khung và thanh scan line ngang.
  - **Thanh điều khiển đáy:** Pill hướng dẫn `"Đặt hóa đơn phẳng, tránh bóng đổ"`, góc dưới trái nút chọn ảnh từ thư viện, chính giữa nút chụp tròn lớn viền trắng.

---

### 07. Recipes Browse — `RecipeBrowseScreen`

![Recipes Browse](../assets/07-recipes-browse.png)

- **Bố cục từ trên xuống:**
  1. Top bar tối giản: nút Back bên trái, icon kính lúp bên phải.
  2. Header: Tiêu đề `headlineMedium` `"Let's cook it!"`, phụ đề `"Pick the best recipe"`.
  3. Dải `LazyRow` filter chips cuộn ngang: `Tất cả` (active nền `secondaryContainer`), `Canh/Súp`, `Chiên`, `Gỏi/Trộn`, ...
  4. Danh sách dọc dùng component `RecipeListCard`.

---

### 08. Recipes By Ingredient — `RecipeByIngredientScreen`

![Recipes By Ingredient](../assets/08-recipes-by-ingredient.png)

- **Bố cục:** Tái sử dụng hoàn toàn layout của `RecipeBrowseScreen`, chỉ thay tiêu đề thành động theo nguyên liệu được chọn từ màn hình Inventory (ví dụ `"Món với Sả"`).

---

### 09 & 10. Recipe Detail — `RecipeDetailScreen`

![Recipe Detail Top](../assets/09-recipe-detail-top.png)
![Recipe Detail Steps](../assets/10-recipe-detail-steps.png)

- **Bố cục cuộn dọc từ trên xuống:**
  1. **Top bar:** Nút tròn Back bên trái, tiêu đề món chữ in hoa đậm ở giữa (cho phép xuống 2 dòng), nút tròn Favorite bên phải.
  2. **Video preview card:** Ảnh thumbnail 16:9 bo góc, nút Play tròn giữa ảnh (`Color.Black`/`Color.White` overlay), badge `"Xem trên YouTube"` ở góc dưới phải.
  3. **Card tóm tắt 3 cột:** `FridgeWiseCard` hiển thị `Khẩu phần` (`2 người`) | `Thời gian` (`20 phút`) | `Độ khó` (`Dễ`).
  4. **Accordion Card 1 — `Nguyên liệu`:** `FridgeWiseCard` có badge vuông `primaryContainer` chứa icon chiếc lá + mũi tên thu gọn/mở rộng. Bên trong có segmented switch 2 tab (`Đang có` vs `Cần thêm`) để đối chiếu với tồn kho tủ lạnh, và danh sách bullet chấm `primary` gồm tên nguyên liệu bên trái, định lượng bên phải (`30 g`, `300 g`, `2 cây`, `Chưa có định lượng`).
  5. **Accordion Card 2 — `Sơ chế`:** Badge icon bút chì, nội dung mô tả sơ chế.
  6. **Accordion Card 3 — `Thực hiện`:** Badge icon nồi nấu, danh sách các thẻ bước nền `surfaceContainerLow` (`CreamLow`), bo `shapes.small`, mỗi bước có badge tròn số thứ tự (`1`, `2`, `3`) màu `primary` chữ `onPrimary`.
  7. **Accordion Card 4 — `Cách dùng`:** Badge icon dao nĩa + hướng dẫn thưởng thức.

---

### 11. Favorites List — `FavoriteRecipesScreen`

![Favorites List](../assets/11-favorites-list.png)

- **Bố cục từ trên xuống:**
  1. Top bar: Tiêu đề `"Favorite"` bên trái, icon bánh răng Settings bên phải; bên dưới là phụ đề `"Công thức bạn muốn nấu lại"`.
  2. **Hero Summary Banner:** Card bo `shapes.large` nền `tertiaryContainer` (`Amber90`), bên trái có vòng tròn `tertiary` (`Amber40`) chứa icon trái tim `onTertiary`, bên phải hiển thị nhãn `"Món ăn đã lưu"` và số lượng lớn `"3 công thức"`.
  3. Tiêu đề mục `"Danh sách yêu thích"` và danh sách dùng component `RecipeListCard` (trái tim trạng thái đã thích màu `error`).
  4. **Bottom Navigation Bar** cố định (tab `Favorite` đang active).

---

### 12. Analytics & Report — `ReportScreen`

![Analytics Report](../assets/12-analytics-report.png)

- **Bố cục từ trên xuống:**
  1. Top bar: Nút Back, tiêu đề `"Report"` + tên người dùng (`Nguyễn Hữu Khánh`).
  2. Thanh lọc: Dropdown pill `"Tất cả thời gian"` bên trái, thống kê nhanh `"44 lô · 9 nhóm"` bên phải.
  3. **Hero Card tài chính:** Card bo `shapes.large` gradient `Green40` → `Green30`, hiển thị `"TỔNG CHI THỰC PHẨM"` (`841.333 đ`), đường kẻ chia mảnh, dòng `"Chi cho thực phẩm hết hạn"` (`203.921 đ`) kèm badge `"24%"` và thanh progress bar màu `tertiaryContainer` (`Amber90`).
  4. **Card 3 chỉ số tồn kho:** `FridgeWiseCard` gồm `44 Tổng lô` | `0 Sắp hết hạn` | `3 Đã hết hạn` (mỗi cột có icon phân biệt màu).
  5. **Card biểu đồ Donut:** `FridgeWiseCard` với tiêu đề `"Bạn đang mua những gì?"` / `"Phân bố nhóm nguyên liệu đã quét"`, biểu đồ vòng tròn đa sắc với số tổng lớn (`44 lô thực phẩm`) đặt ở tâm donut.
  6. **Bottom Navigation Bar** cố định (tab `Report` đang active).

---

### 13. Settings & Notifications — `SettingsScreen`

![Settings Screen](../assets/13-settings-notifications.png)

- **Bố cục từ trên xuống:**
  1. Top bar: Nút Back + `"Cài đặt"`.
  2. **Hero Banner:** Card bo `shapes.large` nền `primaryContainer` (`Green90`), icon chuông tròn, tiêu đề `"Dùng thực phẩm đúng lúc"` và mô tả `"Nhận nhắc nhở trước khi thực phẩm hết hạn."`.
  3. **Section `THÔNG BÁO`:** `FridgeWiseCard` chứa dòng `"Nhắc hạn dùng"` (icon chuông trên nền `primaryContainer`, phụ đề trạng thái `"Đang tắt"`/`"Đang bật"`, Switch Material 3 bên phải) và nút pill phụ `"Mở cài đặt thông báo Android"`.
  4. **Section `CÁCH NHẮC`:** `FridgeWiseCard` giải thích cơ chế `"Nhắc sớm theo thói quen"` (mặc định trước 3 ngày, nâng lên 5 hoặc 7 ngày theo dữ liệu Report; tối đa 1 thông báo/ngày khung 08:00–20:00).
  5. **Info Banner đáy:** Card nền `surfaceContainer` (`CreamContainer`) với icon `(i)` giải thích thông báo chạy cục bộ trên thiết bị và đồng bộ khi mở app.

---

## 6. Template Prompt cho AI khi tạo hoặc thiết kế lại UI

Copy đoạn prompt dưới đây khi giao cho AI triển khai hoặc nâng cấp một màn hình Compose mới:

```text
Hãy triển khai (hoặc thiết kế lại) màn hình <TênFeature> bằng Jetpack Compose (Material 3) theo yêu cầu/mockup tôi cung cấp và chuẩn UI hiện hành tại `docs/DESIGN_SYSTEM.md`.

Yêu cầu bắt buộc:
1. Kiến trúc & ranh giới dự án (`CLAUDE.md` và `docs/ARCHITECTURE.md`):
   - Tách `XxxRoute` (nối Hilt ViewModel), `XxxScreen` (stateless Composable chỉ nhận `uiState` + callbacks), `XxxViewModel`, và `XxxUiState` (immutable, xử lý đủ Loading / Content / Empty / Error theo nhu cầu).
   - Không gọi Retrofit/Supabase trực tiếp trong Composable hay ViewModel; không tự bịa endpoint/migration ngoài contract đã duyệt.
2. Giao diện, màu sắc & font chữ (`docs/DESIGN_SYSTEM.md`):
   - Chế độ Light-Only (không thêm Dark Mode).
   - Bám bảng màu chuẩn SignIn (Xanh thương hiệu `#05A946`, nhấn `#038C39`, nền xanh nhạt `#E6F6EC`; nền trắng `#FFFFFF`, bề mặt phụ `#F2F2F2`, viền mảnh `#E5E5E5`; chữ chính `#191C1A`, chữ phụ `#8A8A8E`; lỗi `#BA1A1A` khi cần) và bộ font `Lexend` (`DisplayFontFamily`) + `Be Vietnam Pro` (`BodyFontFamily`) từ `ui/theme/Type.kt`.
   - KHÔNG sử dụng các token legacy đã deprecated (`Green40 #12664F`, `Cream* #FBF9F3`, `Sage*`, `Amber*`) hoặc ép layout theo bộ 13 ảnh cũ trong `assets/`.
   - Linh hoạt thiết kế layout, card, bo góc, spacing, elevation, gradient nhẹ hoặc token cục bộ (`XxxUiTokens`) phù hợp nhất với thiết kế/mockup mới của màn hình; không bắt buộc dùng `FridgeWiseCard`.
   - Đảm bảo edge-to-edge WindowInsets, vùng chạm ≥ 48dp, tách toàn bộ text người dùng vào `app/src/main/res/values/strings.xml` (tiếng Việt nhất quán), viết `@Preview` Light và unit test cho ViewModel.
3. Chạy `./gradlew spotlessApply && ./gradlew spotlessCheck lintDebug testDebugUnitTest assembleDebug` để kiểm tra trước khi hoàn tất.
```
