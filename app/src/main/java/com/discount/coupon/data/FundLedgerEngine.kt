package com.discount.coupon.data

import java.time.LocalDate

enum class FundLedgerType { SUBSCRIPTION, REDEMPTION, DIVIDEND_CASH, DIVIDEND_REINVESTMENT, ADJUSTMENT }

data class FundLedgerSnapshotV2(
    val code: String, val asOfDate: String, val confirmedShares: Double, val estimatedShares: Double,
    val marketValue: Double?, val grossSubscriptions: Double, val grossRedemptions: Double,
    val cashDividends: Double, val reinvestedDividends: Double, val pendingSubscriptionCash: Double,
    val pendingCount: Int, val reviewRequiredCount: Int, val estimatedCount: Int,
    val profitLoss: Double?, val returnRatePercent: Double?
)

/** 已计价、待计价、估算与复核流水严格分离；PRICED 代表应用按已公布净值完成计价。 */
object FundLedgerV2Engine {
    private const val EPSILON = 1e-8

    /** Rebuild the missing ledger link from the authoritative investment row. */
    fun recoverUnlinkedSubscription(
        investment: FundInvestment,
        requestDate: String
    ): FundLedgerTransaction = FundLedgerTransaction(
        code = investment.code,
        sourceKey = "investment:${investment.id}",
        type = "SUBSCRIPTION",
        requestDate = requestDate,
        effectiveDate = null,
        confirmationDate = null,
        amount = investment.amount,
        fee = investment.fee,
        unitNav = null,
        sharesDelta = 0.0,
        cashFlow = -investment.amount,
        status = "PENDING",
        isEstimated = false,
        source = "legacy-auto-recovery",
        note = "旧投资金额缺少关联账本流水，已自动补建并按已公布净值计价"
    )

    fun validate(item: FundLedgerTransaction): String? {
        if (!item.code.matches(Regex("\\d{6}")) || item.sourceKey.isBlank()) return "基金代码或流水唯一标识无效"
        if (!item.amount.isFinite() || item.amount < 0.0) return "金额无效"
        if (!item.fee.isFinite() || item.fee < 0.0 || item.fee > item.amount) return "费用无效"
        if (!item.cashFlow.isFinite() || !item.sharesDelta.isFinite()) return "现金流或份额无效"
        if (!item.dividendAmount.isFinite() || item.dividendAmount < 0.0) return "分红金额无效"
        if (item.unitNav != null && (!item.unitNav.isFinite() || item.unitNav <= 0.0)) return "单位净值无效"
        if (listOfNotNull(item.requestDate, item.effectiveDate, item.confirmationDate).any { parseDate(it) == null }) return "日期格式无效"
        if (item.status !in setOf("PENDING", "PRICED", "CONFIRMED", "REVIEW_REQUIRED", "CANCELLED")) return "流水状态无效"

        val request = item.requestDate?.let(::parseDate)
        val effective = item.effectiveDate?.let(::parseDate)
        val confirmation = item.confirmationDate?.let(::parseDate)
        if (effective != null && request != null && effective.isBefore(request)) return "净值生效日期不能早于申请日期"
        if (confirmation != null && effective == null) return "存在份额确认日期但缺少净值生效日期"
        if (confirmation != null && effective != null && confirmation.isBefore(effective)) return "份额确认日期不能早于净值生效日期"

        when (item.type) {
            "SUBSCRIPTION" -> if (item.amount <= 0.0 || item.cashFlow >= 0.0 || item.sharesDelta < 0.0) return "申购流水方向无效"
            "REDEMPTION" -> if (item.amount <= 0.0 || item.cashFlow <= 0.0 || item.sharesDelta > 0.0) return "赎回流水方向无效"
            "DIVIDEND_CASH" -> if (item.cashFlow < 0.0 || item.sharesDelta != 0.0) return "现金分红流水方向无效"
            "DIVIDEND_REINVESTMENT" -> if (item.cashFlow != 0.0 || item.sharesDelta < 0.0) return "红利再投资流水方向无效"
            "ADJUSTMENT" -> Unit
            else -> return "未知流水类型"
        }

        if (item.status == "PENDING") {
            if (item.effectiveDate != null || item.confirmationDate != null || item.unitNav != null) return "待处理流水不能包含已计价净值或确认日期"
            if (kotlin.math.abs(item.sharesDelta) > EPSILON) return "待处理流水不能提前记入份额"
        }
        if (item.status == "PRICED" && item.type != "SUBSCRIPTION") return "只有申购流水可以处于已计价状态"

        if (item.status in setOf("PRICED", "CONFIRMED") && !item.isEstimated) {
            if (item.effectiveDate == null) return "计价流水缺少净值生效日"
            if (item.status == "CONFIRMED" && item.confirmationDate == null) return "正式确认流水缺少确认日期"
            if (item.type !in setOf("DIVIDEND_CASH", "ADJUSTMENT") && item.unitNav == null) return "计价流水缺少有效净值"
            if (item.type in setOf("SUBSCRIPTION", "REDEMPTION", "DIVIDEND_REINVESTMENT") && kotlin.math.abs(item.sharesDelta) <= EPSILON) return "计价份额不能为零"
            if (item.type == "DIVIDEND_CASH" && item.cashFlow <= 0.0) return "已确认现金分红金额必须大于零"
        }
        return null
    }

