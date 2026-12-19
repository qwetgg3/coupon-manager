package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.Index

/** 天天基金/东方财富已公布的单位净值历史。日期按 yyyy-MM-dd 保存，避免重复写入。 */
@Entity(tableName = "fund_nav_history", primaryKeys = ["code", "navDate"], indices = [Index("code", "navDate")])
data class FundNav(
    val code: String,
    val navDate: String,
    val unitNav: Double,
    val accumulatedNav: Double?,
    val dailyGrowthRate: Double?,
    val source: String = "Eastmoney/TiantianFund",
    val fetchedAt: Long = System.currentTimeMillis(),
)
