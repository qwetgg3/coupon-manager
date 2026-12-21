package com.discount.coupon.data

/**
 * 兼容旧版投资/分红表的账务投影。
 *
 * 旧记录缺少基金公司正式确认回单，只保留为待核验估算流水，不纳入真实持仓。
 */
object FundLegacyLedgerAdapter {

    fun project(
        code: String,
        investments: List<FundInvestment>,
        dividends: List<FundDividend>,
        navHistory: List<FundNav>,
    ): List<FundLedgerTransaction> {
        val navDates = navHistory.asSequence()
            .filter { it.code == code && it.unitNav.isFinite() && it.unitNav > 0.0 }
            .map { it.navDate }
            .filter { isDate(it) }
            .distinct()
            .sorted()
            .toList()

        val investmentEntries = investments.asSequence()
            .filter { it.code == code }
            .map { item ->
                val validNavDate = item.navDate?.takeIf { isDate(it) }
                val confirmationProxy = validNavDate?.let { date ->
                    navDates.firstOrNull { it > date }
                }
                FundLedgerTransaction(
                    code = code,
                    sourceKey = "legacy-projection:subscription:${item.id}",
                    type = "SUBSCRIPTION",
                    requestDate = item.tradeDate?.take(10),
                    effectiveDate = null,
                    confirmationDate = null,
                    amount = item.amount,
                    fee = item.fee,
                    unitNav = item.unitNav,
                    sharesDelta = item.shares?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
                    cashFlow = -item.amount,
                    status = "REVIEW_REQUIRED",
                    isEstimated = true,
                    source = "legacy-projection",
                    note = if (confirmationProxy == null) "旧记录缺少可靠确认日期，待核验" else "旧记录日期仅供参考：$confirmationProxy；待核验"
                )
            }

        val dividendEntries = dividends.asSequence()
            .filter { it.code == code && it.status == "CONFIRMED" }
            .mapNotNull { item ->
                val shares = item.reinvestShares?.takeIf { it.isFinite() && it > 0.0 }
                    ?: return@mapNotNull null
                val date = item.reinvestDate?.takeIf { isDate(it) }
                    ?: return@mapNotNull null
                FundLedgerTransaction(
                    code = code,
                    sourceKey = "legacy-projection:dividend:${item.id}",
                    type = "DIVIDEND_REINVESTMENT",
                    requestDate = item.exDate,
                    effectiveDate = null,
                    confirmationDate = null,
                    amount = item.dividendAmount ?: 0.0,
                    fee = 0.0,
                    unitNav = item.reinvestNav,
                    sharesDelta = shares,
                    cashFlow = 0.0,
                    dividendAmount = item.dividendAmount ?: 0.0,
                    status = "REVIEW_REQUIRED",
                    isEstimated = true,
                    source = "legacy-projection",
                    note = "旧分红再投资记录待核验；原日期参考：$date"
                )
            }

        return (investmentEntries + dividendEntries).toList()
    }

    private fun isDate(value: String): Boolean =
        runCatching { java.time.LocalDate.parse(value).toString() == value }.getOrDefault(false)
}
