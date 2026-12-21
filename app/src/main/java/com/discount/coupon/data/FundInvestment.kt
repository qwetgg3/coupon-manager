
package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.roundToLong

/** 金额统一按分四舍五入，避免展示与校验出现 0.01 的差异。 */
fun roundCents(value: Double): Double =
    (value * 100.0).roundToLong() / 100.0

/**
 * 基金份额统一精确到 0.01 份，采用十进制 HALF_UP 四舍五入。
 * 使用 BigDecimal(String) 避免二进制浮点数造成边界舍入偏差。
 */
fun roundFundShares(value: Double): Double {
    require(value.isFinite()) { "基金份额计算结果无效" }
    return java.math.BigDecimal(value.toString())
        .setScale(2, java.math.RoundingMode.HALF_UP)
        .toDouble()
}

/** 每只基金的应投资金额 = 优惠再投资金额的一半，按分四舍五入。 */
fun expectedFundAmount(reinvestTotal: Double): Double =
    roundCents(reinvestTotal / 2.0)

/**
 * 单笔基金投资记录。
 *
 * 旧记录保留原金额和创建时间；
 * 历史补录保存原始投入时间与金额，待历史净值公布数据匹配后自动计算份额。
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

    /** 该笔申购匹配到的实际公布单位净值。 */
    val unitNav: Double? = null,

    /** 该笔申购实际采用的单位净值日期；旧记录为空时不得推定分红权益。 */
    val navDate: String? = null,

    /** 按对应已公布净值计算出的申购份额。 */
    val shares: Double? = null,

    /** 实际申购费用，单位：元。 */
    val fee: Double = 0.0,

    /** true 表示需要人工核验的旧历史数据；新历史补录按公开净值计价后转为 false。 */
    val isEstimated: Boolean = false,
)
