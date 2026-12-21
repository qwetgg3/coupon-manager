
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

    /**
     * 正常新增基金投资。
     */
    fun addFundInvestment(code: String, amount: Double) {
        if (amount <= 0 || amount.isNaN() || amount.isInfinite()) return

        viewModelScope.launch {
            runCatching {
                repository.addFundInvestment(code, amount)
            }.onSuccess {
                message = "已为 $code 投入 ¥${DateUtils.money(amount)}，实际投资额已累加"
            }.onFailure {
                message = it.message ?: "无法投资"
            }
        }
    }

    /**
     * 补录历史基金投入。
     *
     * 时间格式：yyyy-MM-dd HH:mm
     * 净值和份额由 Repository 自动查询和估算。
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

        viewModelScope.launch {
            runCatching {
                repository.addHistoricalFundInvestment(
                    code = code,
                    amount = amount,
                    tradeDateTime = tradeDateTime
                )
            }.onSuccess {
                message = "已补录 $code 历史投入 ¥${DateUtils.money(amount)}，份额已自动估算"
            }.onFailure {
                message = it.message ?: "历史投入补录失败"
            }
        }
    }

    fun addFundDividend(code: String, amount: Double, unitNav: Double, reinvest: Boolean) {
        viewModelScope.launch {
            runCatching {
                repository.addFundDividend(code, amount, unitNav, reinvest)
            }.onSuccess {
                message = if (reinvest) "已记录红利再投资 ¥${DateUtils.money(amount)}，持有份额已增加"
                    else "已记录现金分红 ¥${DateUtils.money(amount)}"
            }.onFailure {
                message = it.message ?: "分红记录失败"
            }
        }
    }

    fun updateFundDividend(item: FundInvestment, amount: Double, unitNav: Double) {
        viewModelScope.launch {
            runCatching { repository.updateFundDividend(item, amount, unitNav) }
                .onSuccess { message = "分红记录已更新" }
                .onFailure { message = it.message ?: "分红记录修改失败" }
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
