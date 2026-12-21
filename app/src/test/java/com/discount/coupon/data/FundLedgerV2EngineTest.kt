package com.discount.coupon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FundLedgerV2EngineTest {
    private fun subscription(
        key: String = "sub-1",
        status: String = "CONFIRMED",
        estimated: Boolean = false,
        date: String? = "2026-01-06",
        shares: Double = 100.0
    ) = FundLedgerTransaction(
        code = "020602",
        sourceKey = key,
        type = "SUBSCRIPTION",
        requestDate = "2026-01-05",
        effectiveDate = date,
        confirmationDate = when (status) { "CONFIRMED" -> date?.let { java.time.LocalDate.parse(it).plusDays(1).toString() }; "PRICED" -> "2026-01-08"; else -> null },
        amount = 100.0,
        unitNav = if (status in setOf("CONFIRMED", "PRICED")) 1.0 else null,
        sharesDelta = shares,
        cashFlow = -100.0,
        status = status,
        isEstimated = estimated
    )

    @Test fun validatorRejectsChronologicallyImpossibleLedgerRows() {
        val valid = subscription(status = "PRICED").copy(
            effectiveDate = "2026-01-06",
            confirmationDate = "2026-01-08"
        )
        assertNull(FundLedgerV2Engine.validate(valid))

        assertNotNull(
            FundLedgerV2Engine.validate(valid.copy(effectiveDate = "2026-01-04"))
        )
        assertNotNull(
            FundLedgerV2Engine.validate(valid.copy(confirmationDate = "2026-01-05"))
        )
        assertNotNull(
            FundLedgerV2Engine.validate(valid.copy(confirmationDate = "2026-01-08", effectiveDate = null))
        )
        assertNotNull(
            FundLedgerV2Engine.validate(valid.copy(code = "02060"))
        )
    }

    @Test fun validatorRejectsPrematurePositionOnPendingRows() {
        val pending = subscription(status = "PENDING", date = null, shares = 0.0)
        assertNull(FundLedgerV2Engine.validate(pending))
        assertNotNull(FundLedgerV2Engine.validate(pending.copy(sharesDelta = 1.0)))
        assertNotNull(FundLedgerV2Engine.validate(pending.copy(unitNav = 1.0)))
    }

    @Test fun missingLegacyLedgerLinkCanBeRecoveredFromInvestmentAmount() {
        val investment = FundInvestment(
            id = 42L,
            code = "020602",
            amount = 30.0,
            createdAt = 1765756800000L,
            tradeDate = null
        )
        val recovered = FundLedgerV2Engine.recoverUnlinkedSubscription(
            investment,
            "2026-12-15"
        )
        assertEquals("investment:42", recovered.sourceKey)
        assertEquals("020602", recovered.code)
        assertEquals("2026-12-15", recovered.requestDate)
        assertEquals(30.0, recovered.amount, 0.0)
        assertEquals(-30.0, recovered.cashFlow, 0.0)
        assertEquals("PENDING", recovered.status)
        assertEquals(0.0, recovered.sharesDelta, 0.0)
        assertNull(recovered.unitNav)
        assertNull(FundLedgerV2Engine.validate(recovered))
    }

    @Test fun subscriptionFeeIsDeductedFromSharesButIncludedInCashCost() {
        assertEquals(80.0, FundLedgerV2Engine.calculateSubscriptionShares(100.0, 5.0, 1.1875), 0.0)
    }

    @Test fun pendingSubscriptionDoesNotBecomePositionButCashIsVisible() {
        val row = subscription(status = "PENDING", date = null, shares = 0.0)
        val result = FundLedgerV2Engine.snapshot("020602", "2026-01-08", listOf(row), 1.1)
        assertEquals(0.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.pendingSubscriptionCash, 0.000001)
        assertEquals(1, result.pendingCount)
        assertNull(result.profitLoss)
    }

    @Test fun publishedNavPricedSubscriptionParticipatesInHoldingsAndReturn() {
        val row = subscription(status = "PRICED")
        val result = FundLedgerV2Engine.snapshot("020602", "2026-01-08", listOf(row), 1.10)
        assertEquals(100.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.grossSubscriptions, 0.000001)
        assertEquals(110.0, result.marketValue!!, 0.000001)
        assertEquals(10.0, result.profitLoss!!, 0.000001)
        assertEquals(10.0, result.returnRatePercent!!, 0.000001)
    }

    @Test fun pricedSubscriptionWaitsForNextPublishedNavBeforeEnteringReturnAndHoldings() {
        val row = subscription(status = "PRICED").copy(confirmationDate = null)
        val pricingDay = FundLedgerV2Engine.snapshot("020602", "2026-01-07", listOf(row), 1.10)

        // T 日净值公布只完成申购计价；下一条净值尚未公布时，不提前计入持仓市值或收益。
        assertEquals(0.0, pricingDay.confirmedShares, 0.000001)
        assertEquals(0.0, pricingDay.grossSubscriptions, 0.000001)
        assertEquals(0.0, pricingDay.marketValue!!, 0.000001)
        assertNull(pricingDay.profitLoss)
        assertEquals(0.0, FundLedgerV2Engine.holdingsAt("020602", "2026-01-07", listOf(row)), 0.000001)

        // 下一条实际公布净值日到达后，份额、成本和收益同时进入统一账本计算。
        val arrived = row.copy(confirmationDate = "2026-01-08")
        val nextDay = FundLedgerV2Engine.snapshot("020602", "2026-01-08", listOf(arrived), 1.10)
        assertEquals(100.0, nextDay.confirmedShares, 0.000001)
        assertEquals(110.0, nextDay.marketValue!!, 0.000001)
        assertEquals(100.0, nextDay.grossSubscriptions, 0.000001)
        assertEquals(10.0, nextDay.profitLoss!!, 0.000001)
        assertEquals(10.0, nextDay.returnRatePercent!!, 0.000001)
        assertEquals(100.0, FundLedgerV2Engine.holdingsAt("020602", "2026-01-08", listOf(arrived)), 0.000001)
    }

    @Test fun estimatedLegacySharesAreNotIncludedInConfirmedPosition() {
        val row = subscription(estimated = true)
        val result = FundLedgerV2Engine.snapshot("020602", "2026-01-08", listOf(row), 1.1)
        assertEquals(0.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.estimatedShares, 0.000001)
        assertEquals(1, result.estimatedCount)
    }

    @Test fun nextPublishedDateDeterminesWhenConfirmedSubscriptionEntersPosition() {
        val row = subscription(date = "2026-01-09")
        val beforeArrival = FundLedgerV2Engine.snapshot("020602", "2026-01-09", listOf(row), 1.1)
        assertEquals(0.0, beforeArrival.confirmedShares, 0.000001)
        val arrivalDay = FundLedgerV2Engine.snapshot("020602", "2026-01-10", listOf(row), 1.1)
        assertEquals(100.0, arrivalDay.confirmedShares, 0.000001)
    }

    @Test fun reinvestmentAddsSharesWithoutAddingExternalCashFlow() {
        val buy = subscription()
        val reinvest = FundLedgerTransaction(
            code = "020602", sourceKey = "div-1", type = "DIVIDEND_REINVESTMENT",
            requestDate = "2026-02-01", effectiveDate = "2026-02-05",
            confirmationDate = "2026-02-06", amount = 10.0, unitNav = 1.0,
            sharesDelta = 10.0, cashFlow = 0.0, dividendAmount = 10.0,
            status = "CONFIRMED"
        )
        val result = FundLedgerV2Engine.snapshot("020602", "2026-02-06", listOf(buy, reinvest), 1.0)
        assertEquals(110.0, result.confirmedShares, 0.000001)
        assertEquals(100.0, result.grossSubscriptions, 0.000001)
        assertEquals(10.0, result.reinvestedDividends, 0.000001)
        assertEquals(10.0, result.profitLoss!!, 0.000001)
    }

    @Test fun cashDividendIsCountedOnceWhenExDividendNavFalls() {
        val buy = subscription()
        val cashDividend = FundLedgerTransaction(
            code = "020602", sourceKey = "cash-div-once", type = "DIVIDEND_CASH",
            requestDate = "2026-01-07", effectiveDate = "2026-01-07",
            confirmationDate = "2026-01-07", amount = 5.0, unitNav = null,
            sharesDelta = 0.0, cashFlow = 5.0, dividendAmount = 5.0,
            status = "CONFIRMED"
        )
        val result = FundLedgerV2Engine.snapshot(
            "020602", "2026-01-07", listOf(buy, cashDividend), 0.95
        )
        assertEquals(95.0, result.marketValue!!, 0.000001)
        assertEquals(5.0, result.cashDividends, 0.000001)
        assertEquals(0.0, result.profitLoss!!, 0.000001)
    }

    @Test fun reinvestedDividendAddsSharesWithoutDoubleCountingIncome() {
        val buy = subscription()
        val reinvestment = FundLedgerTransaction(
            code = "020602", sourceKey = "reinvest-no-double-count",
            type = "DIVIDEND_REINVESTMENT",
            requestDate = "2026-01-07", effectiveDate = "2026-01-07",
            confirmationDate = "2026-01-07", amount = 5.0, unitNav = 0.95,
            sharesDelta = 5.26, cashFlow = 0.0, dividendAmount = 5.0,
            status = "CONFIRMED"
        )
        val result = FundLedgerV2Engine.snapshot(
            "020602", "2026-01-07", listOf(buy, reinvestment), 0.95
        )
        assertEquals(105.26, result.confirmedShares, 0.000001)
        assertEquals(5.0, result.reinvestedDividends, 0.000001)
        assertEquals(100.0, result.grossSubscriptions, 0.000001)
        assertEquals(0.0, result.profitLoss!!, 0.01)
    }

    @Test fun malformedConfirmationDateIsRejected() {
        val invalid = subscription().copy(confirmationDate = "2026-02-31")
        assertNotNull(FundLedgerV2Engine.validate(invalid))
    }

    @Test fun duplicateKeyIsStableAtDatabaseLayerAndValidatorRequiresKey() {
        val invalid = subscription().copy(sourceKey = "")
        assertNotNull(FundLedgerV2Engine.validate(invalid))
    }

    @Test fun dividendRecordDateUsesActualEffectiveDatesOnly() {
        val confirmedBuy = subscription(date = "2026-01-06")
        val laterBuy = subscription(key = "sub-later", date = "2026-01-10")
        val estimated = subscription(key = "sub-estimated", estimated = true, date = "2026-01-05")
        val reinvest = FundLedgerTransaction(
            code = "020602", sourceKey = "div-later", type = "DIVIDEND_REINVESTMENT",
            requestDate = "2026-01-20", effectiveDate = "2026-01-22",
            confirmationDate = "2026-01-22", amount = 5.0, unitNav = 1.0,
            sharesDelta = 5.0, cashFlow = 0.0, dividendAmount = 5.0,
            status = "CONFIRMED"
        )
        val rows = listOf(confirmedBuy, laterBuy, estimated, reinvest)
        assertEquals(100.0, FundLedgerV2Engine.holdingsAt("020602", "2026-01-08", rows), 0.000001)
        assertEquals(200.0, FundLedgerV2Engine.holdingsAt("020602", "2026-01-15", rows), 0.000001)
        assertEquals(205.0, FundLedgerV2Engine.holdingsAt("020602", "2026-01-25", rows), 0.000001)
    }


    @Test fun decemberFourthDividendEventExcludesDecemberSeventeenthSubscription() {
        val beforeRecordDate = subscription(
            key = "buy-2026-12-02",
            date = "2026-12-02",
            shares = 100.0
        ).copy(amount = 100.0, cashFlow = -100.0, confirmationDate = "2026-12-03")
        val afterRecordDate = subscription(
            key = "buy-2026-12-17",
            date = "2026-12-17",
            shares = 250.0
        ).copy(amount = 250.0, cashFlow = -250.0, confirmationDate = "2026-12-18")
        val rows = listOf(beforeRecordDate, afterRecordDate)

        // 12月4日登记日只认已经确认到账的持仓；12月17日申购不能追溯取得本次分红。
        assertEquals(100.0, FundLedgerV2Engine.holdingsAt("020602", "2026-12-04", rows), 0.000001)
        val recordDateSnapshot = FundLedgerV2Engine.snapshot(
            "020602", "2026-12-04", rows, 1.0
        )
        assertEquals(100.0, recordDateSnapshot.grossSubscriptions, 0.000001)
        assertEquals(100.0, recordDateSnapshot.confirmedShares, 0.000001)
        assertEquals(
            100.0,
            FundLedgerV2Engine.confirmedSubscriptionCostAt("020602", "2026-12-04", rows),
            0.000001
        )

        // 12月18日以后第二笔才进入持仓，不改变12月4日已确定的分红事件。
        assertEquals(350.0, FundLedgerV2Engine.holdingsAt("020602", "2026-12-18", rows), 0.000001)
    }

    @Test fun redemptionCannotDrivePositionBelowZero() {
        val buy = subscription()
        val sell = FundLedgerTransaction(
            code = "020602", sourceKey = "red-1", type = "REDEMPTION",
            requestDate = "2026-02-01", effectiveDate = "2026-02-02",
            confirmationDate = "2026-02-03", amount = 150.0, unitNav = 1.0,
            sharesDelta = -150.0, cashFlow = 150.0, status = "CONFIRMED"
        )
        val error = runCatching {
            FundLedgerV2Engine.snapshot("020602", "2026-02-03", listOf(buy, sell), 1.0)
        }.exceptionOrNull()
        assertNotNull(error)
    }

    @Test fun pricedSubscriptionUsesNextPublishedNavAndIncludesCashDividends() {
        val buy = subscription(
            key = "priced-sub",
            status = "CONFIRMED",
            date = "2026-01-06",
            shares = 100.0
        ).copy(status = "PRICED", confirmationDate = "2026-01-07")
        val cashDividend = FundLedgerTransaction(
            code = "020602", sourceKey = "cash-div-1", type = "DIVIDEND_CASH",
            requestDate = "2026-01-07", effectiveDate = "2026-01-07",
            confirmationDate = "2026-01-07", amount = 5.0, unitNav = null,
            sharesDelta = 0.0, cashFlow = 5.0, dividendAmount = 5.0,
            status = "CONFIRMED"
        )
        val result = FundLedgerV2Engine.snapshot(
            "020602", "2026-01-07", listOf(buy, cashDividend), 1.02
        )
        assertEquals(100.0, result.confirmedShares, 0.000001)
        assertEquals(102.0, result.marketValue!!, 0.000001)
        assertEquals(5.0, result.cashDividends, 0.000001)
        assertEquals(7.0, result.profitLoss!!, 0.000001)
        assertEquals(7.0, result.returnRatePercent!!, 0.000001)
    }

    @Test fun calculatedSharesUseNetAmountAndPublishedNav() {
        assertEquals(98.00, FundLedgerV2Engine.calculateSubscriptionShares(100.0, 2.0, 1.0), 0.0)
        assertEquals(810.04, FundLedgerV2Engine.calculateSubscriptionShares(1000.0, 0.0, 1.2345), 0.0)
    }

    @Test fun calculatedFundSharesAreRoundedHalfUpToTwoDecimals() {
        assertEquals(810.04, roundFundShares(1000.0 / 1.2345), 0.0)
        assertEquals(1.24, roundFundShares(1.235), 0.0)
        assertEquals(1.23, roundFundShares(1.234), 0.0)
        assertEquals(0.01, roundFundShares(0.005), 0.0)
    }
}
