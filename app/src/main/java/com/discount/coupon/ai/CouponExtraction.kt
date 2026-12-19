package com.discount.coupon.ai

data class CouponExtraction(
    val platform: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val threshold: Double = 0.0,
    val expireAt: Long? = null,
    val note: String = "",
    val category: String = "",
)

class DeepSeekException(message: String, val httpCode: Int = -1) : Exception(message)
