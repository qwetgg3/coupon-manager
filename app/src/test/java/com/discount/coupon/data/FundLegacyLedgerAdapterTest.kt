package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FundLegacyLedgerAdapterTest {
    @Test
    fun legacySubscriptionKeepsOnlyAmountAndOriginalRequestTime() {
        val projected = FundLegacyLedgerAdapter.project(
            code = "020602",
            investments = listOf(
                FundInvestment(
                    id = 7, code = "020602", amount = 123.45,
                    tradeDate = "2026-12-18 14:59", unitNav = 1.2345,
                    navDate = "2026-12-18", shares = 100.0, fee = 2.0
                )
            ),
            dividends = emptyList(),
            navHistory = listOf(
                FundNav(code = "020602", navDate = "2026-12-18", unitNav = 1.2345, accumulatedNav = 1.2345, dailyGrowthRate = 0.0)
            )
        ).single()

        assertEquals("2026-12-18", projected.requestDate)
        assertEquals(123.45, projected.amount, 0.0)
        assertNull(projected.effectiveDate)
        assertNull(projected.confirmationDate)
        assertNull(projected.unitNav)
        assertEquals(0.0, projected.sharesDelta, 0.0)
        assertEquals("REVIEW_REQUIRED", projected.status)
        assertEquals(true, projected.isEstimated)
    }
}
