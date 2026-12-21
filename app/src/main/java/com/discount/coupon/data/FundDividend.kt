package com.discount.coupon.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** 分红事件；只有取得再投资确认数据后才允许增加真实持仓份额。 */
@Entity(tableName = "fund_dividends", indices = [Index(value = ["code", "exDate"]), Index(value = ["eventKey"], unique = true)])
data class FundDividend(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val code: String,
    /** 基金代码+权益登记日，公告金额修订时更新同一事件，防止重复入账。 */
    val eventKey: String,
    val recordDate: String,
    val exDate: String,
    val amountPerShare: Double,
    val eligibleShares: Double? = null,
    val dividendAmount: Double? = null,
    val reinvestNav: Double? = null,
    val reinvestShares: Double? = null,
    /** PENDING / CONFIRMED / REVIEW_REQUIRED */
    val status: String = "PENDING",
    val source: String = "manual_or_announcement",
    val createdAt: Long = System.currentTimeMillis(),
    val confirmedAt: Long? = null,
    /** 实际再投资确认日期（中国时区 yyyy-MM-dd）；用于后续登记日权益判断。 */
    val reinvestDate: String? = null,
)
