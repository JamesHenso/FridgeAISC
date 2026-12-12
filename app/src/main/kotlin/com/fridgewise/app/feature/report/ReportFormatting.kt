package com.fridgewise.app.feature.report

import com.fridgewise.app.feature.inventory.domain.DiscardReason
import com.fridgewise.app.feature.report.domain.ReportBucketUnit
import com.fridgewise.app.feature.report.domain.ReportTimeBucket
import com.fridgewise.app.feature.report.domain.WasteSource
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val vndSymbols = DecimalFormatSymbols(Locale.ROOT).apply { groupingSeparator = '.' }

internal fun formatVnd(amount: Long): String {
    val safe = amount.coerceAtLeast(0L)
    return DecimalFormat("#,###", vndSymbols).format(safe) + " đ"
}

internal fun formatVndCompact(amount: Long): String {
    val safe = amount.coerceAtLeast(0L)
    return when {
        safe >= 1_000_000L -> {
            val millions = safe / 1_000_000.0
            if (safe % 1_000_000L == 0L) {
                "${safe / 1_000_000L}tr"
            } else {
                String.format(Locale.ROOT, "%.1ftr", millions).replace('.', ',')
            }
        }

        safe >= 1_000L -> {
            "${(safe / 1_000.0).roundToInt()}k"
        }

        else -> {
            "$safe đ"
        }
    }
}

internal fun formatSharePercent(sharePercent: Double): String {
    val clamped = sharePercent.coerceIn(0.0, 100.0)
    val rounded = (clamped * 10.0).roundToInt() / 10.0
    return if (abs(rounded - rounded.toInt()) < 0.05) {
        "${rounded.toInt()}%"
    } else {
        String.format(Locale.ROOT, "%.1f%%", rounded).replace('.', ',')
    }
}

internal fun decodeWasteReason(
    source: WasteSource,
    reasonCode: String?,
): String {
    if (source == WasteSource.ACTIVE_EXPIRED) {
        return "Đang quá hạn trong tủ"
    }
    val raw = reasonCode?.trim().orEmpty()
    if (raw.isEmpty() || raw == "RECOUNT") return "Đã bỏ đi"
    val otherPrefix = "${DiscardReason.OTHER.code}:"
    if (raw.startsWith(otherPrefix)) {
        return raw.removePrefix(otherPrefix).trim().ifEmpty { "Khác" }
    }
    return when (DiscardReason.entries.firstOrNull { it.code == raw }) {
        DiscardReason.EXPIRED -> "Hết hạn"
        DiscardReason.SPOILED -> "Hỏng/mốc"
        DiscardReason.UNUSED -> "Không dùng nữa"
        DiscardReason.OTHER -> "Khác"
        null -> raw
    }
}

internal fun formatBucketDetailTitle(
    bucket: ReportTimeBucket,
    unit: ReportBucketUnit,
): String =
    when (unit) {
        ReportBucketUnit.MONTH -> {
            val parts = bucket.bucketKey.split("-")
            if (parts.size == 2) {
                val month = parts[1].toIntOrNull()
                val year = parts[0]
                if (month != null) "Tháng $month/$year" else bucket.label
            } else {
                bucket.label
            }
        }

        ReportBucketUnit.WEEK -> {
            "Tuần ${bucket.label}"
        }

        ReportBucketUnit.DAY -> {
            "Ngày ${bucket.label}"
        }
    }
