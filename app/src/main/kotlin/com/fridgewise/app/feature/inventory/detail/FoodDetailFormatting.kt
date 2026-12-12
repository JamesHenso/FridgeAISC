package com.fridgewise.app.feature.inventory.detail

import com.fridgewise.app.feature.inventory.domain.DiscardReason
import com.fridgewise.app.feature.inventory.domain.ExpirySource
import com.fridgewise.app.feature.inventory.domain.ExpiryStatus
import com.fridgewise.app.feature.inventory.domain.FoodLot
import com.fridgewise.app.feature.inventory.domain.FoodStatus
import com.fridgewise.app.feature.inventory.domain.StockEvent
import com.fridgewise.app.feature.inventory.domain.StockEventType
import com.fridgewise.app.feature.inventory.domain.toPlainQuantity
import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Stand-in "photo" for a lot: picked from its name or category, falling back to a default emoji. */
internal fun FoodLot.emoji(): String {
    val text = (name + " " + category).lowercase()
    return FOOD_EMOJI.firstOrNull { (keys, _) -> keys.any { it in text } }?.second ?: "🥗"
}

private val FOOD_EMOJI =
    listOf(
        listOf("gạo", "cơm", "ngũ cốc", "bột") to "🍚",
        listOf("sữa chua") to "🥣",
        listOf("sữa", "phô mai", "bơ") to "🥛",
        listOf("trứng") to "🥚",
        listOf("bò", "heo", "lợn", "thịt") to "🥩",
        listOf("gà", "vịt") to "🍗",
        listOf("cá", "tôm", "mực", "hải sản", "cua") to "🐟",
        listOf("rau", "cải", "xà lách", "chân vịt") to "🥬",
        listOf("cà rốt", "củ") to "🥕",
        listOf("cà chua") to "🍅",
        listOf("táo", "chuối", "cam", "trái cây", "quả") to "🍎",
        listOf("nấm") to "🍄",
        listOf("bún", "mì", "phở", "miến") to "🍜",
        listOf("bánh") to "🍞",
        listOf("muối", "đường", "gia vị", "nước mắm", "mắm", "dầu", "tiêu") to "🧂",
    )

internal fun LocalDate.dayMonth(): String = format(DateTimeFormatter.ofPattern("dd/MM"))

internal fun ExpirySource.label(): String =
    when (this) {
        ExpirySource.LABEL -> "Từ nhãn"
        ExpirySource.USER_INPUT -> "Tự nhập"
        ExpirySource.ESTIMATED -> "Ước tính"
        ExpirySource.NONE -> "Không rõ nguồn"
    }

internal fun ExpiryStatus.label(): String =
    when (this) {
        ExpiryStatus.NoDate -> "Chưa có HSD"
        is ExpiryStatus.Expired -> "Hết hạn"
        ExpiryStatus.UseToday -> "Dùng hôm nay"
        is ExpiryStatus.ExpiringSoon -> "Còn $daysLeft ngày"
        is ExpiryStatus.Fresh -> "Còn $daysLeft ngày"
    }

internal fun DiscardReason.emoji(): String =
    when (this) {
        DiscardReason.SPOILED -> "🦠"
        DiscardReason.EXPIRED -> "⏰"
        DiscardReason.UNUSED -> "🙅"
        DiscardReason.OTHER -> "✏️"
    }

internal fun DiscardReason.label(): String =
    when (this) {
        DiscardReason.SPOILED -> "Hỏng/mốc"
        DiscardReason.EXPIRED -> "Hết hạn"
        DiscardReason.UNUSED -> "Không dùng nữa"
        DiscardReason.OTHER -> "Khác"
    }

/** Decodes the `"<CODE>"` / `"OTHER: <note>"` reason written by D5. */
internal fun String.discardReasonLabel(): String? {
    val raw = trim()
    if (raw.isEmpty() || raw == "RECOUNT") return null
    val otherPrefix = "${DiscardReason.OTHER.code}:"
    if (raw.startsWith(otherPrefix)) return raw.removePrefix(otherPrefix).trim().ifEmpty { null }
    return DiscardReason.entries.firstOrNull { it.code == raw }?.label() ?: raw
}

