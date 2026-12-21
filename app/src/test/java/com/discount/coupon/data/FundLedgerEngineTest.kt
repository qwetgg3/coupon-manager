package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/** Regression coverage for the current V2 ledger engine. */
class FundLedgerEngineTest {
    private fun confirmedBuy() = FundLedgerTransaction(
        code = "020602", sourceKey = "buy-1", type = "SUBSCRIPTION",
        requestDate = "2026-12-18", effectiveDate = "2026-12-21",
        confirmationDate = "2026-12-22", amount = 100.0, unitNav = 1.0,
        sharesDelta = 100.0, cashFlow = -100.0, status = "CONFIRMED"
    )

    @Test fun purchaseOnlyEntersHoldingsOnConfirmedEffectiveDate() {
        val buy = confirmedBuy()
        assertEquals(0.0, FundLedgerV2Engine.holdingsAt("020602", "2026-12-20", listOf(buy)), 0.000001)
        // 12 月 21 日是申购净值日，份额在下一条已公布净值日（12 月 22 日）生效。
        assertEquals(0.0, FundLedgerV2Engine.holdingsAt("020602", "2026-12-21", listOf(buy)), 0.000001)
        assertEquals(100.0, FundLedgerV2Engine.holdingsAt("020602", "2026-12-22", listOf(buy)), 0.000001)
    }

    @Test fun pendingSubscriptionDoesNotInflateConfirmedHoldings() {
        val pending = confirmedBuy().copy(
            sourceKey = "buy-pending", effectiveDate = null, confirmationDate = null,
            unitNav = null, sharesDelta = 0.0, status = "PENDING"
        )
        val result = FundLedgerV2Engine.snapshot("020602", "2026-12-22", listOf(pending), 1.0)
        assertEquals(0.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.pendingSubscriptionCash, 0.000001)
    }

    @Test fun reinvestmentAddsSharesWithoutExternalCashFlow() {
        val buy = confirmedBuy()
        val reinvest = FundLedgerTransaction(
            code = "020602", sourceKey = "div-1", type = "DIVIDEND_REINVESTMENT",
            requestDate = "2026-12-22", effectiveDate = "2026-12-23",
            confirmationDate = "2026-12-23", amount = 10.0, unitNav = 1.0,
            sharesDelta = 10.0, cashFlow = 0.0, dividendAmount = 10.0,
            status = "CONFIRMED"
        )
        val result = FundLedgerV2Engine.snapshot("020602", "2026-12-23", listOf(buy, reinvest), 1.0)
        assertEquals(110.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.grossSubscriptions, 0.000001)
        assertEquals(10.0, result.reinvestedDividends, 0.000001)
    }

    @Test fun malformedDatesAreRejected() {
        assertNotNull(FundLedgerV2Engine.validate(confirmedBuy().copy(confirmationDate = "2026-02-31")))
    }
}
