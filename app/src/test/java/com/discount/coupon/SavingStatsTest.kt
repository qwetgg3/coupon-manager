package com.discount.coupon

import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.ManualSaving
import com.discount.coupon.util.SavingStats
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
    fun sevenDayBucketsAreAlignedToToday() {
        val entries = SavingStats.entries(
            listOf(
                Coupon(
                    platform = "A",
                    title = "券1",
                    amount = 3.0,
                    status = CouponStatus.USED.name,
                    usedAt = millis(LocalDate.of(2024, 1, 1)),
                ),
                Coupon(
                    platform = "A",
                    title = "券2",
                    amount = 2.0,
                    status = CouponStatus.USED.name,
                    usedAt = millis(LocalDate.of(2024, 1, 3)),
                ),
            ),
            listOf(ManualSaving(amount = 4.0, note = "补录", createdAt = millis(LocalDate.of(2024, 1, 20)))),
        )
        val points = SavingStats.bucketedSeries(
            entries = entries,
            bucketDays = 7,
            today = LocalDate.of(2024, 1, 25),
            zone = zone,
        )
        // Buckets: 1/1-1/4, 1/5-1/11, 1/12-1/18, 1/19-1/25.
        assertEquals(4, points.size)
        assertEquals(LocalDate.of(2024, 1, 1), points.first().startDate)
        assertEquals(LocalDate.of(2024, 1, 4), points.first().endDate)
        assertEquals(5.0, points.first().amount, 0.001)
        assertEquals(LocalDate.of(2024, 1, 19), points.last().startDate)
        assertEquals(LocalDate.of(2024, 1, 25), points.last().endDate)
        assertEquals(4.0, points.last().amount, 0.001)
    }

    @Test
    fun fifteenDayBucketsAreAlignedToToday() {
        val entries = SavingStats.entries(
            listOf(
                Coupon(
                    platform = "A",
                    title = "券1",
                    amount = 3.0,
                    status = CouponStatus.USED.name,
                    usedAt = millis(LocalDate.of(2024, 1, 1)),
                ),
                Coupon(
                    platform = "A",
                    title = "券2",
                    amount = 4.0,
                    status = CouponStatus.USED.name,
                    usedAt = millis(LocalDate.of(2024, 1, 20)),
                ),
            ),
            emptyList(),
        )
        val points = SavingStats.bucketedSeries(
            entries = entries,
            bucketDays = 15,
            today = LocalDate.of(2024, 2, 4),
            zone = zone,
        )
        // Buckets: 1/1-1/5 (3), 1/6-1/20 (4), 1/21-2/4 (0).
        assertEquals(3, points.size)
        assertEquals(3.0, points[0].amount, 0.001)
        assertEquals(LocalDate.of(2024, 1, 6), points[1].startDate)
        assertEquals(LocalDate.of(2024, 1, 20), points[1].endDate)
        assertEquals(4.0, points[1].amount, 0.001)
        assertEquals(LocalDate.of(2024, 2, 4), points.last().endDate)
        assertEquals(0.0, points.last().amount, 0.001)
    }
}
