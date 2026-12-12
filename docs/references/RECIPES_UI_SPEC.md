# Đặc tả Chi tiết Nâng cấp UI Trang Công thức (`RecipeScreen` & `RecipeDetailScreen`) — Chuẩn Modern Editorial 2026

> **Nguồn cảm hứng chốt chọn:** [Dribbble #26210817 — Recipe Book Mobile App UI Design](https://dribbble.com/shots/26210817-Recipe-Book-Mobile-App-UI-Design) (cùng bộ ngôn ngữ thiết kế với màn Splash *"Cook smarter not harder"* đã triển khai trong `ChompSplashScreen.kt`).
> **Ràng buộc cốt lõi:**
> 1. **100% Light-Only Mode** (tuyệt đối không thêm Dark Mode, không dùng `isSystemInDarkTheme()`, bám `FridgeWiseTheme` + `ChompColors.Light` + `FridgeUiTokens`).
> 2. **100% dữ liệu thật từ Database Supabase FridgeWise** (`public.recipes`, `public.recipe_details`, `public.recipe_ingredients`, `public.favorites` — **KHÔNG** bịa rating sao ảo hay bảng calo/protein/fat/carbs ảo vốn không tồn tại trong DB!).
> 3. **100% tiếng Việt nhất quán** — toàn bộ nhãn giao diện đặt trong `app/src/main/res/values/strings.xml`.

---

## 1. Tài nguyên có sẵn đã chuẩn bị & xác minh trong Repo

### 1.1. Ảnh tham chiếu sắc nét cho Worker 2 kiểm tra qua ADB (`docs/references/`)
Ảnh gốc độ phân giải `3200×2400` từ Dribbble #26210817 đã được cắt sạch theo từng khu vực:
- [`docs/references/recipes_list_reference.png`](recipes_list_reference.png) — Mẫu **Màn Danh sách Công thức**: nền gradient Lime→Mint, thanh danh mục 3D có viền đen & lấp lánh trên cùng, dòng đếm số món + nút đổi layout Grid + nút lọc, thẻ món nền kem-vàng với ảnh tròn trên nền pastel + badge phương pháp nấu góc trên phải + 3 pill pastel ở đáy.
- [`docs/references/recipe_detail_reference.png`](recipe_detail_reference.png) — Mẫu **Màn Chi tiết Món ăn**: nền pastel lavender-blush toàn màn, nút quay lại & tim tối giản, ảnh đĩa món hình tròn lớn trung tâm, tiêu đề lớn + mô tả, bảng thông số 3 cột kẻ viền đen sắc nét, danh sách hướng dẫn số tròn đen `1, 2, 3, 4`.
- [`docs/references/recipes_category_bar_reference.png`](recipes_category_bar_reference.png) — Cận cảnh **Thanh Danh mục Món ăn**: icon thức ăn 3D tách nền trong suốt, mục đang chọn phóng nhẹ với vòng viền charcoal đậm + 2 ngôi sao 4 cánh (`ic_recipe_sparkle.xml`) ở góc trên phải + chữ đậm `#191C1A`, mục chưa chọn chữ mảnh xám rêu.

### 1.2. Bộ 14 Icon Danh mục 3D Tách nền Trong suốt (`app/src/main/res/drawable/cat_recipe_*.webp`)
- **Nguồn mở sạch, hợp lệ thương mại:** Tuyển chọn đồng bộ từ bộ [`@ingredient-icons/core`](https://github.com/EBf-Studio/ingredient-icons) (giấy phép kép **MIT & CC0-1.0**), chuẩn `256×256` WebP có kênh alpha trong suốt hoàn toàn (~11–23 KB/ảnh, tổng chỉ **199 KB** cho cả 14 danh mục, tải 0ms offline, tuyệt đối không dùng ảnh cắt từ screenshot người dùng).
- **Ánh xạ chính xác theo 12 giá trị thật của `public.recipes.category` trong Supabase** (theo [`F20_RECIPE_CATEGORIES.md`](../contracts/F20_RECIPE_CATEGORIES.md) — **KHÔNG** hardcode danh sách danh mục; lấy động qua `GetRecipeCategoriesUseCase` rồi ánh xạ tên → drawable, danh mục mới tương lai tự fallback về `cat_recipe_default.webp`):

| Giá trị DB `recipes.category` | Số món (DB thật) | Drawable có sẵn (`res/drawable/`) | Ghi chú hiển thị |
|---|---:|---|---|
| `null` *(Tab mặc định)* | 218 | `cat_recipe_all.webp` | Nhãn `"Tất cả"` — bát mì đũa ấm áp giống vibe `"Lunch"` trong mẫu Dribbble |
| `Thịt gà` | 26 | `cat_recipe_chicken.webp` | Đùi gà quay vàng ươm |
| `Thịt heo` | 22 | `cat_recipe_pork.webp` | Thịt ba chỉ xếp lớp 3D |
| `Cá` | 22 | `cat_recipe_fish.webp` | Cá nguyên con bóng mượt tách nền |
| `Thịt vịt` | 21 | `cat_recipe_duck.webp` | Ức vịt khứa caro da đặc trưng |
| `Thịt bò` | 21 | `cat_recipe_beef.webp` | Bít tết bò nướng kèm hương thảo |
| `Mực/Bạch tuộc` | 21 | `cat_recipe_squid.webp` | Mực 3D sạch sẽ |
| `Tôm` | 20 | `cat_recipe_shrimp.webp` | Tôm chín đỏ cam căng mọng |
| `Nấm` | 14 | `cat_recipe_mushroom.webp` | Nấm đông cô nâu khứa hoa |
| `Ốc` | 14 | `cat_recipe_snail.webp` | Nhóm ốc/sò vỏ xanh đen bóng tương phản cao |
| `Cà chua` | 13 | `cat_recipe_tomato.webp` | Cà chua đỏ chín mọng có cuống xanh |
| `Củ quả` | 13 | `cat_recipe_root_veg.webp` | Cà rốt tươi lá xanh nhận diện tức thì |
| `Các loại rau` | 11 | `cat_recipe_leafy_veg.webp` | Bó cải thìa xanh ngọc chuẩn Việt |
| *(Fallback tương lai)* | — | `cat_recipe_default.webp` | Cụm nguyên liệu tổng hợp cho category mới |

### 1.3. Bộ 17 Vector Drawables XML UI (`app/src/main/res/drawable/ic_recipe_*.xml`)
Toàn bộ chuẩn `24dp × 24dp`, nét bo tròn nhất quán, hỗ trợ `tint` linh hoạt trong Compose:

| File XML | Vai trò & Nơi sử dụng | Tint gợi ý |
|---|---|---|
| `ic_recipe_sparkle.xml` | Cặp ngôi sao 4 cánh lấp lánh góc trên phải vòng active danh mục | `#191C1A` (hoặc giữ fill gốc) |
| `ic_recipe_grid_view.xml` | Nút chuyển sang chế độ lưới 2 cột ở thanh công cụ | `#191C1A` |
| `ic_recipe_list_view.xml` | Nút chuyển về chế độ thẻ showcase 1 cột | `#191C1A` |
| `ic_recipe_filter.xml` | Icon thanh trượt lọc cách nấu (`method`) trong pill góc phải | `#191C1A` |
| `ic_recipe_search.xml` | Kính lúp trong ô tìm kiếm bo tròn pill | `#3F4945` |
| `ic_recipe_utensils.xml` | Dao nĩa cho badge cách nấu nhẹ (`Kho`, `Hấp/Tiềm`, `Canh/Súp`, `Gỏi/Trộn`, `Om/Rim`, `Hầm`) & section Thưởng thức | `#191C1A` / `#123C29` |
| `ic_recipe_flame.xml` | Ngọn lửa cho badge cách nấu nhiệt cao (`Chiên`, `Nướng`, `Lẩu`, `Món xào`, `Quay/Rôti`) | `#191C1A` |
| `ic_recipe_servings.xml` | Icon khẩu phần trên pill pastel Lime (`4 người`) | `#191C1A` |
| `ic_recipe_clock.xml` | Icon đồng hồ trên pill pastel Lavender (`25 phút`) | `#191C1A` |
| `ic_recipe_difficulty.xml` | 3 cột mức độ tăng dần giống hệt mẫu Dribbble trên pill pastel Peach (`Dễ` / `Trung bình`) | `#191C1A` |
| `ic_recipe_back.xml` | Mũi tên quay lại mảnh ở TopBar Chi tiết món | `#191C1A` |
| `ic_recipe_heart_outline.xml` | Trái tim viền (chưa yêu thích) | `#191C1A` |
| `ic_recipe_heart_filled.xml` | Trái tim đặc (đã yêu thích trong bảng `public.favorites`) | `#E11D48` |
| `ic_recipe_play.xml` | Nút Play bo tròn trên pill `"Xem video"` YouTube khi `videoUrl != null` | `#D5F56C` trên pill `#191C1A` |
| `ic_recipe_ingredients.xml` | Icon chiếc lá ở tiêu đề mục `Nguyên liệu` | `#191C1A` |
| `ic_recipe_prep.xml` | Icon dao sơ chế ở tiêu đề mục `Sơ chế` | `#191C1A` |
| `ic_recipe_check.xml` | Dấu tick khi đánh dấu đã chuẩn bị nguyên liệu / hoàn thành bước nấu | `#FFFFFF` trên nền `#05A946` |

---

## 2. Phân tích Hệ thống Font chữ (Typography System)

### 2.1. Giải mã Typography trong mẫu Dribbble #26210817
- **Display & Headings** (`172 lunches`, `Pasta Bolognese`, `Pork Ramen, 520 Kcal`, `28 g`, `instructions:`, nhãn danh mục đang chọn `Lunch`): Sử dụng sans-serif hình học hiện đại, độ rộng chữ thoáng, x-height lớn, tracking hơi nén (`-0.3sp` đến `-0.5sp`), mang tinh thần sạch sẽ kiểu editorial ẩm thực (rất gần `Space Grotesk` / `Lexend`).
- **Body, Mô tả & Metadata Pills** (`italian lunch with rich meat sauce`, `35 mins`, `Medium`, các bước `Marinate pork...`): Sans-serif trung tính dễ đọc ở cỡ `12sp–14.5sp`, khoảng cách dòng rộng rãi (`lineHeight` = `1.45×–1.55×`).
- **Tương phản nhãn danh mục:** Mục chưa chọn (`Breakfast`, `Drinks`, `Desserts`) dùng cỡ nhỏ hơn một bậc, nét mảnh, màu xanh rêu dịu (`#566A54`); mục đang chọn (`Lunch`) chuyển ngay sang font Display đậm (`SemiBold`), mực than `#191C1A`.

### 2.2. Ánh xạ chuẩn sang Bộ Font chính thức của FridgeWise (`ui/theme/Type.kt`)
FridgeWise **đã có sẵn** cặp font tối ưu hoàn hảo cho tiếng Việt có dấu và đồng bộ tuyệt đối với Splash/Auth/Fridge Management — **KHÔNG** tải thêm font thứ 3 để giữ APK nhẹ:
- **`DisplayFontFamily` = `Lexend`** (`lexend_regular`, `lexend_medium`, `lexend_semibold`, `lexend_bold`)
- **`BodyFontFamily` = `Be Vietnam Pro`** (`be_vietnam_pro_regular`, `be_vietnam_pro_medium`, `be_vietnam_pro_semibold`, `be_vietnam_pro_bold`)

### 2.3. Bảng Thang đo Typography chi tiết cho 2 màn hình

| Vị trí hiển thị | Font Family | Weight | Size | LineHeight | Tracking | Màu |
|---|---|---|---:|---:|---:|---|
| Category label (Đang chọn) | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `13.sp` | `16.sp` | `-0.1.sp` | `#191C1A` |
| Category label (Chưa chọn) | `BodyFontFamily` (`Be Vietnam Pro`) | `Medium` | `12.sp` | `16.sp` | `0.sp` | `#566A54` |
| Count headline (`"218 món ăn"`, `"26 món Thịt gà"`) | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `20.sp` | `26.sp` | `-0.3.sp` | `#191C1A` |
| Showcase Card — Tên món | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `18.sp` | `23.sp` | `-0.2.sp` | `#191C1A` |
| Showcase Card — Mô tả ngắn (tối đa 2 dòng) | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal` | `13.sp` | `19.sp` | `0.1.sp` | `#3F4945` |
| Card Method Badge & 3 Metadata Pills | `BodyFontFamily` (`Be Vietnam Pro`) | `Medium` | `12.sp` | `16.sp` | `0.1.sp` | `#191C1A` |
| Detail — Tên món chính | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `26.sp` | `32.sp` | `-0.4.sp` | `#191C1A` |
| Detail — Mô tả món | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal` | `14.5.sp` | `22.sp` | `0.1.sp` | `#2E3532` |
| Detail — Bảng 3 cột (Nhãn: `khẩu phần`, `thời gian`, `độ khó`) | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal` | `12.sp` | `16.sp` | `0.2.sp` | `#464E4A` |
| Detail — Bảng 3 cột (Giá trị: `4 người`, `25 phút`, `Dễ`) | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `17.sp` | `22.sp` | `-0.2.sp` | `#191C1A` |
| Detail — Tiêu đề mục (`Nguyên liệu:`, `Sơ chế:`, `Hướng dẫn:`) | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `20.sp` | `26.sp` | `-0.2.sp` | `#191C1A` |
| Detail — Tên nguyên liệu / Nội dung bước làm | `BodyFontFamily` (`Be Vietnam Pro`) | `Normal`/`Medium` | `14.5.sp` | `22.sp` | `0.1.sp` | `#191C1A` |
| Detail — Số thứ tự trong vòng tròn đen (`1`, `2`, `3`) | `DisplayFontFamily` (`Lexend`) | `SemiBold` | `13.sp` | `14.sp` | `0.sp` | `#FFFFFF` |

---

## 3. Hệ thống Màu sắc & Gradient (`RecipeUiTokens.kt` — Light-Only)

Lấy mẫu trực tiếp từ ảnh gốc `3200×2400` của Dribbble #26210817 và hòa sắc chính xác với `ChompColors.Light` (`#05A946`, `#D5F56C`, `#E7D4FA`, `#BEE7FB`, `#191C1A`) để tạo một trải nghiệm liền mạch từ Splash → Auth → Fridge → Recipes:

```kotlin
object RecipeUiTokens {
    // Screen 1: Recipes List Canvas Gradient (Lime nhạt trên -> Bạc hà mát dưới)
    val ListBgTop = Color(0xFFE5FA9E)      // Soft fresh lime (đồng điệu Dribbble & Splash pill4)
    val ListBgMid = Color(0xFFDDF4B9)      // Pastel lime-mint transition
    val ListBgBottom = Color(0xFFCAE9D1)   // Cool sage mint (đồng điệu FridgeWise green)

    // Screen 1: Category Bar
    val CategoryRingActive = Color(0xFF191C1A)
    val CategoryLabelActive = Color(0xFF191C1A)
    val CategoryLabelInactive = Color(0xFF566A54)

    // Screen 1: Search & Toolbar Controls
    val SearchSurface = Color(0xE8FFFFFF)
    val SearchBorder = Color(0xFFC5E0C0)
    val FilterPillSurface = Color(0xFFF7FCEB)
    val FilterPillBorder = Color(0xFFCFE6C4)
    val FilterActiveBadgeBg = Color(0xFF191C1A)
    val FilterActiveBadgeFg = Color(0xFFFFFFFF)

    // Screen 1: Editorial Recipe Showcase Card
    val CardSurface = Color(0xFFF7FCE4)    // Kem vàng sáng dịu chuẩn Dribbble (#F6FBDE tinh chỉnh)
    val CardBorder = Color(0xFFE2EECB)
    val MethodTagSurface = Color(0xE6FFFFFF)

    // Screen 1: 4 Pastel Backdrops xoay vòng phía sau đĩa tròn món ăn
    val PlateBackdropLavender = Color(0xFFDFC4E6)
    val PlateBackdropPeach = Color(0xFFFDC4B0)
    val PlateBackdropSky = Color(0xFFC2E7FB)
    val PlateBackdropMint = Color(0xFFC4ECD4)

    // Screen 1: 3 Pastel Metadata Pills ở đáy thẻ
    val PillServingsBg = Color(0xFFD5F56C)    // Lime (khớp Splash pill4)
    val PillTimeBg = Color(0xFFE5C9EC)        // Lavender (khớp Dribbble & Splash pill2)
    val PillDifficultyBg = Color(0xFFF9B88B)  // Warm Peach (khớp Dribbble Medium pill)

    // Screen 2: Recipe Detail Canvas Gradient (Pastel Lavender-Blush đặc trưng Dribbble)
    val DetailBgTop = Color(0xFFFCE2FD)
    val DetailBgMid = Color(0xFFF8ECFF)
    val DetailBgBottom = Color(0xFFFDF6FE)
    val DetailCardSurface = Color(0xB8FFFFFF)
    val DetailTableBorder = Color(0xFF191C1A)
    val DetailTableFill = Color(0x4DFFFFFF)
    val DetailServingCardBg = Color(0xFFEAF9E1)
    val DetailServingCardBorder = Color(0xFFBDE4B9)

    // Common Inks & Brand Accents
    val InkPrimary = Color(0xFF191C1A)
    val InkSecondary = Color(0xFF3F4945)
    val InkMuted = Color(0xFF5C6661)
    val BrandEmerald = Color(0xFF05A946)
    val DeepPine = Color(0xFF12664F)
    val FavoriteRed = Color(0xFFE11D48)
    val SkeletonLight = Color(0x99FFFFFF)
}
```

> **Lưu ý về `MainScaffold` TopAppBar & BottomBar:**
> - **Giữ nguyên** cấu trúc 5 tab của `FridgeWiseBottomBar` (để không phá `AppNavigationTest.kt` và đồng bộ 5 tab của FridgeWise).
> - Trong `MainScaffold`, khi `selected == TopLevelDestination.RECIPES`, đổi mượt `TopAppBarDefaults.topAppBarColors(containerColor = RecipeUiTokens.ListBgTop)` (hoặc `animateColorAsState`) để nền TopBar hòa liền một dải gradient với Thanh Danh mục phía dưới!
> - **Màn Chi tiết Món ăn (`RecipeDetailDestination`)** đặt ở **`rootNavController` ngoài** của `MainScaffold` (giống hệt `FridgeManagementDestination`) để hiển thị **toàn màn hình** không bị kẹt TopAppBar/BottomBar bên ngoài, chuẩn xác 100% như `recipe_detail_reference.png`!

---

## 4. Ánh xạ 100% Dữ liệu thật từ Database Supabase (Không bịa dữ liệu ảo)

Tất cả các bảng và RLS policy **đã tồn tại sẵn** trong `supabase/migrations/20261118000002_core_tables_and_constraints.sql` & `20261118000003_rls_and_storage_policies.sql` (`authenticated` có quyền `SELECT` trên `recipes`, `recipe_details`, `recipe_ingredients`, và `SELECT/INSERT/DELETE` trên `favorites` của chính mình). **Không cần tạo thêm SQL migration.**

| Thành phần UI trong mẫu Dribbble | Dữ liệu thật FridgeWise DB | Ghi chú kỹ thuật |
|---|---|---|
| Thanh danh mục trên cùng (`Breakfast`, `Lunch`...) | `Tất cả` + `recipes.category` (12 nhóm gom qua `GetRecipeCategoriesUseCase`) | Lọc PostgREST: `eq("category", selectedCategory)` |
| Dòng đếm `"172 lunches"` | `RecipePage.total` + tên danh mục đang chọn (`"218 món ăn"` / `"26 món Thịt gà"`) | Dùng `Count.EXACT` đã có sẵn |
| Nút lọc `[≡ 3]` | `recipes.method` (11 cách nấu thật từ `RecipeCookingMethods.filters`) | Mở `ModalBottomSheet` chọn phương pháp nấu |
| Ảnh đĩa món trên thẻ danh sách | `recipes.image_url` (cắt tròn `CircleShape` + viền đĩa trắng `3.dp` đặt lệch trái trên nền pastel) | Fallback ảnh lỗi → `cat_recipe_*.webp` của category |
| Tag góc trên phải thẻ (`Classic` / `Popular`) | `recipes.method` (`Kho`, `Nướng`, `Chiên`, `Canh/Súp`...) | Nhóm lửa dùng `ic_recipe_flame`, nhóm còn lại `ic_recipe_utensils` |
| Pill 1 (`★ 4.9`) | `recipe_details.servings` → `"${servings} người"` (`ic_recipe_servings`) | Ẩn pill nếu `servings <= 0` |
| Pill 2 (`🕒 35 mins`) | `recipe_details.time_minutes` → `"${timeMinutes} phút"` (`ic_recipe_clock`) | Ẩn pill nếu `timeMinutes <= 0` |
| Pill 3 (`📶 Medium`) | `recipe_details.difficulty` → `"Dễ"` / `"Trung bình"` / `"Khó"` (`ic_recipe_difficulty`) | Ẩn pill nếu blank |
| Ảnh tròn trung tâm màn Chi tiết | `recipes.image_url` (`252.dp` tròn viền `#191C1A` `2.5.dp`) + pill nổi `"Xem video"` nếu `recipe_details.video_url != null` | Nhấn `"Xem video"` mở YouTube bằng `LocalUriHandler` |
| Nút Tim góc trên phải màn Chi tiết | Bảng `public.favorites` (`user_id = auth.uid()`, `recipe_id`) | Optimistic toggle + rollback + Snackbar nếu lỗi mạng |
| Tiêu đề + Mô tả màn Chi tiết | `recipes.name` + `recipes.description` + eyebrow `category · method` | Không gắn kcal giả |
| Bảng 3 cột viền đen (`protein \| fat \| carbs`) | `khẩu phần` (`servings`) \| `thời gian` (`time_minutes`) \| `độ khó` (`difficulty`) | Giữ đúng thẩm mỹ bảng kẻ khung 1.2dp `#191C1A` của Dribbble |
| Danh sách Nguyên liệu *(bổ sung thiết yếu từ DB)* | `recipe_ingredients` (sắp theo `sort_order`): `name`, `quantity_text`, `unit_text`, `is_estimate` | Nếu `is_estimate` hoặc thiếu định lượng → hiển thị `"Vừa đủ"`; cho phép chạm đánh dấu đã chuẩn bị |
| Mục Sơ chế *(bổ sung từ DB — 218/218 món có)* | `recipe_details.preparation` | Ẩn nếu rỗng |
| Mục `Hướng dẫn:` (vòng tròn số đen `1, 2, 3, 4`) | `recipe_details.instructions` (JSONB array `[{step, text}]`) | Chạm từng bước đánh dấu hoàn thành (tròn đen → tròn xanh `#05A946` + tick) |
| Mục Cách dùng *(215/218 món có)* | `recipe_details.serving_text` | Khối nhấn nền Mint nhạt ở cuối trang |

---

## 5. Phân rã Chi tiết Layout & Kiến trúc Thành phần

### 5.1. Màn 1 — Danh sách Công thức (`RecipeScreen.kt` + `RecipeViewModel.kt`)
1. **Bỏ `CategoriesEntry` cũ** trong `FridgeWiseNavHost.kt` (không còn thẻ `"Xem theo danh mục"` thô kệch nằm trên đầu `RecipeRoute` nữa — thanh danh mục 3D tích hợp trực tiếp ở đầu `RecipeScreen`!).
2. **Phần A — `RecipeCategoryBar` (Thanh danh mục 3D cuộn ngang):**
   - `LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp))`, `padding(top = 8.dp, bottom = 10.dp)`.
   - Item đầu tiên luôn là **`Tất cả`** (`category = null`, icon `cat_recipe_all.webp`), tiếp theo là danh sách `RecipeCategory` động từ `GetRecipeCategoriesUseCase` (khi đang tải facets lần đầu, hiển thị mượt dải 5 placeholder tròn nhẹ hoặc item `"Tất cả"` trước để không giật layout).
   - Mỗi ô (`width = 76.dp`, `clickable`, `testTag("recipeCategory_${name}")`):
     - `Box(Modifier.size(72.dp), contentAlignment = Alignment.Center)`:
       - Khi `isSelected`: vẽ vòng viền charcoal `2.5.dp` (`#191C1A`) kích thước `66.dp` ôm quanh icon + đặt `Icon(painterResource(R.drawable.ic_recipe_sparkle))` (`22.dp`) ở `Alignment.TopEnd` (`offset(x = 4.dp, y = (-3).dp)`).
       - Ảnh món 3D `Image(painterResource(categoryIconRes(name)))` kích thước `52.dp` (unselected) ↔ `58.dp` (selected, scale spring `1.10f`).
     - `Spacer(4.dp)` + `Text` tên danh mục (`maxLines = 1`, `TextOverflow.Ellipsis`, `Lexend SemiBold 13.sp #191C1A` khi chọn vs `Be Vietnam Pro Medium 12.sp #566A54` khi chưa chọn).
3. **Phần B — Ô Tìm kiếm Pill thanh mảnh (`RecipeSearchBar`):**
   - `padding(horizontal = 16.dp)`, `heightIn(min = 46.dp)`, `CircleShape`, nền `RecipeUiTokens.SearchSurface`, viền `1.dp` `SearchBorder`.
   - Leading icon `ic_recipe_search` (`18.dp`), placeholder `R.string.recipe_search_placeholder`, nút `Close` xóa nhanh khi `query.isNotEmpty()`, `ImeAction.Search`.
4. **Phần C — Thanh Đếm & Công cụ (`RecipeToolbarRow`):**
   - `padding(horizontal = 16.dp, top = 14.dp, bottom = 10.dp)`, `Row(Arrangement.SpaceBetween, Alignment.CenterVertically)`.
   - Trái: Số lượng món (`"${totalCount} món ăn"` hoặc `"${totalCount} món ${selectedCategory}"`), `Lexend SemiBold 20.sp`.
   - Phải:
     - Nút đổi chế độ xem (`testTag("recipeViewModeToggle")`): `IconButton` `38.dp` dùng `ic_recipe_grid_view` (khi đang ở List) / `ic_recipe_list_view` (khi đang ở Grid).
     - Nút lọc phương pháp nấu (`testTag("recipeMethodFilterBtn")`): Pill `Surface(CircleShape, color = FilterPillSurface, border = 1.dp FilterPillBorder)` gồm `ic_recipe_filter` (`16.dp`) + số bộ lọc đang bật (nếu `selectedMethod != ALL`, hiển thị vòng tròn nhỏ nền `#191C1A` chữ trắng `"1"` hoặc tên method ngắn). Nhấn mở **`MethodFilterBottomSheet`** (`ModalBottomSheet`, nền `#FAFDF5`, danh sách 12 phương pháp nấu thật dạng FlowRow/Grid chips + nút `"Đặt lại"`).
   - Nếu `selectedMethod != RecipeCookingMethods.ALL`, hiển thị thêm 1 chip nhỏ gọn có dấu `✕` ngay dưới toolbar (`"Cách nấu: $selectedMethod"`) để bỏ lọc 1 chạm.
5. **Phần D — Danh sách Món ăn (2 chế độ hiển thị mượt mà):**
   - **Chế độ mặc định — Showcase Editorial 1 Cột (`RecipeShowcaseCard`):**
     - `Surface(shape = RoundedCornerShape(26.dp), color = CardSurface, border = 1.dp CardBorder, shadowElevation = 2.dp)`, `onClick = { onRecipeClick(recipe.id) }`, padding trong `12.dp`.
     - **Khối ảnh Pastel trên (`height = 172.dp`, `fillMaxWidth()`, `clip(RoundedCornerShape(18.dp))`):**
       - Nền màu xoay vòng 4 pastel (`PlateBackdropLavender`, `PlateBackdropPeach`, `PlateBackdropSky`, `PlateBackdropMint`) theo `Math.floorMod(recipe.id.hashCode(), 4)`.
       - **Đĩa món tròn nghệ thuật lệch trái:** `Box` kích thước `194.dp` đặt tại `Alignment.CenterStart`, `offset(x = (-16).dp)`, `shadow(10.dp, CircleShape)`, `border(3.dp, Color.White, CircleShape)`, `clip(CircleShape)`, nền trắng kem chứa `AsyncImage(model = recipe.imageUrl, contentScale = ContentScale.Crop)` (khi null/error hiển thị ảnh 3D `cat_recipe_*.webp` của category tương ứng).
       - **Badge Cách nấu góc trên phải (`Alignment.TopEnd`, `padding(12.dp)`):** Pill `MethodTagSurface` (`#E6FFFFFF`), `CircleShape`, chứa icon `ic_recipe_flame` hoặc `ic_recipe_utensils` (`14.dp`) + `recipe.cookingMethod`.
       - **Badge Video góc dưới phải (nếu `recipe.videoUrl != null` hoặc `recipe.videoId != null`):** Pill tối nhỏ gọn `#CC191C1A` chứa `ic_recipe_play` (`11.dp`, tint `#D5F56C`) + `"Video"` (`11.sp`, trắng).
     - **Khối thông tin dưới (`padding(top = 12.dp, start = 4.dp, end = 4.dp, bottom = 2.dp)`):**
       - Tên món (`Lexend SemiBold 18.sp`, tối đa 2 dòng).
       - Mô tả (`Be Vietnam Pro 13.sp`, `#3F4945`, tối đa 2 dòng — ẩn nếu blank).
       - Hàng 3 pill pastel (`FlowRow` hoặc `Row`, `spacedBy(8.dp)`):
         - Pill 1 (`PillServingsBg` `#D5F56C`): `ic_recipe_servings` + `"${recipe.servings} người"`
         - Pill 2 (`PillTimeBg` `#E5C9EC`): `ic_recipe_clock` + `"${recipe.cookingTimeMinutes} phút"`
         - Pill 3 (`PillDifficultyBg` `#F9B88B`): `ic_recipe_difficulty` + `"${recipe.difficulty}"`
   - **Chế độ Lưới 2 Cột (`RecipeCompactGridCard`, khi bật toggle Grid):**
     - Render từng cặp 2 món trong cùng `LazyColumn` (tránh xung đột nested scroll & giữ nguyên cơ chế phân trang `loadMore`!).
     - Thẻ bo `22.dp` nền `CardSurface`, ảnh tròn `104.dp` viền trắng đặt giữa khung pastel `124.dp`, tên món 2 dòng (`14.sp` `Lexend SemiBold`), dòng cuối 2 pill mini (thời gian + độ khó).
6. **Trạng thái Loading / Empty / Error / Pagination:**
   - **Loading:** 3 thẻ skeleton pastel pulsing mô phỏng đúng cấu trúc `RecipeShowcaseCard` (không chỉ hiện vòng tròn xoay giữa màn trống).
   - **Empty:** Card minh họa `cat_recipe_all.webp` + thông điệp tìm kiếm giữ nguyên chuỗi `R.string.recipe_empty_query` (`"Không tìm thấy công thức cho \"%1$s\"."`) để giữ nguyên `RecipeScreenTest.rendersEmptyState` + nút `"Xóa bộ lọc"` khi đang lọc category/method!
   - **PaginationError:** Giữ nguyên văn bản lỗi + nút `R.string.recipe_retry_more` (`"Thử tải thêm"`) để giữ nguyên `RecipeScreenTest.paginationErrorShowsMessageAndRetriesOnlyOnClick`!

### 5.2. Màn 2 — Chi tiết Công thức (`feature/recipe/detail/RecipeDetailScreen.kt` + `RecipeDetailViewModel.kt`)
1. **Architecture:**
   - Typed route `@Serializable data class RecipeDetailDestination(val recipeId: String)` trong `AppDestinations.kt`.
   - Đăng ký trên `rootNavController` của `MainScaffold` (slot `recipeDetailScreen`) và mở bằng callback `onOpenRecipe: (String) -> Unit` truyền vào `recipesHome` & `recipesGraph` (cả `RecipeScreen` và `CategoryRecipesScreen` đều mở được Chi tiết món!).
   - `RecipeDetailUiState` immutable (`Loading`, `Content(recipe, isFavorite, isFavoriteUpdating, checkedIngredientIds, completedStepIndices)`, `Error(message)`).
2. **Bố cục cuộn dọc trên nền Pastel Gradient (`DetailBgTop` → `DetailBgBottom`):**
   - **Top Bar cố định trên cùng (`statusBarsPadding()`):**
     - Trái: Nút quay lại `ic_recipe_back` (`48.dp` touch target, `testTag("recipeDetailBack")`).
     - Giữa: Tên món mờ dần hiện ra (`AnimatedVisibility`) khi người dùng cuộn qua tiêu đề lớn.
     - Phải: Nút yêu thích `ic_recipe_heart_outline` / `ic_recipe_heart_filled` (`48.dp` touch target, `testTag("recipeDetailFavorite")`, spring bounce khi nhấn).
   - **Hero Ảnh tròn trung tâm:**
     - `252.dp` `CircleShape`, viền `2.5.dp` `#191C1A`, đổ bóng mềm `14.dp`, `AsyncImage(model = recipe.imageUrl, contentScale = ContentScale.Crop)`.
     - Nếu `recipe.videoUrl != null`: nút pill nổi `"Xem video"` (`#191C1A` nền, `#D5F56C` icon `ic_recipe_play`, chữ `#FFFFFF`) ở góc dưới phải của vòng tròn ảnh; chạm mở URL YouTube an toàn qua `LocalUriHandler`.
   - **Tiêu đề & Mô tả (`padding(horizontal = 20.dp)`):**
     - Nhãn phụ gọn `Row`: pill danh mục (`recipe.category`) + pill phương pháp nấu (`recipe.cookingMethod`) nền `#B8FFFFFF`.
     - Tên món (`Lexend SemiBold 26.sp`, `#191C1A`).
     - Mô tả (`Be Vietnam Pro 14.5.sp`, `#2E3532`).
   - **Bảng 3 Cột viền mảnh đặc trưng Dribbble:**
     - `Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).border(1.2.dp, DetailTableBorder).background(DetailTableFill))`
     - 3 cột `weight(1f)` cách nhau bằng `VerticalDivider(thickness = 1.2.dp, color = DetailTableBorder)`, mỗi cột `padding(horizontal = 12.dp, vertical = 10.dp)`:
       - Cột 1: `"khẩu phần"` / `"${recipe.servings} người"` (hoặc `"—"` nếu 0)
       - Cột 2: `"thời gian"` / `"${recipe.cookingTimeMinutes} phút"` (hoặc `"—"` nếu 0)
       - Cột 3: `"độ khó"` / `recipe.difficulty ?: "—"`
   - **Mục 1 — `Nguyên liệu:` (`recipe.ingredientItems`):**
     - Header có `ic_recipe_ingredients` + tiêu đề `"Nguyên liệu:"` + đếm `"${checked}/${total}"`.
     - Card `RoundedCornerShape(20.dp)` nền `DetailCardSurface` chứa danh sách từng nguyên liệu; chạm từng dòng để tick chuẩn bị (checkbox tròn chuyển sang `#05A946` + `ic_recipe_check`, tên gạch ngang mờ nhẹ; cột phải hiển thị định lượng ghép `"${quantityText} ${unitText}"` hoặc `"Vừa đủ"` nếu `isEstimate`/trống).
   - **Mục 2 — `Sơ chế:` (`recipe.preparation` — hiển thị nếu không rỗng):**
     - Header có `ic_recipe_prep` + `"Sơ chế:"`, thân là card frosted `RoundedCornerShape(18.dp)` nền `DetailCardSurface`.
   - **Mục 3 — `Hướng dẫn:` (`recipe.instructions` — chuẩn 100% mẫu Dribbble!):**
     - Tiêu đề `"Hướng dẫn:"` (`Lexend SemiBold 20.sp`).
     - Danh sách các bước (`spacedBy(14.dp)`): mỗi dòng gồm vòng tròn số `28.dp` (`#191C1A` chữ trắng `1`, `2`, `3`, `4`... — chạm đổi sang `#05A946` kèm `ic_recipe_check` để theo dõi lúc đứng bếp!) + nội dung bước bên phải (`Be Vietnam Pro 14.5.sp`, `lineHeight = 22.sp`).
   - **Mục 4 — `Cách dùng:` (`recipe.servingText` — hiển thị nếu không rỗng):**
     - Card điểm nhấn Mint nhạt (`DetailServingCardBg`, viền `DetailServingCardBorder`, bo `20.dp`) kèm `ic_recipe_utensils` + tiêu đề `"Thưởng thức"` + nội dung.
   - Cuối danh sách có `Spacer(Modifier.navigationBarsPadding().height(24.dp))`.

---

## 6. Ràng buộc Bảo toàn Test & Hợp đồng Hiện có (Bắt buộc)

1. **`RecipeScreenTest.kt` (phải tiếp tục pass 100%):**
   - Giữ nguyên signature gốc của `RecipeScreen(...)` bằng cách thêm các tham số mới ở cuối với **giá trị mặc định** (`categories: List<RecipeCategory> = emptyList()`, `selectedCategory: String? = null`, `totalCount: Int = ...`, `onCategorySelected: (String?) -> Unit = {}`, `onRecipeClick: (String) -> Unit = {}`).
   - Vì bộ lọc `method` nằm trong `ModalBottomSheet` (chỉ mở khi nhấn nút `[≡]`), trên màn danh sách mặc định mỗi từ phương pháp nấu (vd: `"Nướng"`) chỉ xuất hiện **đúng 1 lần** trên thẻ món → `onAllNodesWithText("Nướng").assertCountEquals(1)` luôn PASS ổn định!
   - Giữ nguyên chuỗi `R.string.recipe_empty_query` (`"Không tìm thấy công thức cho \"%1$s\"."`) và `R.string.recipe_retry_more` (`"Thử tải thêm"`).
2. **`RecipeCategoriesScreenTest.kt` & `AppNavigationTest.kt` (phải tiếp tục pass 100%):**
   - Giữ nguyên `RecipeCategoriesScreen` & `CategoryRecipesScreen` (có thể cho `CategoryRecipesScreen` nhận thêm optional `onRecipeClick: (String) -> Unit = {}` để chạm món mở Chi tiết).
   - `MainScaffold` giữ nguyên 5 tab `FridgeWiseBottomBar`, `testTag("fwFridges")`, `testTag("fwSignOut")`, và thêm optional `recipeDetailScreen: (@Composable (recipeId: String, onBack: () -> Unit) -> Unit)? = null`.
3. **Bổ sung Unit Test & UI Test mới:**
   - Unit test cho `RecipeViewModel` (chọn category, đổi method, xóa bộ lọc, cập nhật `totalCount`).
   - Unit test cho `RecipeDetailViewModel` (load chi tiết thành công, lỗi mạng + retry, toggle favorite optimistic + rollback khi lỗi, tick nguyên liệu & hoàn thành bước nấu).
   - Compose UI test cho `RecipeDetailScreen` (hiển thị tên món, bảng 3 cột, nguyên liệu, sơ chế, hướng dẫn đánh số, toggle tim, nút quay lại) và mở rộng `RecipeScreenTest` (thanh danh mục, nút toggle Grid/List, filter sheet).

---

## 7. Checklist Nghiệm thu Thị giác & ADB cho Worker 2

Worker 2 cài `app-debug.apk` lên máy thật và đối chiếu trực tiếp với 3 ảnh trong `docs/references/`:
1. **Thanh danh mục 3D (`recipes_category_bar_reference.png`):**
   - Toàn bộ icon 3D tách nền sắc nét, không vỡ hình, không nền vuông trắng thừa, không bị cắt chữ tiếng Việt.
   - Mục đang chọn có vòng tròn charcoal đậm + cặp sao 4 cánh `ic_recipe_sparkle` góc trên phải + phóng nhẹ mượt mà khi chuyển qua lại giữa `Tất cả`, `Thịt gà`, `Thịt heo`, `Cá`, `Mực/Bạch tuộc`...
2. **Màn Danh sách (`recipes_list_reference.png`):**
   - Nền gradient Lime→Mint mượt nối liền với TopAppBar.
   - Dòng đếm số món cập nhật đúng số lượng thật từ Supabase khi đổi danh mục / tìm kiếm / lọc cách nấu.
   - Thẻ món kem sáng bo `26.dp`, ảnh món tròn viền trắng đặt trên nền pastel (Lavender / Peach / Sky / Mint), badge cách nấu góc trên phải rõ ràng, 3 pill pastel (Khẩu phần / Thời gian / Độ khó) không xuống dòng vỡ layout.
   - Nút đổi Grid 2 cột hoạt động mượt; nút Lọc mở BottomSheet 11 phương pháp nấu thật từ DB, lọc ra đúng món.
3. **Màn Chi tiết (`recipe_detail_reference.png`):**
   - Toàn màn hình nền pastel lavender-blush (không dính TopBar/BottomBar ngoài).
   - Ảnh món tròn lớn sắc nét ở trung tâm + nút `"Xem video"` (với món có YouTube video).
   - Bảng 3 cột viền mảnh `#191C1A` hiển thị đúng `khẩu phần | thời gian | độ khó` thật từ DB.
   - Nguyên liệu tick được, Sơ chế đọc thoáng, Hướng dẫn có vòng tròn số đen `1, 2, 3...` và chạm đánh dấu xong đổi xanh Emerald mượt.
   - Nút Tim lưu/bỏ lưu vào bảng `public.favorites` thật (thoát ra vào lại vẫn giữ trạng thái tim!).
4. **Kiểm tra Light-Only & Font Scale:**
   - Bật Dark Mode hệ thống trên Android → 2 màn hình vẫn **100% sáng chuẩn**, không tự đảo màu chữ/nền.
   - Kiểm tra cuộn dài không giật khung hình, không tràn chữ ở `fontScale = 1.15f–1.3f`.


---

## 8. Bổ sung Nâng cấp UX & Motion Polish (TopBar theo Tab, Toggle Search/Danh mục & Scroll Ẩn Header)

> **Cập nhật theo đánh giá thực tế trên máy thật:** Giảm mật độ thanh cố định phía trên màn `Công thức`, tách rõ nút hành động theo từng tab, xử lý triệt để lỗi thẻ bị cắt ngang khi cuộn, và nâng cấp hệ thống chuyển động 2026 mượt mà.

### 8.1. Phân tách hành động TopAppBar trong `MainScaffold.kt`
- **Chỉ riêng Tab `Tủ lạnh` (`TopLevelDestination.INVENTORY`):**
  - Trái (`navigationIcon`): Pill `Quản lý tủ` (`testTag("fwFridges")`).
  - Phải (`actions`): Nút `Đăng xuất` (`testTag("fwSignOut")`).
- **Riêng Màn chính Tab `Công thức` (`TopLevelDestination.RECIPES` && `RecipesHomeDestination`):**
  - **Không** hiển thị `Quản lý tủ` và `Đăng xuất`.
  - Trái (`navigationIcon`): Nút tròn kính mờ `40.dp` (`48.dp` touch target, `testTag("recipeTopSearchBtn")`) dùng [`ic_recipe_search.xml`](../../app/src/main/res/drawable/ic_recipe_search.xml) ↔ [`ic_recipe_close.xml`](../../app/src/main/res/drawable/ic_recipe_close.xml) để bật/tắt **Thanh tìm kiếm**.
  - Phải (`actions`): Nút tròn kính mờ `40.dp` (`48.dp` touch target, `testTag("recipeTopCategoriesBtn")`) dùng [`ic_recipe_categories_list.xml`](../../app/src/main/res/drawable/ic_recipe_categories_list.xml) ↔ [`ic_recipe_close.xml`](../../app/src/main/res/drawable/ic_recipe_close.xml) để bật/tắt **Thanh Danh mục món ăn 3D**. Có chấm xanh Emerald (`#05A946`) khi đang lọc 1 danh mục mà thanh đang đóng.
- **Các tab còn lại (`FAVORITES`, `SCAN`, `REPORT` & màn con của `RECIPES`):** Chỉ hiển thị `FridgeWiseWordmark` ở giữa.

### 8.2. Ẩn/Hiện Search & Danh mục theo yêu cầu + Scroll ẩn toàn bộ Header (Hết cắt ngang thẻ)
- Mặc định khi vào màn `Công thức`: `isSearchVisible = false`, `isCategoriesVisible = false` (tối đa không gian hiển thị món ăn).
- Nhấn nút **Tìm kiếm** → `AnimatedVisibility` (spring `expandVertically + fadeIn + slideInVertically`) mở thanh tìm kiếm pill và tự động `requestFocus()` bàn phím; cuộn list về đầu nếu đang cuộn sâu.
- Nhấn nút **Danh sách** → `AnimatedVisibility` (spring `expandVertically + fadeIn`) mở thanh danh mục 3D (`RecipeCategoryBar`) có hiệu ứng scale + sparkle; cuộn list về đầu để người dùng thấy ngay.
- **Triệt tiêu 100% lỗi cắt ngang thẻ khi cuộn:**
  - `MainScaffold` gắn `TopAppBarDefaults.enterAlwaysScrollBehavior()` khi đang ở `RecipesHomeDestination` (`Modifier.nestedScroll(scrollBehavior.nestedScrollConnection)` trên `Scaffold`) để **TopAppBar tự trượt ẩn lên trên theo ngón tay khi cuộn xuống** và trượt hiện lại mượt khi vuốt nhẹ lên.
  - Trong `RecipeScreen`, **đưa toàn bộ khối header** (`AnimatedVisibility` của Danh mục, Search, `RecipeToolbarRow` `"218 món ăn"`, và hàng chip lọc đang bật) **vào bên trong chính `LazyColumn` làm các `item` đầu danh sách** thay vì ghim cứng bên ngoài `LazyColumn`. Khi cuộn xuống, mọi thành phần trên đều cuộn trôi mượt cùng danh sách, **không bao giờ cắt ngang đỉnh thẻ món ăn**, kết hợp dải fade mềm `10.dp` ở mép trên cùng dưới thanh trạng thái.

### 8.3. Bộ Chuyển động Modern 2026 (60/120fps)
- `Modifier.pressScaleAnimation()` (spring bounce nhẹ `0.94f` cho nút / `0.975f` cho thẻ món) trên toàn bộ nút TopBar, nút toggle Grid/List, nút Filter, chip lọc và thẻ món.
- `AnimatedContent` đổi icon kèm xoay mượt (`90°`) + `animateColorAsState` chuyển nền nút kính mờ ↔ `#191C1A` khi bật Search / Danh mục / Grid↔List.
- `AnimatedContent` chuyển số đếm `"218 món ăn"` ↔ `"26 món Thịt gà"` kiểu trượt dọc nhẹ + fade.
- `LazyItemScope.animateItem()` cho danh sách món khi đổi bộ lọc / chuyển chế độ List ↔ Grid, cùng spring pop + twist cho `ic_recipe_sparkle.xml` khi đổi danh mục 3D.
