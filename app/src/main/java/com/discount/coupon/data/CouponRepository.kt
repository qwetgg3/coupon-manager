
package com.discount.coupon.data

import android.content.Context
import android.util.Base64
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
     * 当目标净值尚未公布时先保存金额，待后续同步到正确净值后再确认份额。
     */
    suspend fun addFundInvestment(code: String, amount: Double) {
        if (code.isBlank()) return

        requirePositiveAmount(amount)

        val rounded = roundCents(amount)

        if (rounded <= 0.0) {
            throw IllegalArgumentException("金额至少为 ¥0.01")
        }

        checkFundLimit(code, rounded)

        val now = System.currentTimeMillis()

        // 以中国时区的实际提交时间确定净值生效日，绝不使用“最新一条净值”替代。
        val tradeDateTime = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }.format(java.util.Date(now))
        val effectiveDate = FundTradeDate.effectiveNavDate(tradeDateTime)

        val nav = runCatching {
            TiantianFundClient().historyOnOrAfter(code, effectiveDate)
        }.getOrNull()?.takeIf { candidate ->
            candidate.unitNav > 0.0 &&
                candidate.unitNav.isFinite() &&
                // 工作日没有精确净值时，可能只是 T 日净值尚未公布，不能误拿 T+1。
                (candidate.navDate == effectiveDate || FundTradeDate.isWeekend(effectiveDate))
        }

        val shares = nav?.let { rounded / it.unitNav }?.takeIf {
            it > 0.0 && it.isFinite()
        }

        // 当日净值尚未公布时先保存申购时间和金额，份额留空，待净值同步后再确认。
        val investmentId = investmentDao.insert(
            FundInvestment(
                code = code,
                amount = rounded,
                createdAt = now,
                tradeDate = tradeDateTime,
                unitNav = nav?.unitNav,
                navDate = nav?.navDate,
                shares = shares,
                fee = 0.0,
                isEstimated = false
            )
        )

        ledgerDao.insertIgnore(
            FundLedgerTransaction(
                code = code,
                sourceKey = "investment:$investmentId",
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
                note = "申购已登记，等待基金公司实际份额确认"
            )
        )

        refreshFundActual(code, now)
        recomputeDividendEntitlements(code)
    }

    /**
     * 历史基金投入补录。
     *
     * 输入格式：yyyy-MM-dd HH:mm
     * 15:00 之前按当天净值日；15:00 及以后按下一个自然日。
     * 只有目标日净值已公布才确认；周末可顺延，工作日缺少净值时不擅自使用后一天。
     *
     * 历史记录自动标记为估算记录。
     */
    suspend fun addHistoricalFundInvestment(
        code: String,
        amount: Double,
        tradeDateTime: String
    ) {
        if (code.isBlank()) {
            throw IllegalArgumentException("基金代码不能为空")
        }

        requirePositiveAmount(amount)

        val rounded = roundCents(amount)

        if (rounded <= 0.0) {
            throw IllegalArgumentException("金额至少为 ¥0.01")
        }

        val inputFormat = SimpleDateFormat(
            "yyyy-MM-dd HH:mm",
            Locale.US
        ).apply {
            isLenient = false
        }

        val position = ParsePosition(0)
        val tradeDate = inputFormat.parse(tradeDateTime, position)

        if (
            tradeDate == null ||
            position.index != tradeDateTime.length ||
            inputFormat.format(tradeDate) != tradeDateTime
        ) {
            throw IllegalArgumentException(
                "投入时间格式错误，请使用 yyyy-MM-dd HH:mm"
            )
        }

        // 与普通申购共用同一套中国时区 T 日 15:00 规则。
        val lookupDate = FundTradeDate.effectiveNavDate(tradeDateTime)

        checkFundLimit(code, rounded)

        val nav = TiantianFundClient().historyOnOrAfter(
            code = code,
            date = lookupDate
        )?.takeIf { candidate ->
            candidate.navDate == lookupDate || FundTradeDate.isWeekend(lookupDate)
        } ?: throw IllegalArgumentException(
            "目标净值日尚未公布或无法核实。系统不会擅自使用下一交易日净值，请在净值公布后重试"
        )

        // 默认无申购费；以后可以根据实际费用扩展。
        val fee = 0.0
        val shares = (rounded - fee) / nav.unitNav

        if (shares <= 0.0 || shares.isNaN() || shares.isInfinite()) {
            throw IllegalArgumentException("历史份额计算失败")
        }

        val now = System.currentTimeMillis()

        val investmentId = investmentDao.insert(
            FundInvestment(
                code = code,
                amount = rounded,
                createdAt = now,
                tradeDate = tradeDateTime,
                unitNav = nav.unitNav,
                navDate = nav.navDate,
                shares = shares,
                fee = fee,
                isEstimated = true
            )
        )

        ledgerDao.insertIgnore(
            FundLedgerTransaction(
                code = code,
                sourceKey = "investment:$investmentId",
                type = "SUBSCRIPTION",
                requestDate = tradeDateTime.substring(0, 10),
                effectiveDate = null,
                confirmationDate = null,
                amount = rounded,
                fee = fee,
                unitNav = nav.unitNav,
                sharesDelta = shares,
                cashFlow = -rounded,
                status = "REVIEW_REQUIRED",
                isEstimated = true,
                source = "historical-backtrace",
                note = "历史补录份额仅为估算，不计入真实确认持仓"
            )
        )

        refreshFundActual(code, now)
        recomputeDividendEntitlements(code)
    }

    /**
     * 修改基金投资金额。
     *
     * 如果原记录有有效单位净值，则按新金额重新估算份额。
     * 如果旧记录没有有效单位净值，则保留原有份额数据，
     * 不凭空生成份额。
     */
    suspend fun updateFundInvestment(
        item: FundInvestment,
        amount: Double
    ) {
        if (item.code.isBlank()) return

        requirePositiveAmount(amount)

        val rounded = roundCents(amount)

        if (rounded <= 0.0) {
            throw IllegalArgumentException("金额至少为 ¥0.01")
        }

        checkFundLimit(
            item.code,
            rounded,
            excludingId = item.id
        )

        val now = System.currentTimeMillis()

        val validNav = item.unitNav?.takeIf {
            it > 0.0 && it.isFinite()
        }

        val updatedShares = validNav?.let {
            (rounded - item.fee.coerceAtLeast(0.0)) / it
        }?.takeIf {
            it > 0.0 && it.isFinite()
        }

        investmentDao.update(
            item.copy(
                amount = rounded,
                shares = if (validNav != null) {
                    updatedShares
                } else {
                    item.shares
                }
            )
        )

        refreshFundActual(item.code, now)
        recomputeDividendEntitlements(item.code)
    }

    suspend fun deleteFundInvestment(item: FundInvestment) {
        investmentDao.deleteById(item.id)
        refreshFundActual(
            item.code,
            System.currentTimeMillis()
        )
        recomputeDividendEntitlements(item.code)
    }


    /**
     * Recalculate pending dividend entitlement from the actual effective NAV date.
     * Legacy rows without a reliable NAV date are sent for manual review; createdAt is never
     * substituted for a transaction date.
     */
    suspend fun recomputeDividendEntitlements(code: String) {
        val investments = investmentDao.getAllForCode(code)
        val navRows = navDao.history(code).sortedBy { it.navDate }
        val dividendEvents = dividendDao.getAllForCode(code)
        dividendEvents
            .filter { it.status == "PENDING" || it.status == "REVIEW_REQUIRED" }
            .forEach { event ->
                var unverifiable = false
                var eligibleShares = 0.0

                // 只核验登记日当日及之前可能参与分红的记录。
                // 登记日之后的未确认申购不能污染本次权益计算。
                investments.forEach { item ->
                    val navDate = item.navDate
                    if (navDate == null) {
                        val effectiveDate = item.tradeDate?.let { trade ->
                            runCatching { FundTradeDate.effectiveNavDate(trade) }.getOrNull()
                        }
                        if (effectiveDate == null || effectiveDate <= event.recordDate) {
                            // 无法确定适用净值日/份额确认日，不能擅自推断登记日权益。
                            unverifiable = true
                        }
                    } else if (navDate < event.recordDate) {
                        // 用净值历史定位申购净值日后的下一个开放日，作为 T+1 份额确认日。
                        // 缺少后续净值数据时不猜测，转人工核验。
                        val confirmDate = navRows.firstOrNull { it.navDate > navDate }?.navDate
                        val shares = item.shares
                        if (confirmDate == null) {
                            unverifiable = true
                        } else if (confirmDate <= event.recordDate) {
                            if (shares == null || !shares.isFinite() || shares <= 0.0) {
                                unverifiable = true
                            } else {
                                eligibleShares += shares
                            }
                        }
                    }
                }

                // 之前已确认的红利再投资，只有在实际再投资确认日期不晚于本次登记日时，
                // 才能计入本次权益份额。旧数据缺少确认日期时保守转人工核验。
                dividendEvents.filter { it.status == "CONFIRMED" && it.id != event.id }.forEach { prior ->
                    if (prior.exDate <= event.recordDate) {
                        val reinvestDate = prior.reinvestDate
                        val reinvestShares = prior.reinvestShares
                        if (reinvestDate.isNullOrBlank() ||
                            reinvestShares == null || !reinvestShares.isFinite() ||
                            reinvestShares <= 0.0
                        ) {
                            unverifiable = true
                        } else if (reinvestDate <= event.recordDate) {
                            eligibleShares += reinvestShares
                        }
                    }
                }

                if (unverifiable || !eligibleShares.isFinite()) {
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

    suspend fun registerFundDividend(
        code: String,
        recordDate: String,
        exDate: String,
        amountPerShare: Double,
        source: String = "Eastmoney/F10"
    ) {
        require(code.matches(Regex("\\d{6}"))) { "基金代码无效" }
        require(recordDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && exDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "分红日期格式无效" }
        require(recordDate <= exDate) { "权益登记日不能晚于除息日" }
        require(amountPerShare > 0.0 && amountPerShare.isFinite()) { "每份分红金额无效" }
        val key = code + "|" + recordDate + "|" + amountPerShare.toString()
        dividendDao.insert(
            FundDividend(
                code = code,
                eventKey = key,
                recordDate = recordDate,
                exDate = exDate,
                amountPerShare = amountPerShare,
                source = source
            )
        )
        recomputeDividendEntitlements(code)
    }

    suspend fun confirmFundDividendReinvestment(id: Long, confirmationNav: Double, confirmedShares: Double, reinvestDate: String) {
        require(confirmationNav > 0.0 && confirmationNav.isFinite()) { "再投资确认净值无效" }
        require(confirmedShares > 0.0 && confirmedShares.isFinite()) { "请输入基金公司确认的实际新增份额" }
        require(reinvestDate.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) { "请输入实际份额确认日期，格式 yyyy-MM-dd" }
        val event = dividendDao.observeAll().first().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("找不到这笔分红记录")
        require(event.status == "PENDING") { "这笔分红尚未通过权益核验，不能确认再投资" }
        val amount = event.dividendAmount ?: throw IllegalArgumentException("尚未计算出分红权益，请先核对登记日持仓")
        require(amount > 0.0 && amount.isFinite()) { "本次登记日没有可确认的分红权益" }
        require(reinvestDate >= event.exDate) { "再投资份额确认日期不能早于除息日" }
        val todayChina = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }.format(java.util.Date())
        require(reinvestDate <= todayChina) { "再投资确认日期不能晚于今天" }
        val confirmedAt = System.currentTimeMillis()
        val changed = dividendDao.confirmReinvestment(
            id, confirmationNav, confirmedShares, confirmedAt, reinvestDate
        )
        check(changed == 1) { "分红状态已变化，请刷新后核对，未重复入账" }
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
        val inserted = ledgerDao.insertIgnore(ledgerRow)
        check(inserted != -1L || ledgerDao.findBySourceKey("dividend:${event.id}") != null) {
            "分红账务流水写入失败，请核对后重试"
        }
        recomputeDividendEntitlements(event.code)
    }

    /**
     * 只有取得基金公司实际确认净值、确认日期和确认份额后，才将待确认申购转为真实持仓。
     * 不允许以 T+1 净值推算值代替基金公司确认结果。
     */
    suspend fun confirmFundSubscription(
        sourceKey: String,
        effectiveDate: String,
        confirmationDate: String,
        confirmationNav: Double,
        confirmedShares: Double
    ) {
        fun validDate(value: String): Boolean =
            runCatching {
                val parsed = java.time.LocalDate.parse(value)
                parsed.toString() == value
            }.getOrDefault(false)

        require(validDate(effectiveDate) && validDate(confirmationDate)) { "确认日期格式必须为 yyyy-MM-dd" }
        require(confirmationNav > 0.0 && confirmationNav.isFinite()) { "实际确认净值无效" }
        require(confirmedShares > 0.0 && confirmedShares.isFinite()) { "实际确认份额无效" }
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("Asia/Shanghai")
        }.format(java.util.Date())
        require(effectiveDate <= today && confirmationDate <= today) { "确认日期不能晚于今天" }
        require(confirmationDate >= effectiveDate) { "确认日期不能早于份额生效日期" }

        val row = ledgerDao.findBySourceKey(sourceKey) ?: throw IllegalArgumentException("找不到待确认申购流水")
        require(row.type == "SUBSCRIPTION" && row.status == "PENDING" && !row.isEstimated) {
            "该流水不是可确认的待申购记录"
        }
        require(effectiveDate >= (row.requestDate ?: effectiveDate)) { "份额生效日期不能早于申购申请日" }

        val updated = row.copy(
            effectiveDate = effectiveDate,
            confirmationDate = confirmationDate,
            unitNav = confirmationNav,
            sharesDelta = confirmedShares,
            status = "CONFIRMED",
            updatedAt = System.currentTimeMillis(),
            note = "已录入基金公司实际确认数据"
        )
        val validation = FundLedgerV2Engine.validate(updated)
        require(validation == null) { validation ?: "申购确认数据无效" }
        ledgerDao.update(updated)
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
        dao.deleteAll()
        manualDao.deleteAll()
        fundDao.deleteAll()
        actualDao.deleteAll()
        investmentDao.deleteAll()
        dividendDao.deleteAll()
        ledgerDao.deleteAll()
        ImageStore.clearAll(context)
    }

    /**
     * 导出全部数据。
     * 包含历史投资日期、净值、份额、费用和估算标记。
     */
    suspend fun exportJson(): String {
        val root = JSONObject()

        root.put("app", "coupon-manager")
        root.put("formatVersion", 4)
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

        if (format > 4) {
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
                    unitNav = if (o.isNull("unitNav")) {
                        null
                    } else {
                        o.optDouble("unitNav").takeIf { it > 0.0 }
                    },
                    navDate = if (o.isNull("navDate")) {
                        null
                    } else {
                        o.optString("navDate").takeIf { it.isNotBlank() }
                    },
                    shares = if (o.isNull("shares")) {
                        null
                    } else {
                        o.optDouble("shares").takeIf { it > 0.0 }
                    },
                    fee = o.optDouble("fee", 0.0),
                    isEstimated = o.optBoolean("isEstimated", false)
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
        for (i in 0 until ledgerArray.length()) {
            val o = ledgerArray.optJSONObject(i) ?: continue
            val code = o.optString("code", "")
            val sourceKey = o.optString("sourceKey", "")
            val type = o.optString("type", "")
            if (code.isBlank() || sourceKey.isBlank() || type.isBlank()) continue
            ledgerTransactions += FundLedgerTransaction(
                id = o.optLong("id", 0L),
                code = code,
                sourceKey = sourceKey,
                type = type,
                requestDate = if (o.isNull("requestDate")) null else o.optString("requestDate"),
                effectiveDate = if (o.isNull("effectiveDate")) null else o.optString("effectiveDate"),
                confirmationDate = if (o.isNull("confirmationDate")) null else o.optString("confirmationDate"),
                amount = o.optDouble("amount", 0.0),
                fee = o.optDouble("fee", 0.0),
                unitNav = if (o.isNull("unitNav")) null else o.optDouble("unitNav"),
                sharesDelta = o.optDouble("sharesDelta", 0.0),
                cashFlow = o.optDouble("cashFlow", 0.0),
                dividendAmount = o.optDouble("dividendAmount", 0.0),
                status = o.optString("status", "REVIEW_REQUIRED"),
                isEstimated = o.optBoolean("isEstimated", true),
                source = o.optString("source", "backup"),
                note = o.optString("note", ""),
                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
            )
        }

        // 旧备份没有统一账务流水时，保守重建为待核验估算，不伪造真实份额确认。
        if (ledgerTransactions.isEmpty()) {
            investments.forEach { item ->
                ledgerTransactions += FundLedgerTransaction(
                    code = item.code,
                    sourceKey = "backup-investment:${item.id}:${item.createdAt}",
                    type = "SUBSCRIPTION",
                    requestDate = item.tradeDate?.take(10),
                    amount = item.amount,
                    fee = item.fee,
                    unitNav = item.unitNav,
                    sharesDelta = item.shares ?: 0.0,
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

        val baseline = root.optJSONObject("fundSettings")
            ?.optDouble("baseline", 0.0) ?: 0.0

        val imageBytes = mutableMapOf<String, ByteArray>()

        root.optJSONObject("images")?.let { images ->
            val keys = images.keys()

            while (keys.hasNext()) {
                val key = keys.next()
                val encoded = images.optString(key, "")

                if (encoded.isNotBlank()) {
                    runCatching {
                        imageBytes[key] = Base64.decode(
                            encoded,
                            Base64.DEFAULT
                        )
                    }
                }
            }
        }

        dao.deleteAll()
        manualDao.deleteAll()
        fundDao.deleteAll()
        actualDao.deleteAll()
        investmentDao.deleteAll()
        dividendDao.deleteAll()
        ledgerDao.deleteAll()
        ImageStore.clearAll(context)

        val restoredPaths = mutableMapOf<String, String>()

        imageBytes.forEach { (oldPath, bytes) ->
            runCatching {
                restoredPaths[oldPath] =
                    ImageStore.restoreBackupBytes(context, bytes)
            }
        }

        dao.insertAll(
            coupons.map { coupon ->
                coupon.copy(
                    imagePath = coupon.imagePath?.let {
                        restoredPaths[it]
                    }
                )
            }
        )

        manualDao.insertAll(manualSavings)

        fundDao.upsert(
            FundSettings(
                id = 1,
                baseline = baseline
            )
        )

        actualDao.insertAll(actuals)
        investmentDao.insertAll(investments)
        dividendDao.insertAll(dividends)
        ledgerDao.insertAll(ledgerTransactions)

        return ImportResult(
            coupons = coupons.size,
            manualSavings = manualSavings.size,
            fundActuals = actuals.size,
            fundInvestments = investments.size
        )
    }
}
