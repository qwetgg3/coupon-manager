package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "fund_catalog")
data class FundCatalog(
    @PrimaryKey val code: String,
    val name: String,
    val tag: String = "自定义基金",
    val isBuiltIn: Boolean = false,
    val addedAt: Long = System.currentTimeMillis(),
)
