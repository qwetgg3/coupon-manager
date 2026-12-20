package com.discount.coupon.data

/**
 * 基金账务核心：只消费已确认的份额流水，不从交易申请日或净值日期直接推定持仓。
 *
 * investorCashFlow 采用投资者视角：申购为负数、赎回/现金分红为正数；
 * 红利再投资属于基金内部资产转换，现金流为 0，只增加份额。
 */
enum class FundLedgerEntryType {
    SUBSCRIPTION,
    REDEMPTION,
    DIVIDEND_CASH,
    DIVIDEND_REINVESTMENT,
    MANUAL_ADJUSTMENT,
}

data class FundLedgerEntry(
    val id: String,
    val code: String,
    val type: FundLedgerEntryType,
    /** 实际份额确认日，而非申购申请日或净值日期。 */
    val effectiveDate: String?,
    /** 正数增加份额，负数减少份额。 */
    val sharesDelta: Double,
    /** 投资者视角现金流：投入为负，收到现金为正。 */
    val investorCashFlow: Double,
    /** 仅供展示累计分红，不参与再次计算盈亏。 */
    val dividendAmount: Double = 0.0,
    val confirmed: Boolean,
    val estimated: Boolean = false,
) {
    fun isValid(): Boolean =
        id.isNotBlank() &&
            code.matches(Regex("\\d{6}")) &&
            sharesDelta.isFinite() &&
            investorCashFlow.isFinite() &&
            dividendAmount.isFinite() &&
            dividendAmount >= 0.0 &&
            (type == FundLedgerEntryType.DIVIDEND_CASH ||
                type == FundLedgerEntryType.DIVIDEND_REINVESTMENT ||
                !confirmed || sharesDelta != 0.0)
}

data class FundLedgerSnapshot(
    val asOfDate: String,
    val confirmedShares: Double,
    val netInvestedCapital: Double,
    val marketValue: Double?,
    val profitLoss: Double?,
    val returnRatePercent: Double?,
    val cumulativeDividends: Double,
    val pendingEntryCount: Int,
    val estimatedEntryCount: Int,
)

/**
 * 纯函数账务引擎，不依赖 UI、Room 或网络。
 * 所有日期必须是 yyyy-MM-dd；日期比较使用 ISO 字符串顺序。
 */
object FundLedgerEngine {

    fun snapshot(
        code: String,
        asOfDate: String,
        entries: List<FundLedgerEntry>,
        unitNav: Double?,
    ): FundLedgerSnapshot {
        require(code.matches(Regex("\\d{6}"))) { "基金代码无效" }
        require(isIsoDate(asOfDate)) { "核算日期无效" }

        val relevant = entries.filter { it.code == code }
        require(relevant.all { it.isValid() }) { "基金流水包含无效数据" }

        val confirmed = relevant.filter {
            it.confirmed && it.effectiveDate != null &&
                isIsoDate(it.effectiveDate) && it.effectiveDate <= asOfDate
        }
        val pending = relevant.count { !it.confirmed || it.effectiveDate == null }
        val shares = confirmed.sumOf { it.sharesDelta }
        val cashFlow = confirmed.sumOf { it.investorCashFlow }
        val capital = (-cashFlow).coerceAtLeast(0.0)
        val nav = unitNav?.takeIf { it.isFinite() && it > 0.0 }
        val marketValue = nav?.let { shares * it }
        val profit = marketValue?.let { it + cashFlow }
        val returnRate = if (capital > 0.0 && profit != null) {
            profit / capital * 100.0
        } else {
            null
        }

        return FundLedgerSnapshot(
            asOfDate = asOfDate,
            confirmedShares = shares,
            netInvestedCapital = capital,
            marketValue = marketValue,
            profitLoss = profit,
            returnRatePercent = returnRate,
            cumulativeDividends = confirmed.sumOf { it.dividendAmount },
            pendingEntryCount = pending,
            estimatedEntryCount = confirmed.count { it.estimated },
        )
    }

    fun holdingsAt(
        code: String,
        date: String,
        entries: List<FundLedgerEntry>,
    ): Double = snapshot(code, date, entries, null).confirmedShares

    private fun isIsoDate(value: String): Boolean {
        if (!value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return false
        return runCatching {
            val formatter = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                .apply { isLenient = false; timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai") }
            val position = java.text.ParsePosition(0)
            val parsed = formatter.parse(value, position)
            parsed != null && position.index == value.length && formatter.format(parsed) == value
        }.getOrDefault(false)
    }
}
