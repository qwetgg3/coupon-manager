package com.discount.coupon

import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.ManualSaving
import com.discount.coupon.util.SavingStats
import com.discount.coupon.util.SavingEntry
import com.discount.coupon.util.SavingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SavingStatsTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    private fun millis(date: LocalDate): Long =
        date.atStartOfDay(zone).toInstant().toEpochMilli()

    @Test
    fun entriesIncludeUsedCouponsAndManualSavingsOnly() {
        val used = Coupon(
            platform = "美团",
            title = "满30减10",
            amount = 10.0,
            status = CouponStatus.USED.name,
            usedAt = millis(LocalDate.of(2024, 1, 10)),
        )
        val expired = Coupon(
            platform = "京东",
            title = "过期券",
            amount = 99.0,
            status = CouponStatus.EXPIRED.name,
            expireAt = millis(LocalDate.of(2024, 1, 15)),
        )
        val manual = ManualSaving(amount = 4.5, note = "抹零", createdAt = millis(LocalDate.of(2024, 2, 2)))

        val entries = SavingStats.entries(listOf(used, expired), listOf(manual))
        assertEquals(2, entries.size)
        assertTrue(entries.none { it.title.contains("过期券") })
        assertEquals(14.5, entries.sumOf { it.amount }, 0.001)
    }

    @Test
    fun daySeriesCoversInclusiveRangeWithOnePointPerDay() {
        val entries = SavingStats.entries(
            listOf(
                Coupon(
                    platform = "A",
                    title = "券",
                    amount = 3.0,
                    status = CouponStatus.USED.name,
                    usedAt = millis(LocalDate.of(2024, 1, 1)),
                )
            ),
            listOf(ManualSaving(amount = 2.0, note = "补录", createdAt = millis(LocalDate.of(2024, 1, 3)))),
        )

        val series = SavingStats.daySeries(
            entries = entries,
            start = LocalDate.of(2024, 1, 1),
            end = LocalDate.of(2024, 1, 5),
            zone = zone,
        )
        assertEquals(5, series.size)
        assertEquals("2024-01-01", series.first().key)
        assertEquals("2024-01-05", series.last().key)
        assertEquals(3.0, series.first().amount, 0.001)
        assertEquals(2.0, series.first { it.key == "2024-01-03" }.amount, 0.001)
        assertEquals(0.0, series.first { it.key == "2024-01-02" }.amount, 0.001)
    }

    @Test
    fun monthSeriesCoversInclusiveMonthsAndKeepsEmptyMonths() {
        val entries = listOf(
            SavingEntry(
                time = millis(LocalDate.of(2024, 1, 1)),
                amount = 3.0,
                title = "一月记录",
                subtitle = "",
                kind = SavingKind.COUPON,
                source = "A",
            ),
            SavingEntry(
                time = millis(LocalDate.of(2024, 3, 20)),
                amount = 4.0,
                title = "三月优惠券",
                subtitle = "",
                kind = SavingKind.COUPON,
                source = "A",
            ),
            SavingEntry(
                time = millis(LocalDate.of(2024, 3, 5)),
                amount = 2.5,
                title = "三月补录",
                subtitle = "",
                kind = SavingKind.MANUAL,
                source = "补录",
            ),
        )

        val series = SavingStats.monthSeries(
            entries = entries,
            start = java.time.YearMonth.of(2024, 1),
            end = java.time.YearMonth.of(2024, 3),
            zone = zone,
        )

        assertEquals(3, series.size)
        assertEquals(7.0, series.first().amount, 0.001)
        assertEquals(0.0, series[1].amount, 0.001)
        assertEquals(6.5, series.last().amount, 0.001)
        assertEquals(LocalDate.of(2024, 3, 1), series.last().startDate)
        assertEquals(LocalDate.of(2024, 3, 31), series.last().endDate)
    }

    @Test
    fun invalidDateRangesReturnEmptySeries() {
        assertTrue(
            SavingStats.daySeries(
                entries = emptyList(),
                start = LocalDate.of(2024, 2, 2),
                end = LocalDate.of(2024, 2, 1),
                zone = zone,
            ).isEmpty()
        )
        assertTrue(
            SavingStats.monthSeries(
                entries = emptyList(),
                start = java.time.YearMonth.of(2024, 3),
                end = java.time.YearMonth.of(2024, 2),
                zone = zone,
            ).isEmpty()
        )
    }

    @Test
    fun totalsAreRoundedAndGroupedBySource() {
        val entries = SavingStats.entries(
            emptyList(),
            listOf(
                ManualSaving(amount = 1.234, note = "补录", createdAt = millis(LocalDate.of(2024, 1, 1))),
                ManualSaving(amount = 2.345, note = "补录", createdAt = millis(LocalDate.of(2024, 1, 2))),
            ),
        )
        assertEquals(3.58, SavingStats.total(entries), 0.001)
        assertEquals(3.58, SavingStats.manualTotal(entries), 0.001)
        assertEquals(0.0, SavingStats.couponTotal(entries), 0.001)
        assertEquals("补录", SavingStats.sourceTotals(entries).first().first)
    }
}
