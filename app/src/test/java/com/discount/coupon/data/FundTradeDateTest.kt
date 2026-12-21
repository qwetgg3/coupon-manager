package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FundTradeDateTest {

    @Test
    fun legacyDateOnlyInvestmentUsesItsCalendarDateForNavMatching() {
        assertEquals("2026-12-14", FundTradeDate.effectiveNavDate("2026-12-14"))
    }

    @Test
    fun invalidLegacyDateOnlyInvestmentIsRejected() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            FundTradeDate.effectiveNavDate("2026-02-31")
        }
    }

    @Test
    fun legacyInvestmentWithoutTradeDateFallsBackToCreatedAtBeforeCutoff() {
        val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }
        val createdAt = format.parse("2026-12-14 14:59")!!.time
        assertEquals("2026-12-14", FundTradeDate.effectiveNavDate(null, createdAt))
    }

    @Test
    fun legacyInvestmentWithoutTradeDateFallsBackToCreatedAtAfterCutoff() {
        val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }
        val createdAt = format.parse("2026-12-14 15:01")!!.time
        assertEquals("2026-12-15", FundTradeDate.effectiveNavDate(null, createdAt))
    }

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
    fun fridayAfterCutoffUsesNextCalendarDateAsNavSearchStart() {
        assertEquals("2026-12-26", FundTradeDate.effectiveNavDate("2026-12-25 15:01"))
    }

    @Test
    fun weekendSubmissionBeforeCutoffUsesCalendarDateAsNavSearchStart() {
        assertEquals("2026-12-26", FundTradeDate.effectiveNavDate("2026-12-26 14:59"))
    }

    @Test
    fun weekendSubmissionAfterCutoffUsesNextCalendarDateAsNavSearchStart() {
        assertEquals("2026-12-27", FundTradeDate.effectiveNavDate("2026-12-26 15:00"))
    }

    @Test
    fun cutoffUsesChinaTimeRegardlessOfDeviceTimezone() {
        assertEquals("2026-12-22", FundTradeDate.effectiveNavDate("2026-12-21 15:00"))
    }

    @Test
    fun selectsFirstCapturedNavOnOrAfterStartDate() {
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
    fun missingCalendarDateUsesNextCapturedNav() {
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
    fun subscriptionPricingUsesTradeDateNavNotFollowingDayNav() {
        val rows = listOf(
            FundNav("008136", "2026-12-10", 1.1276, null, null),
            FundNav("008136", "2026-12-09", 1.1265, null, null)
        )
        val pricingNav = FundTradeDate.firstPublishedNavOnOrAfter(
            rows, "2026-12-09", "2026-12-10"
        )
        assertEquals("2026-12-09", pricingNav?.navDate)
        assertEquals(1.1265, pricingNav?.unitNav ?: 0.0, 0.0)
        assertEquals(17.75, FundLedgerV2Engine.calculateSubscriptionShares(20.0, 0.0, pricingNav!!.unitNav), 0.0)
    }

    @Test
    fun noCapturedNavOnOrAfterStartDateRemainsPending() {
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
    fun findsImmediateNextWeekdayForShareEffectiveness() {
        val rows = listOf(
            FundNav("020602", "2026-12-21", 1.20, null, null),
            FundNav("020602", "2026-12-22", 1.21, null, null),
            FundNav("020602", "2026-12-23", 1.22, null, null)
        )
        assertEquals(
            "2026-12-22",
            FundTradeDate.firstPublishedNavAfter(rows, "2026-12-21", "2026-12-23")?.navDate
        )
        assertEquals(
            null,
            FundTradeDate.firstPublishedNavAfter(rows, "2026-12-21", "2026-12-21")
        )
    }

    @Test
    fun missingIntermediateNavUsesNextCapturedNavForConfirmation() {
        val rows = listOf(
            FundNav("020602", "2026-12-21", 1.20, null, null),
            // 12 月 22 日没有抓到净值；按当前约定，下一条抓到的净值作为确认日。
            FundNav("020602", "2026-12-23", 1.22, null, null)
        )
        assertEquals(
            "2026-12-23",
            FundTradeDate.firstPublishedNavAfter(rows, "2026-12-21", "2026-12-23")?.navDate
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
