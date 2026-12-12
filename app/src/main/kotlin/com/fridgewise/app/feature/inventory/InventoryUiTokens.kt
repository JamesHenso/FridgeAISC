package com.fridgewise.app.feature.inventory

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.fridgewise.app.feature.inventory.domain.InventoryFilter

@Immutable
data class InventoryStatusCardPalette(
    val bgGradientStart: Color,
    val bgGradientEnd: Color,
    val spotlightCircle: Color,
    val titleColor: Color,
    val valueColor: Color,
    val subtitleColor: Color,
    val ctaBg: Color,
    val ctaFg: Color,
)

@Immutable
data class ExpiryRibbonPalette(
    val bg: Color,
    val fold: Color,
    val fg: Color,
    val cardBorder: Color? = null,
)

/**
 * Light-only color palette for the Inventory tab (`feature/inventory`),
 * aligned with the fresh green curved header, pastel-spotlight status carousel,
 * and mint category tiles of the target design.
 */
object InventoryUiTokens {
    // Curved Header & Search Bar
    val HeaderBgTop = Color(0xFF46A769)
    val HeaderBgBottom = Color(0xFF3E9E63)
    val HeaderWordmarkTint = Color(0xFFFFFFFF)
    val HeaderIconTint = Color(0xFFFFFFFF)
    val NotificationBadge = Color(0xFFEF4444)
    val NotificationBadgeBorder = Color(0xFF3E9E63)

    val SearchSurface = Color(0xFFFFFFFF)
    val SearchBorder = Color(0xFFE1EEE6)
    val SearchPlaceholderInk = Color(0xFF5C7064)
    val SearchIconInk = Color(0xFF5C7064)
    val SearchTextInk = Color(0xFF14241B)

    // Page Canvas, Inks & Categories
    val PageCanvas = Color(0xFFFAFCFA)
    val CardSurface = Color(0xFFFFFFFF)
    val CardBorder = Color(0xFFE4EFE8)
    val CategoryTileBg = Color(0xFFE7F4EC)
    val CategoryTileSelectedBg = Color(0xFFD4ECDD)
    val CategoryTileBorder = Color(0xFFD2E8DA)
    val CategoryTileSelectedBorder = Color(0xFF3E9E63)

    val InkPrimary = Color(0xFF14241B)
    val InkSecondary = Color(0xFF3A4E43)
    val InkMuted = Color(0xFF5A6F63)
    val BrandEmerald = Color(0xFF0E8F4E)
    val EmeraldDeep = Color(0xFF0A6E3D)

    // Expiry Warning Ribbons (Inventory Grid Card)
    val ExpiryRibbonYellow =
        ExpiryRibbonPalette(
            bg = Color(0xFFEAB308),
            fold = Color(0xFFA16207),
            fg = Color(0xFF422006),
        )
    val ExpiryRibbonOrange =
        ExpiryRibbonPalette(
            bg = Color(0xFFEA580C),
            fold = Color(0xFF9A3412),
            fg = Color(0xFFFFFFFF),
        )
    val ExpiryRibbonRedUrgent =
        ExpiryRibbonPalette(
            bg = Color(0xFFDC2626),
            fold = Color(0xFF7F1D1D),
            fg = Color(0xFFFFFFFF),
            cardBorder = Color(0xFFFCA5A5),
        )
    val ExpiryRibbonRedExpired =
        ExpiryRibbonPalette(
            bg = Color(0xFFB91C1C),
            fold = Color(0xFF7F1D1D),
            fg = Color(0xFFFFFFFF),
        )

    // Carousel Pagination Indicator
    val IndicatorActive = Color(0xFF3E9E63)
    val IndicatorInactive = Color(0xFFD4E2D9)

    // Status Card 1: Trong tủ (In stock / STOCK_OK)
    val InStockCard =
        InventoryStatusCardPalette(
            bgGradientStart = Color(0xFF34B881),
            bgGradientEnd = Color(0xFF18A66E),
            spotlightCircle = Color(0xFFFBE78B),
            titleColor = Color(0xFFFFFFFF),
            valueColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFF0FDF6),
            ctaBg = Color(0xFFF9DE70),
            ctaFg = Color(0xFF173B26),
        )

    // Status Card 2: Dùng hôm nay (Use today / USE_TODAY)
    val UseTodayCard =
        InventoryStatusCardPalette(
            bgGradientStart = Color(0xFFD96216),
            bgGradientEnd = Color(0xFFBA470E),
            spotlightCircle = Color(0xFFFFE2C2),
            titleColor = Color(0xFFFFFFFF),
            valueColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFFFF4EA),
            ctaBg = Color(0xFFFFE7B8),
            ctaFg = Color(0xFF4D1F05),
        )

    // Status Card 3: Dùng sớm (Use soon / EXPIRING_SOON)
    val UseSoonCard =
        InventoryStatusCardPalette(
            bgGradientStart = Color(0xFFF5BF45),
            bgGradientEnd = Color(0xFFE39F23),
            spotlightCircle = Color(0xFFFFF4CF),
            titleColor = Color(0xFF4A2B04),
            valueColor = Color(0xFF2E1900),
            subtitleColor = Color(0xFF4F3006),
            ctaBg = Color(0xFFFFF7DF),
            ctaFg = Color(0xFF382002),
        )

    // Status Card 4: Cần dọn (Clean out / EXPIRED)
    val CleanOutCard =
        InventoryStatusCardPalette(
            bgGradientStart = Color(0xFFD95346),
            bgGradientEnd = Color(0xFFBA3B30),
            spotlightCircle = Color(0xFFFFDAD6),
            titleColor = Color(0xFFFFFFFF),
            valueColor = Color(0xFFFFFFFF),
            subtitleColor = Color(0xFFFFF1F0),
            ctaBg = Color(0xFFFFE5E2),
            ctaFg = Color(0xFF5C1712),
        )

    fun statusCardPalette(filter: InventoryFilter): InventoryStatusCardPalette =
        when (filter) {
            InventoryFilter.STOCK_OK -> InStockCard
            InventoryFilter.USE_TODAY -> UseTodayCard
            InventoryFilter.EXPIRING_SOON -> UseSoonCard
            InventoryFilter.EXPIRED -> CleanOutCard
        }
}
