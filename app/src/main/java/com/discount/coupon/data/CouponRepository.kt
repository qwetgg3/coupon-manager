
package com.discount.coupon.data

import android.content.Context
import android.util.Base64
import androidx.room.withTransaction
import com.discount.coupon.util.DateUtils
import com.discount.coupon.util.ImageStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToLong

data class ImportResult(
    val coupons: Int,
    val manualSavings: Int,
    val fundActuals: Int,
    val fundInvestments: Int = 0,
)

class CouponRepository(
    private val dao: CouponDao,
    private val manualDao: ManualSavingDao,
    private val fundDao: FundSettingsDao,
    private val actualDao: FundActualDao,
    private val investmentDao: FundInvestmentDao,
    private val dividendDao: FundDividendDao,
    private val navDao: FundNavDao,
    private val ledgerDao: FundLedgerTransactionDao,
    private val context: Context,
    private val database: AppDatabase,
) {
    val coupons: Flow<List<Coupon>> = dao.observeAll()

    val couponUsedTotal: Flow<Double> = dao.observeUsedTotal()

    val manualSavings: Flow<List<ManualSaving>> = manualDao.observeAll()
    val manualTotal: Flow<Double> = manualDao.observeTotal()

    val usedTotal: Flow<Double> = combine(couponUsedTotal, manualTotal) { coupon, manual ->
        coupon + manual
    }

    val fundActuals: Flow<List<FundActual>> = actualDao.observeAll()

    val fundInvestments: Flow<List<FundInvestment>> = investmentDao.observeAll()

    val fundDividends: Flow<List<FundDividend>> = dividendDao.observeAll()

    private val baseline: Flow<Double> = fundDao.observe().map {
        it?.baseline ?: 0.0
    }

    val reinvestTotal: Flow<Double> = combine(usedTotal, baseline) { total, base ->
        val extra = total - base
        if (extra <= 0.0) 0.0 else (extra * 100.0).roundToLong() / 100.0
    }

    suspend fun add(coupon: Coupon): Long = dao.insert(coupon)

    suspend fun update(coupon: Coupon) {
        dao.update(coupon.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun find(id: Long): Coupon? = dao.findById(id)

    suspend fun setStatus(coupon: Coupon, status: CouponStatus) {
        val now = System.currentTimeMillis()
        val usedAt = if (status == CouponStatus.USED) {
            coupon.usedAt ?: now
        } else {
            null
        }
        dao.updateStatus(coupon.id, status.name, usedAt, now)
    }

    suspend fun delete(coupon: Coupon) {
        dao.deleteById(coupon.id)
        ImageStore.delete(coupon.imagePath)
    }

    suspend fun addManualSaving(amount: Double, note: String) {
        manualDao.insert(
            ManualSaving(
                amount = amount,
                note = note.trim()
            )
        )
    }

    suspend fun updateManualSaving(item: ManualSaving, amount: Double, note: String) {
        manualDao.insert(item.copy(amount = roundCents(amount), note = note.trim()))
    }

    suspend fun deleteManualSaving(item: ManualSaving) {
        manualDao.deleteById(item.id)
    }

    suspend fun setFundActual(code: String, amount: Double) {
        if (code.isBlank()) return
        if (amount < 0.0 || amount.isNaN() || amount.isInfinite()) return

        val rounded = roundCents(amount)
        val expected = expectedFundAmount(reinvestTotal.first())

        if (rounded > expected + 0.000001) {
            throw IllegalArgumentException(
                "不能超投，当前应投资金额为 ¥${DateUtils.money(expected)}"
            )
        }

        actualDao.upsert(
            FundActual(
                code = code,
                amount = rounded,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private suspend fun refreshFundActual(code: String, now: Long) {
        val total = roundCents(investmentDao.sumByCode(code))
        actualDao.upsert(
            FundActual(
                code = code,
                amount = total,
                updatedAt = now
            )
        )
    }

    private suspend fun checkFundLimit(
        code: String,
        amount: Double,
        excludingId: Long? = null
    ) {
        val expected = expectedFundAmount(reinvestTotal.first())

        val otherTotal = roundCents(
            investmentDao.getAllForCode(code)
                .filter { it.id != excludingId }
                .sumOf { it.amount }
        )

        val newTotal = roundCents(otherTotal + amount)

        if (newTotal > expected + 0.000001) {
            val remaining = roundCents(
                (expected - otherTotal).coerceAtLeast(0.0)
            )

            val message = if (remaining <= 0.0) {
                "已达到应投资金额，不能超投"
            } else {
                "不能超投，当前最多还可投入 ¥${DateUtils.money(remaining)}"
            }

            throw IllegalArgumentException(message)
        }
    }

    private fun requirePositiveAmount(amount: Double) {
        if (amount <= 0.0 || amount.isNaN() || amount.isInfinite()) {
            throw IllegalArgumentException("请输入大于 0 的金额")
        }
    }

    /**
     * 正常新增基金投资。
     *
     * 保留原来的简便录入方式，只需输入金额。
     * 根据中国时区的实际提交时间和 15:00 截止规则确定净值生效日。
     * 当目标净值尚未公布时先保存金额；公布后自动计算份额，下一已公布净值日进入持仓。
     */
    suspend fun addFundInvestment(code: String, amount: Double) {
        if (code.isBlank()) return

        requirePositiveAmount(amount)

        val rounded = roundCents(amount)

        if (rounded <= 0.0) {
            throw IllegalArgumentException("金额至少为 ¥0.01")
        }

        val now = System.currentTimeMillis()

        // 限额校验、投资记录和唯一账本流水必须在同一事务内，避免快速连点或并发重复入账。
        // 以中国时区的实际提交时间确定净值生效日，绝不使用“最新一条净值”替代。
        val tradeDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }.format(java.util.Date(now))

        database.withTransaction {
            checkFundLimit(code, rounded)
            val id = investmentDao.insert(
                FundInvestment(
                    code = code,
                    amount = rounded,
                    createdAt = now,
                    tradeDate = tradeDateTime,
                    unitNav = null,
                    navDate = null,
                    shares = null,
                    fee = 0.0,
                    isEstimated = false
                )
            )

            val inserted = ledgerDao.insertIgnore(
                FundLedgerTransaction(
                    code = code,
                    sourceKey = "investment:" + id,
                    type = "SUBSCRIPTION",
                    requestDate = tradeDateTime.substring(0, 10),
                    effectiveDate = null,
                    confirmationDate = null,
                    amount = rounded,
                    fee = 0.0,
                    unitNav = null,
                    sharesDelta = 0.0,
                    cashFlow = -rounded,
                    status = "PENDING",
                    source = "new-investment",
                    note = "申购已登记，等待对应交易日净值公布后自动计价"
                )
            )
            check(inserted != -1L) { "申购流水重复，已阻止重复入账" }
            refreshFundActual(code, now)
        }

        recomputeDividendEntitlements(code)
    }

    /**
     * 历史基金投入补录。
     *
     * 输入格式：yyyy-MM-dd HH:mm
     * 15:00 之前按当天净值日；15:00 及以后按下一个自然日。
     * 只有目标日及之后的首个有效净值已经公布才完成计价；未公布时保持待处理。
     */
    suspend fun addHistoricalFundInvestment(
        code: String,
        amount: Double,
        tradeDateTime: String
    ) {
        require(code.matches(Regex("\\d{6}"))) { "基金代码格式无效" }
        requirePositiveAmount(amount)
        val rounded = roundCents(amount)
        require(rounded > 0.0) { "金额至少为 ¥0.01" }

        val inputFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            isLenient = false
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }
        val position = ParsePosition(0)
        val tradeDate = inputFormat.parse(tradeDateTime, position)
        require(
            tradeDate != null &&
                position.index == tradeDateTime.length &&
                inputFormat.format(tradeDate) == tradeDateTime
        ) { "投入时间格式错误，请使用 yyyy-MM-dd HH:mm" }

        val now = System.currentTimeMillis()
        database.withTransaction {
            checkFundLimit(code, rounded)
            val id = investmentDao.insert(
                FundInvestment(
                    code = code,
                    amount = rounded,
                    createdAt = now,
                    tradeDate = tradeDateTime,
                    unitNav = null,
                    navDate = null,
                    shares = null,
                    fee = 0.0,
                    isEstimated = false
                )
            )

            val inserted = ledgerDao.insertIgnore(
                FundLedgerTransaction(
                    code = code,
                    sourceKey = "investment:" + id,
                    type = "SUBSCRIPTION",
                    requestDate = tradeDateTime.substring(0, 10),
                    effectiveDate = null,
                    confirmationDate = null,
                    amount = rounded,
                    fee = 0.0,
                    unitNav = null,
                    sharesDelta = 0.0,
                    cashFlow = -rounded,
                    status = "PENDING",
                    isEstimated = false,
                    source = "historical-backtrace",
                    note = "历史投入已登记，等待对应交易日已公布净值自动计价"
                )
            )
            check(inserted != -1L) { "历史申购流水重复，已阻止重复入账" }
            refreshFundActual(code, now)
        }

        recomputeDividendEntitlements(code)
    }

    /**
     * 用实际已公布净值完成申购计价。
     * 净值公布后即视为应用内申购计价完成，统一写入正式持仓账本；
     * 不再等待基金公司确认单。每笔流水只允许从待处理状态转为 PRICED 一次。
     */
    suspend fun pricePendingFundInvestments(
        code: String,
        rows: List<FundNav>,
        todayChina: String
    ): Int {
        val candidates = investmentDao.getPendingPricing().filter { it.code == code }
        var waitingForPublishedNav = 0
        for (investment in candidates) {
            // 兼容旧流水：旧版可能只写 createdAt，没有 tradeDate。
            // 该时间仍是原始投资记录的时间戳，统一按中国时区还原后参与净值匹配。
            val effectiveDate = runCatching {
                FundTradeDate.effectiveNavDate(investment.tradeDate, investment.createdAt)
            }.getOrNull() ?: continue
            val nav = FundTradeDate.firstPublishedNavOnOrAfter(rows, effectiveDate, todayChina)
            if (nav == null) {
                // 尚无起始日期及之后的已抓取净值：继续等待下一轮同步，不提前估算或错误入账。
                if (effectiveDate <= todayChina) waitingForPublishedNav++
                continue
            }
            database.withTransaction {
                val sourceKeys = listOf(
                    "investment:${investment.id}",
                    "legacy-investment:${investment.id}",
                    "legacy-projection:subscription:${investment.id}",
                    "backup-investment:${investment.id}",
                    "backup-investment:${investment.id}:${investment.createdAt}"
                )
                val linkedRows = sourceKeys.mapNotNull { ledgerDao.findBySourceKey(it) }
                val current = linkedRows.firstOrNull {
                    it.type == "SUBSCRIPTION" &&
                        it.status in setOf("PENDING", "REVIEW_REQUIRED")
                } ?: if (linkedRows.isNotEmpty()) {
                    // 已存在已计价/已确认/已取消流水时绝不覆盖；但旧投资金额没有任何账本关联时，
                    // 不能静默跳过，否则页面会一直显示待核验，即使净值已经存在。
                    return@withTransaction
                } else {
                    val requestDate = investment.tradeDate?.take(10) ?: SimpleDateFormat(
                        "yyyy-MM-dd", Locale.US
                    ).apply {
                        timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
                    }.format(java.util.Date(investment.createdAt))
                    val recovered = FundLedgerTransaction(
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
                    ledgerDao.insertIgnore(recovered)
                    ledgerDao.findBySourceKey(recovered.sourceKey)
                        ?: error("旧投资流水账本自动补建失败：${investment.id}")
                }

                val netAmount = investment.amount - investment.fee
                require(netAmount > 0.0 && netAmount.isFinite()) { "扣除申购费用后的金额无效" }
                val shares = FundLedgerV2Engine.calculateSubscriptionShares(investment.amount, investment.fee, nav.unitNav)
                require(shares > 0.0 && shares.isFinite()) { "按公布净值计算的申购份额无效" }
                val now = System.currentTimeMillis()
                val priced = current.copy(
                    effectiveDate = nav.navDate,
                    confirmationDate = FundTradeDate.firstPublishedNavAfter(rows, nav.navDate, todayChina)?.navDate,
                    amount = investment.amount,
                    fee = investment.fee,
                    unitNav = nav.unitNav,
                    sharesDelta = shares,
                    cashFlow = -investment.amount,
                    status = "PRICED",
                    isEstimated = false,
                    source = "published-nav-pricing",
                    note = "已按实际公布净值自动完成申购计价并纳入持仓",
                    updatedAt = now
                )
                val validation = FundLedgerV2Engine.validate(priced)
                require(validation == null) { validation ?: "申购计价数据无效" }
                ledgerDao.update(priced)
                investmentDao.update(
                    investment.copy(
                        unitNav = nav.unitNav,
                        navDate = nav.navDate,
                        shares = shares,
                        isEstimated = false
                    )
                )
            }
        }
        // 已完成净值计价但尚未到账的份额，在下一条实际公布净值出现后才进入持仓。
        val awaitingShareDate = ledgerDao.getAllForCode(code).filter {
            it.type == "SUBSCRIPTION" && it.status == "PRICED" &&
                !it.isEstimated && it.confirmationDate == null && !it.effectiveDate.isNullOrBlank()
        }
        for (row in awaitingShareDate) {
            val nextNav = FundTradeDate.firstPublishedNavAfter(
                rows, row.effectiveDate!!, todayChina
            ) ?: continue
            database.withTransaction {
                val latest = ledgerDao.findBySourceKey(row.sourceKey) ?: return@withTransaction
                if (latest.status == "PRICED" && latest.confirmationDate == null) {
                    ledgerDao.update(latest.copy(
                        confirmationDate = nextNav.navDate,
                        updatedAt = System.currentTimeMillis(),
                        note = "申购份额已按原申购日净值计价，并于下一已公布净值日进入持仓"
                    ))
                }
            }
        }
        recomputeDividendEntitlements(code)
        return waitingForPublishedNav
    }

    /**
     * 修改基金投资金额.
     *
     * 修改金额会清除旧净值和份额；后续由净值同步任务按原交易时间重新匹配公开净值并计价。
     */
    suspend fun updateFundInvestment(
        item: FundInvestment,
        amount: Double
    ) {
        if (item.code.isBlank()) return
        requirePositiveAmount(amount)
        val rounded = roundCents(amount)
        require(rounded > 0.0) { "金额至少为 ¥0.01" }
        val now = System.currentTimeMillis()
        val sourceKeys = listOf(
            "investment:${item.id}",
            "legacy-investment:${item.id}",
            "legacy-projection:subscription:${item.id}",
            "backup-investment:${item.id}:${item.createdAt}"
        )
        database.withTransaction {
            checkFundLimit(item.code, rounded, excludingId = item.id)
            val ledgerRows = sourceKeys.mapNotNull { ledgerDao.findBySourceKey(it) }
            require(ledgerRows.none { it.status in setOf("PRICED", "CONFIRMED") && !it.isEstimated }) {
                "该笔记录已完成净值计价，不能直接修改；请通过账务调整处理"
            }
            val isPendingNewPurchase = ledgerRows.any {
                it.source == "new-investment" && it.status == "PENDING"
            }
            investmentDao.update(
                item.copy(
                    amount = rounded,
                    unitNav = null,
                    navDate = null,
                    shares = null,
                    fee = 0.0,
                    isEstimated = !isPendingNewPurchase
                )
            )
            ledgerRows.forEach { row ->
                val keepPending = row.source == "new-investment" && row.status == "PENDING"
                ledgerDao.update(
                    row.copy(
                        requestDate = item.tradeDate?.take(10) ?: row.requestDate,
                        effectiveDate = null,
                        confirmationDate = null,
                        amount = rounded,
                        fee = 0.0,
                        unitNav = null,
                        sharesDelta = 0.0,
                        cashFlow = -rounded,
                        status = if (keepPending) "PENDING" else "REVIEW_REQUIRED",
                        isEstimated = !keepPending,
                        source = if (keepPending) row.source else "historical-reset",
                        note = "金额已修改；原净值和份额已清除，等待按对应已公布净值重新计价",
                        updatedAt = now
                    )
                )
            }
        }
        refreshFundActual(item.code, now)
        recomputeDividendEntitlements(item.code)
    }

    suspend fun deleteFundInvestment(item: FundInvestment) {
        val sourceKeys = listOf(
            "investment:${item.id}",
            "legacy-investment:${item.id}",
            "legacy-projection:subscription:${item.id}",
            "backup-investment:${item.id}:${item.createdAt}"
        )
        database.withTransaction {
            val ledgerRows = sourceKeys.mapNotNull { ledgerDao.findBySourceKey(it) }
            require(ledgerRows.none { it.status in setOf("CONFIRMED", "PRICED") && !it.isEstimated }) {
                "该笔记录已完成净值计价，不能直接删除"
            }
            investmentDao.deleteById(item.id)
            ledgerDao.deleteUnconfirmedBySourceKeys(sourceKeys)
        }
        refreshFundActual(item.code, System.currentTimeMillis())
        recomputeDividendEntitlements(item.code)
    }

    /**
     * Recalculate pending dividend entitlement from the actual effective NAV date.
     * Legacy rows without a reliable NAV date are sent for manual review; createdAt is never
     * substituted for a transaction date.
     */
    /**
     * 分红权益按权益登记日之前已经完成计价的份额计算。
     * 待计价或旧数据无法可靠匹配时转人工复核，不使用创建时间推测份额生效日。
     */
    suspend fun recomputeDividendEntitlements(code: String) {
        val transactions = ledgerDao.getAllForCode(code)
        val events = dividendDao.getAllForCode(code)
        events.filter { it.status == "PENDING" || it.status == "REVIEW_REQUIRED" }.forEach { event ->
            val unresolvedBeforeRecordDate = transactions.any { row ->
                if (row.code != code || row.status == "CANCELLED") return@any false
                val requestDate = row.requestDate
                val couldAffectRecordDate = when {
                    requestDate == null -> true
                    requestDate < event.recordDate -> true
                    requestDate > event.recordDate -> row.effectiveDate?.let { it <= event.recordDate } == true
                    else -> row.effectiveDate == null || row.effectiveDate <= event.recordDate
                }
                couldAffectRecordDate && (
                    row.status == "PENDING" ||
                    row.status == "REVIEW_REQUIRED" ||
                    (row.status == "PRICED" && row.confirmationDate == null) ||
                    row.isEstimated ||
                    FundLedgerV2Engine.validate(row) != null
                )
            }

            val eligibleShares = FundLedgerV2Engine.holdingsAt(code, event.recordDate, transactions)
            if (unresolvedBeforeRecordDate || !eligibleShares.isFinite() || eligibleShares < 0.0) {
                dividendDao.markReviewRequired(event.id)
            } else {
                dividendDao.updateEntitlement(
                    event.id,
                    eligibleShares,
                    roundCents(eligibleShares * event.amountPerShare)
                )
            }
        }
    }

    private fun requireIsoDate(value: String, label: String) {
        val parsed = runCatching { java.time.LocalDate.parse(value) }.getOrNull()
        require(parsed != null && parsed.toString() == value) { "$label 格式或日期无效，必须为 yyyy-MM-dd" }
    }

    suspend fun registerFundDividend(
        code: String,
        recordDate: String,
        exDate: String,
        amountPerShare: Double,
        source: String = "Eastmoney/F10"
    ) {
        require(code.matches(Regex("\\d{6}"))) { "基金代码无效" }
        requireIsoDate(recordDate, "权益登记日")
        requireIsoDate(exDate, "除息日")
        require(recordDate <= exDate) { "权益登记日不能晚于除息日" }
        require(amountPerShare > 0.0 && amountPerShare.isFinite()) { "每份分红金额无效" }

        // 唯一键不包含每份分红金额，避免公告修订后同一事件被重复记账。
        val key = "$code|$recordDate"
        database.withTransaction {
            val matches = dividendDao.findByCodeAndRecordDate(code, recordDate)
            require(matches.size <= 1) {
                "历史账本中存在同一权益登记日的多条分红事件，请先人工核对，系统不会继续重复入账"
            }
            val existing = matches.singleOrNull()
            if (existing == null) {
                val inserted = dividendDao.insert(
                    FundDividend(
                        code = code,
                        eventKey = key,
                        recordDate = recordDate,
                        exDate = exDate,
                        amountPerShare = amountPerShare,
                        source = source
                    )
                )
                check(inserted != -1L) { "该分红事件已登记，已阻止重复入账" }
            } else {
                require(existing.status != "CONFIRMED" ||
                    kotlin.math.abs(existing.amountPerShare - amountPerShare) < 1e-10
                ) { "已确认分红的公告金额发生变化，请先人工核对，不能自动覆盖" }
                if (kotlin.math.abs(existing.amountPerShare - amountPerShare) >= 1e-10 ||
                    existing.exDate != exDate
                ) {
                    val changed = dividendDao.updateAnnouncement(
                        existing.id, exDate, amountPerShare, source
                    )
                    check(changed == 1) { "分红事件状态已变化，请刷新后重新核对" }
                }
            }
        }
        recomputeDividendEntitlements(code)
    }

    suspend fun confirmFundDividendReinvestment(
        id: Long,
        confirmationNav: Double,
        confirmedShares: Double,
        reinvestDate: String
    ) {
        require(confirmationNav > 0.0 && confirmationNav.isFinite()) { "再投资确认净值无效" }
        require(confirmedShares > 0.0 && confirmedShares.isFinite()) { "请输入基金公司确认的实际新增份额" }
        requireIsoDate(reinvestDate, "再投资份额确认日期")
        val event = dividendDao.observeAll().first().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到这笔分红记录")
        require(event.status == "PENDING") { "这笔分红尚未通过权益核验，不能确认再投资" }
        val amount = event.dividendAmount ?: throw IllegalArgumentException("尚未计算出分红权益，请先核对登记日持仓")
        require(amount > 0.0 && amount.isFinite()) { "本次登记日没有可确认的分红权益" }
        require(reinvestDate >= event.exDate) { "再投资份额确认日期不能早于除息日" }
        val todayChina = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString()
        require(reinvestDate <= todayChina) { "再投资确认日期不能晚于今天" }

        val ledgerRow = FundLedgerTransaction(
            code = event.code,
            sourceKey = "dividend:${event.id}",
            type = "DIVIDEND_REINVESTMENT",
            requestDate = event.exDate,
            effectiveDate = reinvestDate,
            confirmationDate = reinvestDate,
            amount = amount,
            fee = 0.0,
            unitNav = confirmationNav,
            sharesDelta = confirmedShares,
            cashFlow = 0.0,
            dividendAmount = amount,
            status = "CONFIRMED",
            source = "fund-company-confirmation",
            note = "基金公司红利再投资确认"
        )

        suspend fun persistConfirmation() {
            // 先写入唯一账本流水，再更新分红状态；任一步失败均由事务整体回滚。
            val inserted = ledgerDao.insertIgnore(ledgerRow)
            check(inserted != -1L) { "这笔分红已经存在账本流水，拒绝重复入账，请核对记录" }
            val changed = dividendDao.confirmReinvestment(
                id, confirmationNav, confirmedShares, System.currentTimeMillis(), reinvestDate
            )
            check(changed == 1) { "分红状态已变化，请刷新后核对，未重复入账" }
        }

        database.withTransaction { persistConfirmation() }
        recomputeDividendEntitlements(event.code)
    }

    /**
     * 这是可选的人工校正入口：若用户持有基金公司确认单，可用官方数据覆盖自动计价结果。
     * 普通申购不需要调用此方法，公开净值公布后会由同步任务自动计价。
     */
    suspend fun confirmFundSubscription(
        sourceKey: String,
        effectiveDate: String,
        confirmationDate: String,
        confirmationNav: Double,
        confirmedShares: Double
    ) {
        requireIsoDate(effectiveDate, "份额生效日期")
        requireIsoDate(confirmationDate, "确认日期")
        require(confirmationNav > 0.0 && confirmationNav.isFinite()) { "实际确认净值无效" }
        require(confirmedShares > 0.0 && confirmedShares.isFinite()) { "实际确认份额无效" }
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString()
        require(effectiveDate <= today && confirmationDate <= today) { "确认日期不能晚于今天" }
        require(confirmationDate >= effectiveDate) { "确认日期不能早于份额生效日期" }

        val row = ledgerDao.findBySourceKey(sourceKey) ?: throw IllegalArgumentException("找不到申购流水")
        val historicalReview = row.type == "SUBSCRIPTION" &&
            row.status == "REVIEW_REQUIRED" &&
            row.isEstimated &&
            row.source in setOf("historical-backtrace", "historical-reset", "legacy-migration", "legacy-projection", "legacy-backup")
        val normalPending = row.type == "SUBSCRIPTION" && row.status in setOf("PENDING", "PRICED") && !row.isEstimated
        require(normalPending || historicalReview) {
            "该流水不是可确认的待申购或历史待核验记录"
        }
        require(effectiveDate >= (row.requestDate ?: effectiveDate)) { "份额生效日期不能早于申购申请日" }

        val updated = row.copy(
            effectiveDate = effectiveDate,
            confirmationDate = confirmationDate,
            unitNav = confirmationNav,
            sharesDelta = confirmedShares,
            status = "CONFIRMED",
            isEstimated = false,
            source = "fund-company-confirmation",
            updatedAt = System.currentTimeMillis(),
            note = if (historicalReview) "历史补录已依据基金公司实际确认资料重新核验" else "已录入基金公司实际确认数据"
        )
        val validation = FundLedgerV2Engine.validate(updated)
        require(validation == null) { validation ?: "申购确认数据无效" }

        suspend fun persistConfirmation() {
            val latest = ledgerDao.findBySourceKey(sourceKey)
                ?: throw IllegalArgumentException("申购流水已不存在")
            require(latest.status == row.status && latest.isEstimated == row.isEstimated) {
                "申购流水状态已变化，请刷新后重新核对"
            }
            ledgerDao.update(updated)
            val investmentId = if (sourceKey.startsWith("backup-investment:")) {
                sourceKey.split(':').getOrNull(1)?.toLongOrNull()
            } else {
                sourceKey.substringAfterLast(':').toLongOrNull()
            }
            if (investmentId != null) {
                val investment = investmentDao.getAllForCode(row.code).firstOrNull { it.id == investmentId }
                if (investment != null) {
                    investmentDao.update(
                        investment.copy(
                            unitNav = confirmationNav,
                            navDate = effectiveDate,
                            shares = confirmedShares,
                            fee = 0.0,
                            isEstimated = false
                        )
                    )
                }
            }
        }

        database.withTransaction { persistConfirmation() }
        recomputeDividendEntitlements(row.code)
    }

    suspend fun sweepExpired(now: Long = System.currentTimeMillis()) {
        dao.findExpired(now).forEach {
            dao.updateStatus(
                it.id,
                CouponStatus.EXPIRED.name,
                null,
                now
            )
        }
    }

    suspend fun clearAll() {
        database.withTransaction {
            dao.deleteAll()
            manualDao.deleteAll()
            fundDao.deleteAll()
            actualDao.deleteAll()
            investmentDao.deleteAll()
            dividendDao.deleteAll()
            ledgerDao.deleteAll()
        }
        ImageStore.clearAll(context)
    }

    /**
     * 导出全部数据。
     * 包含历史投资日期、净值、份额、费用和估算标记。
     */
    suspend fun exportJson(): String {
        val root = JSONObject()

        root.put("app", "coupon-manager")
        root.put("formatVersion", 5)
        root.put("exportedAt", System.currentTimeMillis())

        val images = JSONObject()
        val couponArray = JSONArray()

        dao.getAll().forEach { coupon ->
            val obj = JSONObject()

            obj.put("id", coupon.id)
            obj.put("platform", coupon.platform)
            obj.put("title", coupon.title)
            obj.put("amount", coupon.amount)
            obj.put("threshold", coupon.threshold)
            obj.put("expireAt", coupon.expireAt ?: JSONObject.NULL)
            obj.put("status", coupon.status)
            obj.put("imagePath", coupon.imagePath ?: JSONObject.NULL)
            obj.put("note", coupon.note)
            obj.put("ocrText", coupon.ocrText)
            obj.put("createdAt", coupon.createdAt)
            obj.put("updatedAt", coupon.updatedAt)
            obj.put("usedAt", coupon.usedAt ?: JSONObject.NULL)

            couponArray.put(obj)

            val path = coupon.imagePath

            if (!path.isNullOrBlank()) {
                val file = File(path)

                if (file.exists()) {
                    runCatching {
                        images.put(
                            path,
                            Base64.encodeToString(
                                file.readBytes(),
                                Base64.NO_WRAP
                            )
                        )
                    }
                }
            }
        }

        root.put("coupons", couponArray)
        root.put("images", images)

        val manualArray = JSONArray()

        manualDao.getAll().forEach { item ->
            manualArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("amount", item.amount)
                    .put("note", item.note)
                    .put("createdAt", item.createdAt)
            )
        }

        root.put("manualSavings", manualArray)

        root.put(
            "fundSettings",
            JSONObject().put(
                "baseline",
                fundDao.get()?.baseline ?: 0.0
            )
        )

        val actualArray = JSONArray()

        actualDao.getAll().forEach { item ->
            actualArray.put(
                JSONObject()
                    .put("code", item.code)
                    .put("amount", item.amount)
                    .put("updatedAt", item.updatedAt)
            )
        }

        root.put("fundActuals", actualArray)

        val investmentArray = JSONArray()

        investmentDao.getAll().forEach { item ->
            investmentArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("code", item.code)
                    .put("amount", item.amount)
                    .put("createdAt", item.createdAt)
                    .put("tradeDate", item.tradeDate ?: JSONObject.NULL)
                    .put("unitNav", item.unitNav ?: JSONObject.NULL)
                    .put("navDate", item.navDate ?: JSONObject.NULL)
                    .put("shares", item.shares ?: JSONObject.NULL)
                    .put("fee", item.fee)
                    .put("isEstimated", item.isEstimated)
            )
        }

        root.put("fundInvestments", investmentArray)

        val dividendArray = JSONArray()
        dividendDao.observeAll().first().forEach { item ->
            dividendArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("code", item.code)
                    .put("eventKey", item.eventKey)
                    .put("recordDate", item.recordDate)
                    .put("exDate", item.exDate)
                    .put("amountPerShare", item.amountPerShare)
                    .put("eligibleShares", item.eligibleShares ?: JSONObject.NULL)
                    .put("dividendAmount", item.dividendAmount ?: JSONObject.NULL)
                    .put("reinvestNav", item.reinvestNav ?: JSONObject.NULL)
                    .put("reinvestShares", item.reinvestShares ?: JSONObject.NULL)
                    .put("status", item.status)
                    .put("source", item.source)
                    .put("createdAt", item.createdAt)
                    .put("confirmedAt", item.confirmedAt ?: JSONObject.NULL)
                    .put("reinvestDate", item.reinvestDate ?: JSONObject.NULL)
            )
        }
        root.put("fundDividends", dividendArray)

        val ledgerArray = JSONArray()
        ledgerDao.observeAll().first().forEach { item ->
            ledgerArray.put(
                JSONObject()
                    .put("id", item.id)
                    .put("code", item.code)
                    .put("sourceKey", item.sourceKey)
                    .put("type", item.type)
                    .put("requestDate", item.requestDate ?: JSONObject.NULL)
                    .put("effectiveDate", item.effectiveDate ?: JSONObject.NULL)
                    .put("confirmationDate", item.confirmationDate ?: JSONObject.NULL)
                    .put("amount", item.amount)
                    .put("fee", item.fee)
                    .put("unitNav", item.unitNav ?: JSONObject.NULL)
                    .put("sharesDelta", item.sharesDelta)
                    .put("cashFlow", item.cashFlow)
                    .put("dividendAmount", item.dividendAmount)
                    .put("status", item.status)
                    .put("isEstimated", item.isEstimated)
                    .put("source", item.source)
                    .put("note", item.note)
                    .put("createdAt", item.createdAt)
                    .put("updatedAt", item.updatedAt)
            )
        }
        root.put("fundLedgerTransactions", ledgerArray)

        return root.toString(2)
    }

    /**
     * 导入备份。
     * 兼容旧版 formatVersion 1。
     */
    suspend fun importJson(json: String): ImportResult {
        val root = try {
            JSONObject(json)
        } catch (t: Throwable) {
            throw IllegalArgumentException("备份文件不是有效的 JSON")
        }

        if (root.optString("app") != "coupon-manager") {
            throw IllegalArgumentException("不是优惠券管家的备份文件")
        }

        val format = root.optInt("formatVersion", 1)

        if (format > 5) {
            throw IllegalArgumentException(
                "备份文件版本过新，请升级 App 后再导入"
            )
        }

        val coupons = mutableListOf<Coupon>()
        val couponArray = root.optJSONArray("coupons") ?: JSONArray()

        for (i in 0 until couponArray.length()) {
            val o = couponArray.optJSONObject(i) ?: continue

            coupons += Coupon(
                id = o.optLong("id", 0L),
                platform = o.optString("platform", ""),
                title = o.optString("title", ""),
                amount = o.optDouble("amount", 0.0),
                threshold = o.optDouble("threshold", 0.0),
                expireAt = if (o.isNull("expireAt")) null else o.optLong("expireAt"),
                status = CouponStatus.from(
                    o.optString("status", CouponStatus.UNUSED.name)
                ).name,
                imagePath = if (o.isNull("imagePath")) {
                    null
                } else {
                    o.optString("imagePath").takeIf { it.isNotBlank() }
                },
                note = o.optString("note", ""),
                ocrText = o.optString("ocrText", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                usedAt = if (o.isNull("usedAt")) null else o.optLong("usedAt")
            )
        }

        val manualSavings = mutableListOf<ManualSaving>()
        val manualArray = root.optJSONArray("manualSavings") ?: JSONArray()

        for (i in 0 until manualArray.length()) {
            val o = manualArray.optJSONObject(i) ?: continue

            manualSavings += ManualSaving(
                id = o.optLong("id", 0L),
                amount = o.optDouble("amount", 0.0),
                note = o.optString("note", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis())
            )
        }

        val actuals = mutableListOf<FundActual>()
        val actualArray = root.optJSONArray("fundActuals") ?: JSONArray()

        for (i in 0 until actualArray.length()) {
            val o = actualArray.optJSONObject(i) ?: continue
            val code = o.optString("code", "")

            if (code.isNotBlank()) {
                actuals += FundActual(
                    code = code,
                    amount = o.optDouble("amount", 0.0),
                    updatedAt = o.optLong(
                        "updatedAt",
                        System.currentTimeMillis()
                    )
                )
            }
        }

        val investments = mutableListOf<FundInvestment>()
        val investmentArray = root.optJSONArray("fundInvestments") ?: JSONArray()

        for (i in 0 until investmentArray.length()) {
            val o = investmentArray.optJSONObject(i) ?: continue

            val code = o.optString("code", "")
            val amount = o.optDouble("amount", 0.0)

            if (code.isNotBlank() && amount > 0.0) {
                investments += FundInvestment(
                    id = o.optLong("id", 0L),
                    code = code,
                    amount = amount,
                    createdAt = o.optLong(
                        "createdAt",
                        System.currentTimeMillis()
                    ),
                    tradeDate = if (o.isNull("tradeDate")) {
                        null
                    } else {
                        o.optString("tradeDate").takeIf { it.isNotBlank() }
                    },
                    // fund_investments is a legacy display/history table, not the source of truth.
                    // Rebuild its derived basis from the ledger after import; keep only amount/time.
                    unitNav = null,
                    navDate = null,
                    shares = null,
                    fee = 0.0,
                    isEstimated = true
                )
            }
        }

        if (investments.isEmpty() && actuals.any { it.amount > 0.0 }) {
            actuals.filter { it.amount > 0.0 }.forEach { item ->
                investments += FundInvestment(
                    code = item.code,
                    amount = item.amount,
                    createdAt = item.updatedAt
                )
            }
        }

        val dividends = mutableListOf<FundDividend>()
        val dividendArray = root.optJSONArray("fundDividends") ?: JSONArray()
        for (i in 0 until dividendArray.length()) {
            val o = dividendArray.optJSONObject(i) ?: continue
            val code = o.optString("code", "")
            val eventKey = o.optString("eventKey", "")
            val recordDate = o.optString("recordDate", "")
            val exDate = o.optString("exDate", "")
            val perShare = o.optDouble("amountPerShare", 0.0)
            if (code.matches(Regex("\\d{6}")) && eventKey.isNotBlank() &&
                recordDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                exDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                perShare > 0.0 && perShare.isFinite()
            ) {
                dividends += FundDividend(
                    id = o.optLong("id", 0L),
                    code = code,
                    eventKey = eventKey,
                    recordDate = recordDate,
                    exDate = exDate,
                    amountPerShare = perShare,
                    eligibleShares = if (o.isNull("eligibleShares")) null else o.optDouble("eligibleShares"),
                    dividendAmount = if (o.isNull("dividendAmount")) null else o.optDouble("dividendAmount"),
                    reinvestNav = if (o.isNull("reinvestNav")) null else o.optDouble("reinvestNav"),
                    reinvestShares = if (o.isNull("reinvestShares")) null else o.optDouble("reinvestShares"),
                    status = o.optString("status", "PENDING"),
                    source = o.optString("source", "backup"),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    confirmedAt = if (o.isNull("confirmedAt")) null else o.optLong("confirmedAt"),
                    reinvestDate = if (o.isNull("reinvestDate")) null else o.optString("reinvestDate")
                )
            }
        }

        val ledgerTransactions = mutableListOf<FundLedgerTransaction>()
        val ledgerArray = root.optJSONArray("fundLedgerTransactions") ?: JSONArray()
        val importedSourceKeys = mutableSetOf<String>()
        val importedLedgerIds = mutableSetOf<Long>()
        for (i in 0 until ledgerArray.length()) {
            val o = ledgerArray.optJSONObject(i)
                ?: throw IllegalArgumentException("第 ${i + 1} 笔基金流水不是有效对象")
            val code = o.optString("code", "").trim()
            val sourceKey = o.optString("sourceKey", "").trim()
            val type = o.optString("type", "").trim()
            if (code.isBlank() || sourceKey.isBlank() || type.isBlank()) {
                throw IllegalArgumentException("第 ${i + 1} 笔基金流水缺少基金代码、唯一标识或流水类型")
            }
            val id = o.optLong("id", 0L)
            if (id < 0L || (id > 0L && !importedLedgerIds.add(id))) {
                throw IllegalArgumentException("基金流水存在重复或无效的记录编号：$id")
            }
            if (!importedSourceKeys.add(sourceKey)) {
                throw IllegalArgumentException("基金流水唯一标识重复：$sourceKey")
            }
            fun nullableDate(name: String): String? =
                if (o.isNull(name)) null else o.optString(name).takeIf { it.isNotBlank() }

            val source = o.optString("source", "backup")
            val isLegacySubscription = type == "SUBSCRIPTION" && (
                source in setOf("legacy-migration", "historical-backtrace", "legacy-projection", "legacy-backup", "historical-reset") ||
                    sourceKey.startsWith("legacy-investment:") ||
                    sourceKey.startsWith("legacy-projection:subscription:") ||
                    sourceKey.startsWith("backup-investment:")
                )
            // formatVersion <= 4 predates the corrected NAV-sequence pricing rules.
            // Do not re-import old automatically priced shares as trusted holdings.
            val isUntrustedOldAutoPricing = format <= 4 &&
                type == "SUBSCRIPTION" &&
                source == "published-nav-pricing" &&
                o.optString("status") == "PRICED"
            val resetSubscription = isLegacySubscription || isUntrustedOldAutoPricing
            val transaction = FundLedgerTransaction(
                id = id,
                code = code,
                sourceKey = sourceKey,
                type = type,
                requestDate = nullableDate("requestDate"),
                effectiveDate = if (resetSubscription) null else nullableDate("effectiveDate"),
                confirmationDate = if (resetSubscription) null else nullableDate("confirmationDate"),
                amount = o.optDouble("amount", 0.0),
                fee = if (resetSubscription) 0.0 else o.optDouble("fee", 0.0),
                unitNav = if (resetSubscription || o.isNull("unitNav")) null else o.optDouble("unitNav"),
                sharesDelta = if (resetSubscription) 0.0 else o.optDouble("sharesDelta", 0.0),
                cashFlow = o.optDouble("cashFlow", 0.0),
                dividendAmount = o.optDouble("dividendAmount", 0.0),
                status = if (resetSubscription) "REVIEW_REQUIRED" else o.optString("status", "REVIEW_REQUIRED"),
                isEstimated = if (resetSubscription) true else o.optBoolean("isEstimated", true),
                source = if (resetSubscription) "historical-reset" else source,
                note = if (resetSubscription) "旧备份自动计价数据不再视为已核验；保留金额和申请时间，按净值序列重新计价" else o.optString("note", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
            )
            val validationError = FundLedgerV2Engine.validate(transaction)
            if (validationError != null) {
                throw IllegalArgumentException("基金流水 $sourceKey 校验失败：$validationError")
            }
            ledgerTransactions += transaction
        }

        // 旧备份没有统一账务流水时，保守重建为待核验估算，不伪造真实份额确认。
        if (ledgerTransactions.isEmpty()) {
            investments.forEach { item ->
                ledgerTransactions += FundLedgerTransaction(
                    code = item.code,
                    sourceKey = "backup-investment:${item.id}:${item.createdAt}",
                    type = "SUBSCRIPTION",
                    requestDate = item.tradeDate?.take(10),
                    effectiveDate = null,
                    confirmationDate = null,
                    amount = item.amount,
                    fee = 0.0,
                    unitNav = null,
                    sharesDelta = 0.0,
                    cashFlow = -item.amount,
                    status = "REVIEW_REQUIRED",
                    isEstimated = true,
                    source = "legacy-backup",
                    note = "旧备份迁移；待核验实际份额确认"
                )
            }
            dividends.filter { it.status == "CONFIRMED" }.forEach { item ->
                val valid = !item.reinvestDate.isNullOrBlank() &&
                    (item.reinvestNav ?: 0.0) > 0.0 && (item.reinvestShares ?: 0.0) > 0.0
                ledgerTransactions += FundLedgerTransaction(
                    code = item.code,
                    sourceKey = "backup-dividend:${item.id}:${item.eventKey}",
                    type = "DIVIDEND_REINVESTMENT",
                    requestDate = item.exDate,
                    effectiveDate = item.reinvestDate,
                    confirmationDate = item.reinvestDate,
                    amount = item.dividendAmount ?: 0.0,
                    unitNav = item.reinvestNav,
                    sharesDelta = item.reinvestShares ?: 0.0,
                    cashFlow = 0.0,
                    dividendAmount = item.dividendAmount ?: 0.0,
                    status = if (valid) "CONFIRMED" else "REVIEW_REQUIRED",
                    source = "legacy-backup",
                    note = "旧备份分红迁移"
                )
            }
        }

        // 导入后以统一账本恢复派生份额，避免 PRICED 流水与旧投资表显示状态不一致。
        for (index in investments.indices) {
            val item = investments[index]
            val keys = setOf(
                "investment:${item.id}",
                "legacy-investment:${item.id}",
                "legacy-projection:subscription:${item.id}",
                "backup-investment:${item.id}:${item.createdAt}"
            )
            val ledger = ledgerTransactions.firstOrNull { it.sourceKey in keys } ?: continue
            val priced = ledger.status in setOf("PRICED", "CONFIRMED") && !ledger.isEstimated
            investments[index] = item.copy(
                unitNav = ledger.unitNav.takeIf { priced },
                navDate = ledger.effectiveDate.takeIf { priced },
                shares = ledger.sharesDelta.takeIf { priced },
                fee = ledger.fee,
                isEstimated = ledger.isEstimated
            )
        }

        val baseline = root.optJSONObject("fundSettings")
            ?.optDouble("baseline", 0.0) ?: 0.0

        val referencedImagePaths = coupons.mapNotNull { it.imagePath }.toSet()
        val imageBytes = mutableMapOf<String, ByteArray>()

        root.optJSONObject("images")?.let { images ->
            val keys = images.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                if (key !in referencedImagePaths) continue
                val encoded = images.optString(key, "")
                if (encoded.isNotBlank()) {
                    imageBytes[key] = try {
                        Base64.decode(encoded, Base64.DEFAULT)
                    } catch (t: Throwable) {
                        throw IllegalArgumentException("备份图片数据损坏：$key", t)
                    }
                }
            }
        }

        // Keep existing images until the database transaction commits. New files use
        // unique names, so a failed import can delete only its staged files.
        val oldImagePaths = dao.getAll().mapNotNull { it.imagePath }.toSet()
        val restoredPaths = mutableMapOf<String, String>()
        try {
            imageBytes.forEach { (oldPath, bytes) ->
                restoredPaths[oldPath] = ImageStore.restoreBackupBytes(context, bytes)
            }

            database.withTransaction {
                dao.deleteAll()
                manualDao.deleteAll()
                fundDao.deleteAll()
                actualDao.deleteAll()
                investmentDao.deleteAll()
                dividendDao.deleteAll()
                ledgerDao.deleteAll()

                dao.insertAll(
                    coupons.map { coupon ->
                        coupon.copy(
                            imagePath = coupon.imagePath?.let { restoredPaths[it] }
                        )
                    }
                )
                manualDao.insertAll(manualSavings)
                fundDao.upsert(FundSettings(id = 1, baseline = baseline))
                actualDao.insertAll(actuals)
                investmentDao.insertAll(investments)
                dividendDao.insertAll(dividends)
                ledgerDao.insertAll(ledgerTransactions)

                // Imported legacy pricing can change shares eligible on historical record dates.
                // Recalculate pending/review events before exposing the restored ledger.
                (ledgerTransactions.map { it.code } + dividends.map { it.code })
                    .distinct()
                    .forEach { importedCode -> recomputeDividendEntitlements(importedCode) }
            }
        } catch (t: Throwable) {
            restoredPaths.values.forEach(ImageStore::delete)
            throw t
        }

        // The new database is now committed; only now remove images from the old backup.
        val retainedPaths = restoredPaths.values.toSet()
        oldImagePaths.filterNot { it in retainedPaths }.forEach(ImageStore::delete)

        return ImportResult(
            coupons = coupons.size,
            manualSavings = manualSavings.size,
            fundActuals = actuals.size,
            fundInvestments = investments.size
        )
    }
}
