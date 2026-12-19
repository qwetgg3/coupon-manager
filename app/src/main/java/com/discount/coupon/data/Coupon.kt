package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class CouponStatus(val label: String) {
    UNUSED("未使用"),
    USED("已使用"),
    EXPIRED("已过期");

    companion object {
        fun from(value: String?): CouponStatus =
            entries.firstOrNull { it.name == value } ?: UNUSED
    }
}

@Entity(tableName = "coupons")
data class Coupon(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val platform: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val threshold: Double = 0.0,
    val expireAt: Long? = null,
    val status: String = CouponStatus.UNUSED.name,
    val imagePath: String? = null,
    val note: String = "",
    val ocrText: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val usedAt: Long? = null,
) {
    val statusEnum: CouponStatus get() = CouponStatus.from(status)
}
