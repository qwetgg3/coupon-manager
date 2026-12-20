package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FundLedgerEngineTest {

    @Test
    fun purchaseOnlyEntersHoldingsOnConfirmedEffectiveDate() {
        val entries = listOf(
            FundLedgerEntry(
                id = "buy-1", code = "020602", type = FundLedgerEntryType.SUBSCRIPTION,
                effectiveDate = "2026-12-22", sharesDelta = 100.0,
                investorCashFlow = -100.0, confirmed = true
            )
        )
        assertEquals(0.0, FundLedgerEngine.holdingsAt("020602", "2026-12-21", entries), 0.000001)
        assertEquals(100.0, FundLedgerEngine.holdingsAt("020602", "2026-12-22", entries), 0.000001)
    }

    @Test
    fun pendingSubscriptionDoesNotInflateConfirmedHoldings() {
        val entries = listOf(
            FundLedgerEntry(
                id = "buy-pending", code = "020602", type = FundLedgerEntryType.SUBSCRIPTION,
                effectiveDate = null, sharesDelta = 0.0,
                investorCashFlow = -100.0, confirmed = false
            )
        )
        val result = FundLedgerEngine.snapshot("020602", "2026-12-22", entries, 1.0)
        assertEquals(0.0, result.confirmedShares, 0.000001)
        assertEquals(1, result.pendingEntryCount)
        assertEquals(0.0, result.marketValue!!, 0.000001)
    }

    @Test
    fun reinvestedDividendAddsUnitsWithoutAddingNewCashPrincipal() {
        val entries = listOf(
            FundLedgerEntry(
                id = "buy-1", code = "020602", type = FundLedgerEntryType.SUBSCRIPTION,
                effectiveDate = "2026-12-01", sharesDelta = 100.0,
                investorCashFlow = -100.0, confirmed = true
            ),
            FundLedgerEntry(
                id = "div-1", code = "020602", type = FundLedgerEntryType.DIVIDEND_REINVESTMENT,
                effectiveDate = "2026-12-10", sharesDelta = 10.0,
                investorCashFlow = 0.0, dividendAmount = 10.0, confirmed = true
            )
        )
        val result = FundLedgerEngine.snapshot("020602", "2026-12-21", entries, 1.0)
        assertEquals(110.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.netInvestedCapital, 0.000001)
        assertEquals(10.0, result.cumulativeDividends, 0.000001)
        assertEquals(10.0, result.profitLoss!!, 0.000001)
    }

    @Test
    fun invalidNavDoesNotInventMarketValueOrProfit() {
        val entries = listOf(
            FundLedgerEntry(
                id = "buy-1", code = "020602", type = FundLedgerEntryType.SUBSCRIPTION,
                effectiveDate = "2026-12-01", sharesDelta = 100.0,
                investorCashFlow = -100.0, confirmed = true
            )
        )
        val result = FundLedgerEngine.snapshot("020602", "2026-12-21", entries, 0.0)
        assertNull(result.marketValue)
        assertNull(result.profitLoss)
        assertNull(result.returnRatePercent)
    }
}
