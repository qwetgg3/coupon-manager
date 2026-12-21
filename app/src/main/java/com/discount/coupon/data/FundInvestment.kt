
package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.roundToLong

/** 金额统一按分四舍五入，避免展示与校验出现 0.01 的差异。 */
fun roundCents(value: Double): Double =
    (value * 100.0).roundToLong() / 100.0

/** 每只基金的应投资金额 = 优惠再投资金额的一半，按分四舍五入。 */
fun expectedFundAmount(reinvestTotal: Double): Double =
    roundCents(reinvestTotal / 2.0)

/**
 * 单笔基金投资记录。
 *
 * 旧记录保留原金额和创建时间；
 * 历史补录记录保存投入时间、净值和估算份额。
 */
@Entity(tableName = "fund_investments")
data class FundInvestment(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val code: String,

    /** 实际投入金额，单位：元，精确到分。 */
    val amount: Double,

    /** 记录创建时间，保留兼容旧数据。 */
    val createdAt: Long = System.currentTimeMillis(),

    /** 投入时间，格式 yyyy-MM-dd HH:mm；旧记录为空。 */
    val tradeDate: String? = null,

    /** 买入确认或历史估算单位净值。 */
    val unitNav: Double? = null,

    /** 买入或历史估算份额。 */
    val shares: Double? = null,

    /** 实际申购费用，单位：元。 */
    val fee: Double = 0.0,

    /** true 表示历史估算记录，不代表真实成交确认。 */
    val isEstimated: Boolean = false,

    /** BUY=买入，CASH_DIVIDEND=现金分红，REINVEST_DIVIDEND=红利再投资。 */
    val transactionType: String = "BUY",

    /** 分红金额；现金分红与红利再投资均记录在此字段。 */
    val dividendAmount: Double = 0.0,
)
