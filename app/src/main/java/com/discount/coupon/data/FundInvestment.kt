package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.roundToLong

/** 金额统一按分四舍五入，避免展示与校验出现 0.01 的差异。 */
fun roundCents(value: Double): Double = (value * 100.0).roundToLong() / 100.0

/** 每只基金的应投资金额 = 优惠再投资金额的一半，按分四舍五入。 */
fun expectedFundAmount(reinvestTotal: Double): Double = roundCents(reinvestTotal / 2.0)

/**
 * 用户为某只基金手动记录的每一笔实际投资。
 * 实际投资累计金额保存在 [FundActual] 中，这里保留每次投入的明细。
 */
@Entity(tableName = "fund_investments")
data class FundInvestment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val amount: Double,
    val createdAt: Long = System.currentTimeMillis(),
)
