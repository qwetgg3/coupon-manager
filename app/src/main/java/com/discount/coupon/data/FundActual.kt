package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 用户手动记录的单只基金「实际投资金额」。
 * 应投资金额仍由累计已省的新增部分自动计算，这里只保存实际投入，用于对照。
 */
@Entity(tableName = "fund_actuals")
data class FundActual(
    @PrimaryKey val code: String,
    val amount: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis(),
)
