package com.discount.coupon.util

import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.ManualSaving
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

enum class ChartGranularity(val label: String) {
    DAY("每天"),
    MONTH("每月"),
    YEAR("每年"),
}

enum class SavingKind {
    COUPON,
    MANUAL,
}

data class SavingEntry(
    val time: Long,
    val amount: Double,
    val title: String,
    val subtitle: String,
    val kind: SavingKind,
)

data class SavingPoint(
    val key: String,
    val label: String,
    val fullLabel: String,
    val amount: Double,
    val entries: List<SavingEntry>,
    val startDate: LocalDate? = null,
    val endDate: LocalDate? = null,
)

/**
 * Builds saving entries and the chart series. Expired coupons are deliberately
 * excluded: they never count toward money saved.
 *
 * - [daySeries] builds one point per calendar day for an inclusive range.
 * - [bucketedSeries] groups consecutive days ending today into fixed-size
 *   buckets (7 days for 每月, 15 days for 每年); the newest bucket ends today
 *   and the oldest bucket may be shorter.
 */
object SavingStats {

    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun entries(coupons: List<Coupon>, manualSavings: List<ManualSaving>): List<SavingEntry> {
        val couponEntries = coupons
            .filter { it.statusEnum == CouponStatus.USED }
            .map { coupon ->
                val title = listOf(coupon.platform.trim(), coupon.title.trim())
                    .filter { it.isNotEmpty() }
                    .joinToString(" · ")
                    .ifBlank { "优惠券" }
                SavingEntry(
                    time = coupon.usedAt ?: coupon.updatedAt,
                    amount = coupon.amount,
                    title = title,
                    subtitle = coupon.note.ifBlank { "已使用优惠券" },
                    kind = SavingKind.COUPON,
                )
            }
        val manualEntries = manualSavings.map { item ->
            SavingEntry(
                time = item.createdAt,
                amount = item.amount,
                title = if (item.note.isBlank()) "手动补录" else "手动补录 · ${item.note.trim()}",
                subtitle = DateUtils.formatDateTime(item.createdAt),
                kind = SavingKind.MANUAL,
            )
        }
        return (couponEntries + manualEntries).sortedByDescending { it.time }
    }

    private fun localDates(entries: List<SavingEntry>, zone: ZoneId): Map<SavingEntry, LocalDate> =
        entries.associateWith { Instant.ofEpochMilli(it.time).atZone(zone).toLocalDate() }

    private fun point(
        start: LocalDate,
        end: LocalDate,
        bucket: List<SavingEntry>,
    ): SavingPoint {
        val sorted = bucket.sortedByDescending { it.time }
        val fullLabel = if (start == end) {
            "${start.year}年${start.monthValue}月${start.dayOfMonth}日"
        } else {
            "${start.year}年${start.monthValue}月${start.dayOfMonth}日 - " +
                "${end.year}年${end.monthValue}月${end.dayOfMonth}日"
        }
        return SavingPoint(
            key = start.toString(),
            label = "${start.monthValue}/${start.dayOfMonth}",
            fullLabel = fullLabel,
            amount = round2(sorted.sumOf { it.amount }),
            entries = sorted,
            startDate = start,
            endDate = end,
        )
    }

    /** One point per calendar day in the inclusive range [start, end]. */
    fun daySeries(
        entries: List<SavingEntry>,
        start: LocalDate,
        end: LocalDate,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<SavingPoint> {
        if (end.isBefore(start)) return emptyList()
        val buckets = entries.groupBy { localDates(listOf(it), zone).getValue(it) }
        return generateSequence(start) { it.plusDays(1) }
            .takeWhile { !it.isAfter(end) }
            .map { date ->
                point(
                    start = date,
                    end = date,
                    bucket = buckets[date].orEmpty(),
                )
            }
            .toList()
    }

    /**
     * Fixed-size buckets from the earliest saving (or today when there is none)
     * up to today, aligned so the newest bucket ends on [today]. The oldest
     * bucket may be shorter than [bucketDays].
     */
    fun bucketedSeries(
        entries: List<SavingEntry>,
        bucketDays: Int,
        today: LocalDate = LocalDate.now(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<SavingPoint> {
        require(bucketDays > 0) { "bucketDays must be positive" }
        val localDates = localDates(entries, zone)
        val dates = localDates.values
        val earliest = dates.minOrNull() ?: today
        val latest = dates.maxOrNull() ?: today
        val end = maxOf(today, latest)
        if (earliest.isAfter(end)) return emptyList()

        val buckets = entries.groupBy { localDates.getValue(it) }
        val ranges = mutableListOf<Pair<LocalDate, LocalDate>>()
        var bucketEnd = end
        while (!bucketEnd.isBefore(earliest)) {
            var bucketStart = bucketEnd.minusDays((bucketDays - 1).toLong())
            if (bucketStart.isBefore(earliest)) bucketStart = earliest
            ranges += bucketStart to bucketEnd
            bucketEnd = bucketStart.minusDays(1)
        }
        return ranges.asReversed().map { (start, end) ->
            val bucket = mutableListOf<SavingEntry>()
            var date = start
            while (!date.isAfter(end)) {
                buckets[date]?.let { bucket += it }
                date = date.plusDays(1)
            }
            point(start = start, end = end, bucket = bucket)
        }
    }
}
