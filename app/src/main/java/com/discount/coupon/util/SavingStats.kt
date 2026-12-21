package com.discount.coupon.util

import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.ManualSaving
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToLong

enum class ChartGranularity(val label: String) {
    WEEK("周"), MONTH("月"), YEAR("年"), ALL("全部")
}

enum class SavingKind { COUPON, MANUAL }

data class SavingEntry(
    val time: Long,
    val amount: Double,
    val title: String,
    val subtitle: String,
    val kind: SavingKind,
    val source: String = "其他",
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

object SavingStats {
    private fun round2(value: Double): Double = (value * 100.0).roundToLong() / 100.0

    fun entries(coupons: List<Coupon>, manualSavings: List<ManualSaving>): List<SavingEntry> {
        val couponEntries = coupons.filter { it.statusEnum == CouponStatus.USED }.map { coupon ->
            val title = listOf(coupon.platform.trim(), coupon.title.trim())
                .filter { it.isNotEmpty() }.joinToString(" · ").ifBlank { "优惠券" }
            SavingEntry(
                time = coupon.usedAt ?: coupon.updatedAt,
                amount = coupon.amount,
                title = title,
                subtitle = coupon.note.ifBlank { "已使用优惠券" },
                kind = SavingKind.COUPON,
                source = coupon.platform.trim().ifBlank { "其他" },
            )
        }
        val manualEntries = manualSavings.map { item ->
            val note = item.note.trim()
            SavingEntry(
                time = item.createdAt,
                amount = item.amount,
                title = if (note.isBlank()) "手动补录" else "手动补录 · $note",
                subtitle = DateUtils.formatDateTime(item.createdAt),
                kind = if (note.startsWith("银行立减金") || note == "支付宝立减金" || note == "微信立减金" || note == "京东立减金") SavingKind.COUPON else SavingKind.MANUAL,
                source = note.ifBlank { "手动补录" },
            )
        }
        return (couponEntries + manualEntries).sortedByDescending { it.time }
    }

    private fun dateOf(entry: SavingEntry, zone: ZoneId) =
        Instant.ofEpochMilli(entry.time).atZone(zone).toLocalDate()

    private fun point(start: LocalDate, end: LocalDate, bucket: List<SavingEntry>, label: String): SavingPoint {
        val sorted = bucket.sortedByDescending { it.time }
        val full = if (start == end) "${start.year}年${start.monthValue}月${start.dayOfMonth}日"
        else "${start.year}年${start.monthValue}月${start.dayOfMonth}日 - ${end.year}年${end.monthValue}月${end.dayOfMonth}日"
        return SavingPoint(start.toString(), label, full, round2(sorted.sumOf { it.amount }), sorted, start, end)
    }

    fun daySeries(entries: List<SavingEntry>, start: LocalDate, end: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<SavingPoint> {
        if (end.isBefore(start)) return emptyList()
        val buckets = entries.groupBy { dateOf(it, zone) }
        return generateSequence(start) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }
            .map { date -> point(date, date, buckets[date].orEmpty(), "${date.monthValue}/${date.dayOfMonth}") }.toList()
    }

    /** One point per calendar month; includes zero-value months to preserve a true time axis. */
    fun monthSeries(entries: List<SavingEntry>, start: YearMonth, end: YearMonth, zone: ZoneId = ZoneId.systemDefault()): List<SavingPoint> {
        if (end.isBefore(start)) return emptyList()
        val buckets = entries.groupBy { YearMonth.from(dateOf(it, zone)) }
        return generateSequence(start) { it.plusMonths(1) }.takeWhile { !it.isAfter(end) }.map { month ->
            val first = month.atDay(1)
            point(first, month.atEndOfMonth(), buckets[month].orEmpty(), "${month.monthValue}月")
        }.toList()
    }

    fun total(entries: List<SavingEntry>): Double = round2(entries.sumOf { it.amount })
    fun couponTotal(entries: List<SavingEntry>): Double = round2(entries.filter { it.kind == SavingKind.COUPON }.sumOf { it.amount })
    fun manualTotal(entries: List<SavingEntry>): Double = round2(entries.filter { it.kind == SavingKind.MANUAL }.sumOf { it.amount })
    fun average(entries: List<SavingEntry>): Double = if (entries.isEmpty()) 0.0 else round2(total(entries) / entries.size)
    fun sourceTotals(entries: List<SavingEntry>): List<Pair<String, Double>> =
        entries.groupBy { it.source.ifBlank { "其他" } }.map { it.key to round2(it.value.sumOf(SavingEntry::amount)) }.sortedByDescending { it.second }
}
