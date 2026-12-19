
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
 * 历史补录记录可以保存投入日期，并根据历史净值估算份额。
 */
@Entity(tableName = "fund_investments")
data class FundInvestment(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val code: String,

    /** 实际投入金额，单位：元。 */
    val amount: Double,

    /** 记录创建时间，保留兼容旧数据。 */
    val createdAt: Long = System.currentTimeMillis(),

    /** 投入日期，格式 yyyy-MM-dd；旧记录默认空。 */
    val tradeDate: String? = null,

    /** 买入确认单位净值；尚未确认时为空。 */
    val unitNav: Double? = null,

    /** 买入份额；尚未计算时为空。 */
    val shares: Double? = null,

    /** 实际申购费用，单位：元。 */
    val fee: Double = 0.0,

    /** true 表示历史估算记录，不代表真实成交确认。 */
    val isEstimated: Boolean = false,
)
