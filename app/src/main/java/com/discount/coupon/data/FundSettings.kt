package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * One row that records the 累计已省 total at the moment fund syncing started.
 * 优惠再投资金额 = (today's 累计已省 - baseline), floored at 0, split 50/50
 * between the two built-in funds.
 */
@Entity(tableName = "fund_settings")
data class FundSettings(
    @PrimaryKey val id: Int = 1,
    val baseline: Double = 0.0,
)