internal fun StockEvent.description(): String {
    val amount = "${deltaQty.abs().quantityText()} $unit"
    return when (type) {
        StockEventType.PURCHASE -> "Nhập $amount"
        StockEventType.CONSUME -> "Đã dùng $amount"
        StockEventType.DISCARD -> listOfNotNull("Bỏ đi $amount", reason?.discardReasonLabel()).joinToString(" · ")
        StockEventType.ADJUSTMENT_IN -> "Sửa số lượng +$amount"
        StockEventType.ADJUSTMENT_OUT -> "Sửa số lượng −$amount"
    }
}

internal fun BigDecimal.quantityText(): String = toPlainQuantity()

internal fun Long.vnd(): String {
    val symbols = DecimalFormatSymbols(Locale.ROOT).apply { groupingSeparator = '.' }
    return DecimalFormat("#,###", symbols).format(this) + " ₫"
}

private val zone: ZoneId get() = ZoneId.systemDefault()
private val dayMonthYear = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val dateTime = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")

internal fun LocalDate.dayMonthYear(): String = format(dayMonthYear)

internal fun Instant.dateText(): String = atZone(zone).toLocalDate().format(dayMonthYear)

internal fun Instant.dateTimeText(): String = atZone(zone).format(dateTime)

/** Title and lines of the quantity card (F23-C): summed from the loaded ledger, not `initial − qty`. */
internal data class LotSummary(
    val title: String,
    val lines: List<String>,
)

internal fun lotSummary(
    food: FoodLot,
    events: List<StockEvent>,
): LotSummary {
    fun total(type: StockEventType): BigDecimal =
        events.filter { it.type == type }.fold(BigDecimal.ZERO) { sum, event -> sum + event.deltaQty.abs() }

    val unit = food.unit
    val consumed = total(StockEventType.CONSUME)
    val adjusted = total(StockEventType.ADJUSTMENT_IN) - total(StockEventType.ADJUSTMENT_OUT)
    val adjustText =
        when (adjusted.signum()) {
            0 -> null
            1 -> "Sửa số lượng +${adjusted.quantityText()} $unit"
            else -> "Sửa số lượng −${adjusted.abs().quantityText()} $unit"
        }
    val usedText = "Đã dùng ${consumed.quantityText()} $unit"
    return when (food.status) {
        FoodStatus.ACTIVE -> {
            val since = food.purchasedAt?.let { " từ ${it.dateText().take(5)}" }.orEmpty()
            LotSummary(
                title = "Còn ${food.qty.quantityText()} $unit",
                lines =
                    listOfNotNull(
                        listOfNotNull(usedText + since, adjustText).joinToString(" · "),
                        food.remainingValueVnd?.let { "Còn lại ${it.vnd()} giá trị" },
                    ),
            )
        }

        FoodStatus.DISCARDED -> {
            val discard = events.firstOrNull { it.type == StockEventType.DISCARD }
            val usage =
                listOfNotNull(
                    usedText.takeIf { consumed.signum() > 0 },
                    adjustText,
                ).joinToString(" · ").ifEmpty { null }
            val whenWhy =
                discard?.let {
                    listOfNotNull(
                        "Bỏ đi lúc ${it.createdAt.dateTimeText().dropLast(5)}",
                        it.reason?.discardReasonLabel(),
                    ).joinToString(" · ")
                }
            LotSummary(
                title = discard?.let { "Đã bỏ đi ${it.deltaQty.abs().quantityText()} $unit" } ?: "Đã bỏ đi",
                lines = listOfNotNull(usage, whenWhy),
            )
        }

        FoodStatus.CONSUMED -> {
            LotSummary("Đã dùng hết", listOf(listOfNotNull(usedText, adjustText).joinToString(" · ")))
        }
    }
}
