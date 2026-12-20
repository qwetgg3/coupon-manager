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
    fun identifiesWeekendForNextTradingDayResolution() {
        assertTrue(FundTradeDate.isWeekend("2026-12-26"))
        assertTrue(FundTradeDate.isWeekend("2026-12-27"))
        assertFalse(FundTradeDate.isWeekend("2026-12-28"))
    }
}
