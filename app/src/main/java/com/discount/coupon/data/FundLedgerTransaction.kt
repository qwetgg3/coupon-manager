package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 统一基金账务流水。PRICED 表示按已公布净值完成应用内计价，CONFIRMED 表示录入基金公司实际确认数据。
 *
 * status: PENDING / PRICED / CONFIRMED / REVIEW_REQUIRED / CANCELLED
 * type: SUBSCRIPTION / REDEMPTION / DIVIDEND_CASH / DIVIDEND_REINVESTMENT / ADJUSTMENT
 *
 * cashFlow 按投资者视角记账：申购为负，赎回/现金分红为正；
 * 红利再投资现金流为 0，只在确认后增加份额。
 */
@Entity(
    tableName = "fund_ledger_transactions",
    indices = [
        Index(value = ["code", "effectiveDate"]),
        Index(value = ["sourceKey"], unique = true),
        Index(value = ["status"])
    ]
)
data class FundLedgerTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    val sourceKey: String,
    val type: String,
    val requestDate: String?,
    val effectiveDate: String?,
    val confirmationDate: String?,
    val amount: Double,
    val fee: Double = 0.0,
    val unitNav: Double?,
    val sharesDelta: Double,
    val cashFlow: Double,
    val dividendAmount: Double = 0.0,
    val status: String = "PENDING",
    val isEstimated: Boolean = false,
    val source: String = "user",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
