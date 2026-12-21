package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * 单只基金投资流水的汇总视图模型。
 * amount 由 fund_investments 中同一基金代码的所有流水自动求和，不作为独立数据源。
 */
@Entity(tableName = "fund_actuals")
data class FundActual(
    @PrimaryKey val code: String,
    val amount: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis(),
)
