package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FundLegacyLedgerAdapterTest {

    @Test
    fun subscriptionIsEffectiveOnNextPublishedNavDateNotTradeNavDate() {
        val entries = FundLegacyLedgerAdapter.project(
            code = "020602",
            investments = listOf(
                FundInvestment(
                    id = 1, code = "020602", amount = 100.0,
                    tradeDate = "2026-12-18 14:00", unitNav = 1.0,
                    navDate = "2026-12-18", shares = 100.0
                )
            ),
            dividends = emptyList(),
            navHistory = listOf(
                nav("2026-12-18"), nav("2026-12-21"), nav("2026-12-22")
            )
        ).single()

        assertEquals("2026-12-21", entries.effectiveDate)
        assertTrue(entries.confirmed)
        assertTrue(entries.estimated)
        assertEquals(0.0, FundLedgerEngine.holdingsAt("020602", "2026-12-18", listOf(entries)), 0.000001)
        assertEquals(100.0, FundLedgerEngine.holdingsAt("020602", "2026-12-21", listOf(entries)), 0.000001)
    }

    @Test
    fun missingConfirmationProxyKeepsLegacyPurchaseOutOfConfirmedHoldings() {
        val entry = FundLegacyLedgerAdapter.project(
            code = "020602",
            investments = listOf(
                FundInvestment(
                    id = 2, code = "020602", amount = 100.0,
                    tradeDate = "2026-12-21 14:00", unitNav = 1.0,
                    navDate = "2026-12-21", shares = 100.0
                )
            ),
            dividends = emptyList(),
            navHistory = listOf(nav("2026-12-21"))
        ).single()

        assertFalse(entry.confirmed)
        assertEquals(0.0, entry.sharesDelta, 0.000001)
        assertEquals(0.0, FundLedgerEngine.holdingsAt("020602", "2026-12-21", listOf(entry)), 0.000001)
    }

    @Test
    fun dividendReinvestmentUsesItsActualConfirmationDate() {
        val entry = FundLegacyLedgerAdapter.project(
            code = "020602",
            investments = emptyList(),
            dividends = listOf(
                FundDividend(
                    id = 9, code = "020602", eventKey = "evt",
                    recordDate = "2026-12-01", exDate = "2026-12-02",
                    amountPerShare = 0.1, eligibleShares = 100.0,
                    dividendAmount = 10.0, reinvestNav = 1.0,
                    reinvestShares = 10.0, status = "CONFIRMED",
                    reinvestDate = "2026-12-05"
                )
            ),
            navHistory = emptyList()
        ).single()

        assertEquals("2026-12-05", entry.effectiveDate)
        assertFalse(entry.estimated)
        assertEquals(0.0, FundLedgerEngine.holdingsAt("020602", "2026-12-04", listOf(entry)), 0.000001)
        assertEquals(10.0, FundLedgerEngine.holdingsAt("020602", "2026-12-05", listOf(entry)), 0.000001)
    }

    private fun nav(date: String) = FundNav(
        code = "020602", navDate = date, unitNav = 1.0,
        accumulatedNav = 1.0, dailyGrowthRate = 0.0
    )
}
