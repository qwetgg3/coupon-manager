package com.discount.coupon.data

/**
 * 兼容旧版投资/分红表的账务投影。
 *
 * 旧记录没有基金公司份额确认回单，因此只能把申购净值日后的下一条已公布净值日
 * 作为 T+1 确认日的估算代理；此类流水一律标记 estimated，不伪称为实际回单。
 * 找不到后续净值、缺少交易日期或净值的旧记录进入待核验，不进入已确认持仓。
 */
object FundLegacyLedgerAdapter {

    fun project(
        code: String,
        investments: List<FundInvestment>,
        dividends: List<FundDividend>,
        navHistory: List<FundNav>,
    ): List<FundLedgerEntry> {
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
                val validShares = item.shares?.takeIf { it.isFinite() && it > 0.0 }
                val validNavDate = item.navDate?.takeIf { isDate(it) }
                val confirmationProxy = validNavDate?.let { date ->
                    navDates.firstOrNull { it > date }
                }
                val canProject = validShares != null &&
                    item.unitNav?.let { it.isFinite() && it > 0.0 } == true &&
                    confirmationProxy != null

                FundLedgerEntry(
                    id = "subscription:" + item.id,
                    code = code,
                    type = FundLedgerEntryType.SUBSCRIPTION,
                    effectiveDate = confirmationProxy,
                    sharesDelta = if (canProject) validShares!! else 0.0,
                    investorCashFlow = -item.amount,
                    confirmed = canProject,
                    estimated = true,
                )
            }

        val dividendEntries = dividends.asSequence()
            .filter { it.code == code && it.status == "CONFIRMED" }
            .mapNotNull { item ->
                val shares = item.reinvestShares?.takeIf { it.isFinite() && it > 0.0 }
                    ?: return@mapNotNull null
                val date = item.reinvestDate?.takeIf { isDate(it) }
                    ?: return@mapNotNull null
                FundLedgerEntry(
                    id = "dividend-reinvestment:" + item.id,
                    code = code,
                    type = FundLedgerEntryType.DIVIDEND_REINVESTMENT,
                    effectiveDate = date,
                    sharesDelta = shares,
                    investorCashFlow = 0.0,
                    dividendAmount = item.dividendAmount?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0,
                    confirmed = true,
                    estimated = false,
                )
            }

        return investmentEntries + dividendEntries
    }

    private fun isDate(value: String): Boolean =
        runCatching {
            val formatter = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .apply {
                    isLenient = false
                    timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
                }
            val position = java.text.ParsePosition(0)
            val parsed = formatter.parse(value, position)
            parsed != null && position.index == value.length && formatter.format(parsed) == value
        }.getOrDefault(false)
}
