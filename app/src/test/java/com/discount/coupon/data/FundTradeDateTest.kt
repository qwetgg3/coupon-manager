package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FundTradeDateTest {

    @Test
    fun before1500UsesSameCalendarDay() {
        assertEquals("2026-12-21", FundTradeDate.effectiveNavDate("2026-12-21 14:59"))
    }

    @Test
    fun exactly1500UsesNextCalendarDay() {
        assertEquals("2026-12-22", FundTradeDate.effectiveNavDate("2026-12-21 15:00"))
    }

    @Test
    fun after1500UsesNextCalendarDay() {
        assertEquals("2026-12-22", FundTradeDate.effectiveNavDate("2026-12-21 15:01"))
    }

    @Test
    fun cutoffUsesChinaTimeRegardlessOfDeviceTimezone() {
        assertEquals("2026-12-22", FundTradeDate.effectiveNavDate("2026-12-21 15:00"))
    }

    @Test
    fun findsExactPublishedNavDate() {
        val rows = listOf(
            FundNav("020602", "2026-12-22", 1.20, null, null),
            FundNav("020602", "2026-12-21", 1.10, null, null)
        )
        assertEquals(
            "2026-12-21",
            FundTradeDate.firstPublishedNavOnOrAfter(rows, "2026-12-21", "2026-12-22")?.navDate
        )
    }

    @Test
    fun missingPastNavDateIsTreatedAsNonTradingDayAndUsesFirstLaterPublishedNav() {
        val rows = listOf(
            FundNav("020602", "2026-10-08", 1.20, null, null),
            FundNav("020602", "2026-10-09", 1.21, null, null)
        )
        assertEquals(
            "2026-10-08",
            FundTradeDate.firstPublishedNavOnOrAfter(rows, "2026-10-06", "2026-10-09")?.navDate
        )
    }

    @Test
    fun sameDayWithoutPublishedNavDoesNotUseFutureDate() {
        val rows = listOf(
            FundNav("020602", "2026-12-22", 1.20, null, null)
        )
        assertEquals(
            null,
            FundTradeDate.firstPublishedNavOnOrAfter(rows, "2026-12-21", "2026-12-21")
        )
    }

    @Test
    fun futureEffectiveDateRemainsPending() {
        val rows = listOf(
            FundNav("020602", "2026-12-22", 1.20, null, null)
        )
        assertEquals(
            null,
            FundTradeDate.firstPublishedNavOnOrAfter(rows, "2026-12-22", "2026-12-21")
        )
    }

    @Test
    fun findsNextPublishedDateForShareEffectiveness() {
        val rows = listOf(
            FundNav("020602", "2026-12-21", 1.20, null, null),
            FundNav("020602", "2026-12-23", 1.22, null, null)
        )
        assertEquals(
            "2026-12-23",
            FundTradeDate.firstPublishedNavAfter(rows, "2026-12-21", "2026-12-23")?.navDate
        )
        assertEquals(
            null,
            FundTradeDate.firstPublishedNavAfter(rows, "2026-12-21", "2026-12-21")
        )
    }

    @Test
    fun nextPublishedNavWaitsUntilDateAfterPricingDate() {
        val sameDayOnly = listOf(
            FundNav("020602", "2026-12-18", 1.25, null, null)
        )
        assertEquals(null, FundTradeDate.firstPublishedNavAfter(sameDayOnly, "2026-12-18", "2026-12-18"))

        val nextDay = sameDayOnly + FundNav("020602", "2026-12-21", 1.30, null, null)
        assertEquals(
            "2026-12-21",
            FundTradeDate.firstPublishedNavAfter(nextDay, "2026-12-18", "2026-12-21")?.navDate
        )
    }

    @Test
    fun identifiesWeekendForNextTradingDayResolution() {
        assertTrue(FundTradeDate.isWeekend("2026-12-26"))
        assertTrue(FundTradeDate.isWeekend("2026-12-27"))
        assertFalse(FundTradeDate.isWeekend("2026-12-28"))
    }
}
