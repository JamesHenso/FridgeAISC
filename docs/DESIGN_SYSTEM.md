# Design System & Chuẩn UI FridgeWise

> **Single Source of Truth cho giao diện mới:** Bảng màu **Xanh – Trắng** và bộ font của màn hình **SignIn** ([`AuthDesignTokens.kt`](../app/src/main/kotlin/com/fridgewise/app/feature/auth/ui/AuthDesignTokens.kt) + [`Type.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Type.kt)) là nguồn chuẩn duy nhất cho mọi màn hình mới và màn hình thiết kế lại.

Ứng dụng chỉ chạy **Light-Only Mode** (`dynamicColor = false`, `android:forceDarkAllowed="false"`, không có nhánh Dark Mode hay `values-night*`). Theme Material 3 hiện được cấu hình tại [`Theme.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Theme.kt), [`Color.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Color.kt), [`Type.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Type.kt) và [`Shape.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Shape.kt).

---

## 1. Bảng màu chuẩn (SignIn Green & White)

Đối chiếu trực tiếp từ `AuthColors.Light` ([`AuthDesignTokens.kt`](../app/src/main/kotlin/com/fridgewise/app/feature/auth/ui/AuthDesignTokens.kt)) và [`Color.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Color.kt):

| Nhóm | Vai trò | Token tham chiếu | Mã Hex |
|---|---|---|---|
| **Brand Primary (Xanh thương hiệu)** | Màu chủ đạo, CTA chính, điểm nhấn thương hiệu | `BrandGreen` / `brandGreen` | `#05A946` |
| Brand Pressed | Trạng thái nhấn của nút/thành phần xanh | `brandGreenPressed` | `#038C39` |
| On Brand | Chữ / icon đặt trên nền xanh thương hiệu | `onBrandGreen` | `#FFFFFF` |
| Soft Green Accent | Nền badge, trạng thái thành công, điểm nhấn xanh nhạt | `successBadgeBg` | `#E6F6EC` |
| **Bề mặt & Nền chính (Trắng sạch)** | Nền màn hình chính, nền card nội dung | `surface` | `#FFFFFF` |
| Bề mặt phụ / Trung tính | Nền chip, ô phụ, nút phụ (vd. nút Google) | `googleButtonBg` | `#F2F2F2` |
| Bề mặt phụ (nhấn) | Trạng thái nhấn của bề mặt/nút phụ | `googleButtonPressed` | `#E6E6E6` |
| Viền mảnh / Divider | Đường gạch chân inactive, divider, viền thẻ nhẹ | `underlineInactive` | `#E5E5E5` |
| **Văn bản & Icon** | Tiêu đề, nội dung chính (`Ink`) | `textPrimary` | `#191C1A` |
| Chữ phụ | Phụ đề, nhãn mô tả, metadata, placeholder | `textSecondary` | `#8A8A8E` |
| Icon phụ | Icon phụ trợ trung tính (vd. icon ẩn/hiện mật khẩu) | `eyeIconTint` | `#A0A0A5` |
| **Ngữ nghĩa trạng thái** | Lỗi validation, cảnh báo nặng, trạng thái lỗi (chỉ dùng khi cần) | `Red40` / `errorRed` | `#BA1A1A` |

> **Lưu ý chuyển tiếp `Theme.kt` / `Color.kt`:** Hiện tại `LightColors` trong `Theme.kt` và một số màn hình cũ (như `ReportUiTokens.kt`) vẫn còn chứa token legacy. Với mọi màn hình mới hoặc khi thiết kế lại màn hình cũ (ví dụ Yêu thích, Báo cáo), **luôn dùng bảng màu SignIn Xanh (`#05A946`) – Trắng (`#FFFFFF`) ở trên** (hoặc token cục bộ của màn hình kế thừa từ bảng này).

### 1.1. Bảng token cũ — DEPRECATED (Legacy)

Các token sau trong [`Color.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Color.kt) và [`Theme.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Theme.kt) được đánh dấu **DEPRECATED** — **tuyệt đối KHÔNG sử dụng** cho màn hình mới hoặc khi redesign màn hình cũ:

| Token cũ (Deprecated) | Mã Hex cũ | Trạng thái & Thay thế |
|---|---|---|
| `Green40` / `Green10` / `Green80` / `Green90` | `#12664F` / `#002117` / `#8CD5B9` / `#A8F2D4` | **Deprecated** — Thay bằng `BrandGreen` (`#05A946`), `#038C39`, `#E6F6EC` |
| `Cream` / `CreamLow` / `CreamContainer` / `CreamHigh` / `CreamHighest` / `CreamDim` | `#FBF9F3` / `#F5F3ED` / `#EFEEE8` / `#E9E8E2` / `#E3E2DC` / `#DBDAD4` | **Deprecated** — Thay bằng nền trắng `#FFFFFF` và trung tính `#F2F2F2` / `#E5E5E5` |
| `Sage10` / `Sage40` / `Sage90` | `#0B1F16` / `#4E6358` / `#D0E8DA` | **Deprecated** — Không dùng cho UI mới; dùng trung tính `#F2F2F2` / `#8A8A8E` hoặc xanh `#E6F6EC` |
| `Amber10` / `Amber40` / `Amber90` | `#2C1600` / `#8A5100` / `#FFDDB8` | **Deprecated** — Không dùng cho UI mới; giữ bảng màu Xanh – Trắng sạch |

---

## 2. Typography chuẩn (`Type.kt`)

Định nghĩa trong [`Type.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Type.kt) và sử dụng đồng bộ trong [`AuthComponents.kt`](../app/src/main/kotlin/com/fridgewise/app/feature/auth/ui/AuthComponents.kt):

- **Tiêu đề / Display (`DisplayFontFamily`):** **`Lexend`** (`lexend_regular`, `lexend_medium`, `lexend_semibold`, `lexend_bold`).
- **Nội dung / Label / Button (`BodyFontFamily`):** **`Be Vietnam Pro`** (`be_vietnam_pro_regular`, `be_vietnam_pro_medium`, `be_vietnam_pro_semibold`, `be_vietnam_pro_bold`).

Thang đo mặc định trong `Typography` (`Type.kt`):

| Style | FontFamily | Weight | Size / LineHeight | Gợi ý sử dụng |
|---|---|---|---|---|
| `displaySmall` | `DisplayFontFamily` (`Lexend`) | `Bold` | `32.sp` / `38.sp` | Số liệu lớn nổi bật |
| `headlineMedium` | `DisplayFontFamily` (`Lexend`) | `Bold` | `26.sp` / `32.sp` | Tiêu đề màn hình chính |
| `headlineSmall` | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `22.sp` / `28.sp` | Tiêu đề section lớn |
| `titleLarge` | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `18.sp` / `24.sp` | Tiêu đề card / dialog |
| `titleMedium` | `BodyFontFamily` (`Be Vietnam Pro`) | `SemiBold` | `16.sp` / `22.sp` | Tiêu đề mục vừa |
| `bodyLarge` | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal` | `16.sp` / `24.sp` | Nội dung chính |
| `bodyMedium` | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal` | `14.sp` / `20.sp` | Nội dung mô tả chuẩn |
| `bodySmall` | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal` | `12.sp` / `16.sp` | Chú thích, metadata |
| `labelLarge` | `BodyFontFamily` (`Be Vietnam Pro`) | `SemiBold` | `14.sp` / `20.sp` | Nút CTA, tab |
| `labelMedium` | `BodyFontFamily` (`Be Vietnam Pro`) | `Medium` | `12.sp` / `16.sp` | Chip, nhãn phụ |
| `labelSmall` | `BodyFontFamily` (`Be Vietnam Pro`) | `Medium` | `11.sp` / `14.sp` | Badge nhỏ |

---

## 3. Nguyên tắc UI Jetpack Compose (Flexible-first)

Hệ thống UI mới ưu tiên **linh hoạt theo thiết kế và yêu cầu của từng màn hình**, không gò bó vào một khuôn mẫu cứng:

- **Không ép layout hoặc ảnh mẫu cũ:** Không bắt buộc màn hình mới phải bám theo bộ 13 ảnh legacy trong `assets/` hay `docs/UI_REFERENCE.md`.
- **Tự do thiết kế thành phần theo brief/mockup:** AI và developer được phép linh hoạt chọn bố cục, kiểu card, bo góc, spacing, elevation, gradient nhẹ hoặc định nghĩa token cục bộ (`XxxUiTokens`) phù hợp với thiết kế người dùng đưa ra cho từng màn hình.
- **Điều kiện nhất quán bắt buộc:**
  1. Bám hệ màu chuẩn **Xanh (`#05A946`) – Trắng (`#FFFFFF`) – Trung tính (`#F2F2F2`, `#E5E5E5`, `#191C1A`, `#8A8A8E`)** và cặp font **`Lexend` + `Be Vietnam Pro`**.
  2. Luôn chạy **Light-Only Mode** (không tự thêm nhánh dark theme).
  3. Đảm bảo **edge-to-edge `WindowInsets`** (`Scaffold` `innerPadding` + `consumeWindowInsets` hoặc `safeDrawingPadding`).
  4. Giữ nguyên kiến trúc **MVVM + UDF** (`XxxRoute` → `XxxViewModel` → `XxxScreen`) và **tiếng Việt nhất quán trong `strings.xml`**.

### 3.1. Gợi ý mặc định cho Card, Shapes & Components (`ui/components/`)

Khi màn hình **không** có thiết kế/mockup riêng quy định khác, có thể dùng nhanh các mặc định sẵn có:

- **Shapes ([`Shape.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/theme/Shape.kt) — `FridgeWiseShapes`):** `extraSmall` `8.dp`, `small` `12.dp`, `medium` `16.dp`, `large` `20.dp`, `extraLarge` `24.dp` (hoặc `AuthShapes` `12.dp` cho nút/banner).
- **Card ([`FridgeWiseCard.kt`](../app/src/main/kotlin/com/fridgewise/app/ui/components/FridgeWiseCard.kt)):** Tiện ích gợi ý (không bắt buộc); hỗ trợ bản thường và bản `onClick`. Lưu ý nếu dùng `Card()` mặc định của Material 3 khi `Theme.kt` chưa đồng bộ hoàn toàn, cần truyền `containerColor` rõ ràng (trắng `#FFFFFF` hoặc trung tính `#F2F2F2`) thay vì để mặc định màu xám/kem cũ.
- **Component dùng chung hiện có trong `ui/components/`:**

| Component | Vai trò gợi ý | Ghi chú accessibility |
|---|---|---|
| `FridgeWiseCard` | Card mặc định (tùy chọn) | Có bản `onClick` |
| `FridgeWiseWordmark` | Top bar, màn auth | Đọc thành một nhãn `"FridgeWise"` |
| `FridgeWiseBottomBar` + `TopLevelDestination` | Màn top-level | Vùng chạm ≥ 48dp, nhãn chữ làm tên đọc |
| `FridgeWiseLoadingState` | `UiState.Loading` toàn màn | — |
| `FridgeWiseEmptyState(title, message, actionLabel?, onAction?)` | `UiState.Empty`, tab "Sắp ra mắt" | — |
| `FridgeWiseErrorState(message, onRetry)` | `UiState.Error` | `liveRegion` để TalkBack đọc lỗi khi xuất hiện |

---

## 4. Lưu ý kỹ thuật bắt buộc (XML, Overlay & Accessibility)

- **Light-Only ở tầng Android XML:**
  - `app/src/main/res/values-v29/themes.xml` & `app/src/main/res/values-v31/themes.xml`: đặt `android:forceDarkAllowed="false"` để chặn OEM/OS tự đảo màu.
  - Không tạo thư mục `values-night*` để tránh chớp nền tối khi người dùng bật Dark Mode hệ thống.
  - `app/src/main/res/values/themes.xml` giữ `Theme.FridgeWise` nền sáng (`android:windowBackground`); `app/src/main/res/values/colors.xml` có `black = #FF000000`, `white = #FFFFFFFF`.
- **Overlay Camera / Video:** Các màn scan hóa đơn/nhãn ở `feature/intake` và chi tiết/video công thức ở `feature/recipe` dùng trực tiếp `Color.Black` / `Color.White` (kèm alpha) để hiển thị nút và chữ rõ trên nền camera/video.
- **Ngôn ngữ & Drawable:**
  - Toàn bộ chuỗi giao diện người dùng đặt trong `app/src/main/res/values/strings.xml` (tiếng Việt nhất quán, không hardcode trong Composable).
  - Icon điều hướng dùng vector trong `res/drawable/ic_nav_*.xml` (hoặc vector `res/drawable/` sạch).
- **Accessibility & Preview:**
  - Mọi thành phần tương tác đảm bảo vùng chạm tối thiểu `48.dp` (`minTouchTarget`) và có `contentDescription` / `semantics` rõ ràng khi cần.
  - Khuyến khích viết `@Preview` ở chế độ Light cho các màn hình và component mới.
