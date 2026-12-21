
package com.discount.coupon.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.discount.coupon.DiscountApp
import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.data.FundActual
import com.discount.coupon.data.FundInvestment
import com.discount.coupon.data.FundDividend
import com.discount.coupon.data.FundLedgerTransaction
import com.discount.coupon.data.FundCatalog
import com.discount.coupon.data.TiantianFundClient
import com.discount.coupon.data.ManualSaving
import com.discount.coupon.util.DateUtils
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class CouponSort(val label: String) {
    NEWEST("最新添加"),
    OLDEST("最早添加"),
    AMOUNT_DESC("金额从高到低"),
    AMOUNT_ASC("金额从低到高"),
    EXPIRY("即将过期优先"),
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val appContainer = (application as DiscountApp).container
    private val repository = appContainer.repository
    private val activeFundWriteKeys = mutableSetOf<String>()


    val fundLedgerTransactions = appContainer.database.fundLedgerTransactionDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun confirmFundSubscription(
        sourceKey: String,
        effectiveDate: String,
        confirmationDate: String,
        confirmationNav: Double,
        confirmedShares: Double
    ) {
        viewModelScope.launch {
            runCatching {
                repository.confirmFundSubscription(
                    sourceKey, effectiveDate, confirmationDate, confirmationNav, confirmedShares
                )
            }.onSuccess {
                message = "基金公司确认数据已入账，真实持仓已更新"
            }.onFailure {
                message = it.message ?: "申购确认失败"
            }
        }
    }

    val fundDividends = appContainer.database.fundDividendDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun registerFundDividend(code: String, recordDate: String, exDate: String, amountPerShare: Double) {
        viewModelScope.launch {
            runCatching { repository.registerFundDividend(code, recordDate, exDate, amountPerShare) }
                .onSuccess { message = "已登记分红公告；登记日持仓权益已计算，等待再投资确认数据" }
                .onFailure { message = it.message ?: "分红登记失败" }
        }
    }

    fun confirmFundDividendReinvestment(id: Long, nav: Double, confirmedShares: Double, reinvestDate: String) {
        viewModelScope.launch {
            runCatching { repository.confirmFundDividendReinvestment(id, nav, confirmedShares, reinvestDate) }
                .onSuccess { message = "红利再投资份额已确认并计入持仓" }
                .onFailure { message = it.message ?: "再投资确认失败" }
        }
    }

    val fundCatalog = appContainer.database.fundCatalogDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun addFundToLibrary(codeInput: String) {
        val code = codeInput.trim()
        viewModelScope.launch {
            runCatching {
                require(code.matches(Regex("\\d{6}"))) { "请输入 6 位基金代码" }
                val catalogDao = appContainer.database.fundCatalogDao()
                require(catalogDao.find(code) == null) { "这只基金已经在基金库中" }
                val client = TiantianFundClient()
                val fund = client.findFund(code) ?: throw IllegalArgumentException("没有找到这只基金")
                val nav = client.history(code, 1)
                require(nav.isNotEmpty()) { "暂时没有可用的历史净值，无法启用自动同步" }
                val inserted = catalogDao.insert(fund)
                require(inserted != -1L) { "这只基金已存在于基金库" }
                appContainer.database.fundNavDao().upsertAll(nav)
                fund
            }.onSuccess { fund ->
                message = "已添加：${fund.name}（${fund.code}），开始纳入净值同步"
                com.discount.coupon.data.FundNavSyncWorker.refreshNow(getApplication())
            }.onFailure { error ->
                message = error.message ?: "添加基金失败"
            }
        }
    }

    val fundNavRows = appContainer.database.fundNavDao().observeAll().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList()
    )

    fun refreshFundNav() {
        com.discount.coupon.data.FundNavSyncWorker.refreshNow(getApplication())
    }

    val coupons: StateFlow<List<Coupon>> = repository.coupons.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val usedTotal: StateFlow<Double> = repository.usedTotal.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0.0,
    )

    val couponUsedTotal: StateFlow<Double> = repository.couponUsedTotal.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0.0,
    )

    val manualTotal: StateFlow<Double> = repository.manualTotal.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0.0,
    )

    val manualSavings: StateFlow<List<ManualSaving>> = repository.manualSavings.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val reinvestTotal: StateFlow<Double> = repository.reinvestTotal.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0.0,
    )

    val fundActuals: StateFlow<List<FundActual>> = repository.fundActuals.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    val fundInvestments: StateFlow<List<FundInvestment>> = repository.fundInvestments.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    var selectedTab by mutableStateOf(CouponStatus.UNUSED)
        private set

    var platformFilter by mutableStateOf<String?>(null)
        private set

    var sort by mutableStateOf(CouponSort.NEWEST)
        private set

    var message by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            val dao = appContainer.database.fundCatalogDao()
            dao.insert(FundCatalog("020602", "易方达中证红利低波动ETF联接发起式A", "红利低波", true, 0))
            dao.insert(FundCatalog("008163", "南方标普中国A股大盘红利低波50ETF联接A", "ETF联接", true, 0))
            repository.sweepExpired()
        }
    }

    fun selectTab(tab: CouponStatus) {
        selectedTab = tab
    }

    fun selectPlatform(value: String?) {
        platformFilter = value
    }

    fun updateSort(value: CouponSort) {
        sort = value
    }

    fun consumeMessage() {
        message = null
    }

    fun refreshExpiry() {
        viewModelScope.launch {
            repository.sweepExpired()
        }
    }

    fun markUsed(coupon: Coupon) {
        viewModelScope.launch {
            repository.setStatus(coupon, CouponStatus.USED)
            message = "已放入「已使用」库"
        }
    }

    fun markExpired(coupon: Coupon) {
        viewModelScope.launch {
            repository.setStatus(coupon, CouponStatus.EXPIRED)
            message = "已标记为过期（归入已使用，不计金额）"
        }
    }

    fun restore(coupon: Coupon) {
        viewModelScope.launch {
            repository.setStatus(coupon, CouponStatus.UNUSED)
            message = "已恢复到「未使用」库"
        }
    }

    fun delete(coupon: Coupon) {
        viewModelScope.launch {
            repository.delete(coupon)
            message = "优惠券已删除"
        }
    }

    fun addManualSaving(amount: Double, note: String) {
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) return

        viewModelScope.launch {
            repository.addManualSaving(amount, note)
            message = "已补录 ¥${DateUtils.money(amount)}，累计已省已更新"
        }
    }

    fun updateManualSaving(item: ManualSaving, amount: Double, note: String) {
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) return
        viewModelScope.launch {
            repository.updateManualSaving(item, amount, note)
            message = "已修改补录记录，累计已省已更新"
        }
    }

    fun deleteManualSaving(item: ManualSaving) {
        viewModelScope.launch {
            repository.deleteManualSaving(item)
            message = "已删除这笔补录"
        }
    }

    fun setFundActual(code: String, amount: Double) {
        if (amount < 0 || amount.isNaN() || amount.isInfinite()) return

        viewModelScope.launch {
            runCatching {
                repository.setFundActual(code, amount)
            }.onSuccess {
                message = "已更新 $code 实际投资 ¥${DateUtils.money(amount)}"
            }.onFailure {
                message = it.message ?: "无法更新实际投资"
            }
        }
    }

    /**
     * 正常新增基金投资。
     */
    fun addFundInvestment(code: String, amount: Double) {
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) return
        val operationKey = "subscription:$code:$amount"
        if (!activeFundWriteKeys.add(operationKey)) {
            message = "该笔申购正在提交，请勿重复点击"
            return
        }
        viewModelScope.launch {
            try {
                runCatching {
                    repository.addFundInvestment(code, amount)
                }.onSuccess {
                    message = "已为 $code 投入 ¥${DateUtils.money(amount)}，等待对应净值公布后自动计价"
                }.onFailure {
                    message = it.message ?: "无法投资"
                }
            } finally {
                activeFundWriteKeys.remove(operationKey)
            }
        }
    }

    /**
     * 补录历史基金投入。
     *
     * 时间格式：yyyy-MM-dd HH:mm
     * 净值公布后由 Repository 自动计算份额并确定后续持仓生效日。
     */
    fun addHistoricalFundInvestment(
        code: String,
        amount: Double,
        tradeDateTime: String
    ) {
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) {
            message = "请输入有效的投资金额"
            return
        }

        val operationKey = "historical:$code:$amount:$tradeDateTime"
        if (!activeFundWriteKeys.add(operationKey)) {
            message = "这笔历史记录正在提交，请勿重复点击"
            return
        }
        viewModelScope.launch {
            try {
                runCatching {
                    repository.addHistoricalFundInvestment(
                        code = code,
                        amount = amount,
                        tradeDateTime = tradeDateTime
                    )
                }.onSuccess {
                    message = "已补录 $code 历史投入 ¥${DateUtils.money(amount)}，等待对应历史净值自动计价"
                }.onFailure {
                    message = it.message ?: "历史投入补录失败"
                }
            } finally {
                activeFundWriteKeys.remove(operationKey)
            }
        }
    }

    fun updateFundInvestment(item: FundInvestment, amount: Double) {
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) return

        viewModelScope.launch {
            runCatching {
                repository.updateFundInvestment(item, amount)
            }.onSuccess {
                message = "已修改这笔投资，实际投资额已重算"
            }.onFailure {
                message = it.message ?: "修改失败"
            }
        }
    }

    fun deleteFundInvestment(item: FundInvestment) {
        viewModelScope.launch {
            runCatching {
                repository.deleteFundInvestment(item)
            }.onSuccess {
                message = "已删除这笔投资，实际投资额已重算"
            }.onFailure {
                message = it.message ?: "删除失败"
            }
        }
    }

    fun count(all: List<Coupon>, status: CouponStatus): Int =
        all.count { it.statusEnum == status }

    fun platforms(all: List<Coupon>): List<String> =
        all.map { it.platform.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()

    fun filter(all: List<Coupon>): List<Coupon> {
        val platform = platformFilter

        val comparator: Comparator<Coupon> = when (sort) {
            CouponSort.NEWEST ->
                compareByDescending { it.createdAt }

            CouponSort.OLDEST ->
                compareBy { it.createdAt }

            CouponSort.AMOUNT_DESC ->
                compareByDescending<Coupon> { it.amount }
                    .thenByDescending { it.createdAt }

            CouponSort.AMOUNT_ASC ->
                compareBy<Coupon> { it.amount }
                    .thenByDescending { it.createdAt }

            CouponSort.EXPIRY ->
                compareBy<Coupon> { it.expireAt == null }
                    .thenBy { it.expireAt ?: Long.MAX_VALUE }
                    .thenByDescending { it.createdAt }
        }

        return all.asSequence()
            .filter { coupon ->
                if (selectedTab == CouponStatus.USED) {
                    coupon.statusEnum == CouponStatus.USED ||
                        coupon.statusEnum == CouponStatus.EXPIRED
                } else {
                    coupon.statusEnum == CouponStatus.UNUSED
                }
            }
            .filter { platform == null || it.platform == platform }
            .sortedWith(comparator)
            .toList()
    }
}
