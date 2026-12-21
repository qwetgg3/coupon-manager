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
        @Suppress("UNUSED_PARAMETER") navHistory: List<FundNav>,
    ): List<FundLedgerTransaction> {
        val investmentEntries = investments.asSequence()
            .filter { it.code == code }
            .map { item ->
                FundLedgerTransaction(
                    code = code,
                    sourceKey = "legacy-projection:subscription:${item.id}",
                    type = "SUBSCRIPTION",
                    requestDate = item.tradeDate?.take(10),
                    effectiveDate = null,
                    confirmationDate = null,
                    amount = item.amount,
                    fee = item.fee,
                    unitNav = null,
                    sharesDelta = 0.0,
                    cashFlow = -item.amount,
                    status = "REVIEW_REQUIRED",
                    isEstimated = true,
                    source = "legacy-projection",
                    note = "仅保留历史投入金额和原始时间；旧净值及份额基数已作废，需按新规则重新核验"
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