    /** 已公布申购净值对应的份额计算。费用从申购金额中扣除，实际现金成本仍按总扣款金额记账。 */
    fun calculateSubscriptionShares(amount: Double, fee: Double, unitNav: Double): Double {
        require(amount.isFinite() && amount > 0.0) { "申购金额无效" }
        require(fee.isFinite() && fee >= 0.0 && fee < amount) { "申购费用无效" }
        require(unitNav.isFinite() && unitNav > 0.0) { "申购净值无效" }
        return roundFundShares((amount - fee) / unitNav)
    }

    fun snapshot(code: String, asOfDate: String, transactions: List<FundLedgerTransaction>, unitNav: Double): FundLedgerSnapshotV2 {
        require(parseDate(asOfDate) != null) { "估值日期无效" }
        require(unitNav.isFinite() && unitNav > 0.0) { "估值净值无效" }
        val relevant = transactions.filter { it.code == code }
        val asOf = LocalDate.parse(asOfDate)
        val effective = relevant.filter { row ->
            // 普通申购在对应净值公布后立即进入市值/盈亏估值。
            val positionDate = valuationStartDate(row)
            row.status in setOf("PRICED", "CONFIRMED") && !row.isEstimated &&
                positionDate?.let(::parseDate)?.let { !it.isAfter(asOf) } == true && validate(row) == null
        }
        val shares = effective.sumOf { it.sharesDelta }
        require(shares >= -EPSILON) { "持仓份额为负，必须人工核对流水" }
        val marketValue = shares.coerceAtLeast(0.0) * unitNav
        val subscriptions = effective.filter { it.type == "SUBSCRIPTION" }.sumOf { -it.cashFlow }
        val redemptions = effective.filter { it.type == "REDEMPTION" }.sumOf { it.cashFlow }
        val cashDividends = effective.filter { it.type == "DIVIDEND_CASH" }.sumOf { it.cashFlow }
        val reinvested = effective.filter { it.type == "DIVIDEND_REINVESTMENT" }.sumOf { it.dividendAmount }
        val profit = marketValue + effective.sumOf { it.cashFlow }
        val pending = relevant.filter { it.status == "PENDING" }
        val estimated = relevant.filter { it.isEstimated && it.status != "CANCELLED" }
        return FundLedgerSnapshotV2(
            code, asOfDate, shares.coerceAtLeast(0.0), estimated.sumOf { it.sharesDelta }, marketValue,
            subscriptions, redemptions, cashDividends, reinvested,
            pending.filter { it.type == "SUBSCRIPTION" }.sumOf { it.amount },
            pending.size, relevant.count { it.status == "REVIEW_REQUIRED" }, estimated.size,
            if (subscriptions > 0.0) profit else null,
            if (subscriptions > 0.0) profit / subscriptions * 100.0 else null
        )
    }

    fun holdingsAt(code: String, date: String, transactions: List<FundLedgerTransaction>): Double {
        val target = parseDate(date) ?: return 0.0
        return transactions.asSequence()
            .filter { it.code == code && it.status in setOf("PRICED", "CONFIRMED") && !it.isEstimated && validate(it) == null }
            .filter { row ->
                shareEntitlementStartDate(row)?.let(::parseDate)?.let { d -> !d.isAfter(target) } == true
            }
            .sumOf { it.sharesDelta }.coerceAtLeast(0.0)
    }

    /** Confirmed external subscription cost whose shares were effective on the requested date. */
    fun confirmedSubscriptionCostAt(
        code: String,
        date: String,
        transactions: List<FundLedgerTransaction>
    ): Double {
        val target = parseDate(date) ?: return 0.0
        return transactions.asSequence()
            .filter {
                it.code == code &&
                    it.type == "SUBSCRIPTION" &&
                    it.status in setOf("PRICED", "CONFIRMED") &&
                    !it.isEstimated &&
                    validate(it) == null
            }
            .filter { row ->
                shareEntitlementStartDate(row)?.let(::parseDate)?.let { !it.isAfter(target) } == true
            }
            .sumOf { -it.cashFlow }
    }

    /**
     * 估值日期与分红权益日期分开：
     * 申购净值公布后立即计算市值/盈亏；但申购份额仍从下一已公布净值日开始享有分红权益。
     * 红利再投资按实际确认/到账日期进入估值及持仓。
     */
    private fun valuationStartDate(row: FundLedgerTransaction): String? = when (row.type) {
        "SUBSCRIPTION" -> row.effectiveDate
        "DIVIDEND_REINVESTMENT" -> row.confirmationDate ?: row.effectiveDate
        else -> row.effectiveDate
    }

    private fun shareEntitlementStartDate(row: FundLedgerTransaction): String? = when (row.type) {
        "SUBSCRIPTION" -> row.confirmationDate
        "DIVIDEND_REINVESTMENT" -> row.confirmationDate ?: row.effectiveDate
        else -> row.effectiveDate
    }

    private fun parseDate(value: String): LocalDate? = runCatching { LocalDate.parse(value) }.getOrNull()
}
