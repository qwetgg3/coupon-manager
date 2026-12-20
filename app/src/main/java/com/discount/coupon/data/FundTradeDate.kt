package com.discount.coupon.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Mutual-fund subscription cutoff uses China Standard Time, regardless of the phone's timezone.
 * 15:00:00 and later belongs to the next calendar day; non-trading days are resolved by NAV data.
 */
object FundTradeDate {
    private val chinaTimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    fun effectiveNavDate(tradeDateTime: String): String {
        val input = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            isLenient = false
            timeZone = chinaTimeZone
        }
        val position = ParsePosition(0)
        val parsed = input.parse(tradeDateTime, position)
        require(
            parsed != null &&
                position.index == tradeDateTime.length &&
                input.format(parsed) == tradeDateTime
        ) { "投入时间格式错误，请使用 yyyy-MM-dd HH:mm" }

        val calendar = Calendar.getInstance(chinaTimeZone, Locale.US).apply {
            time = parsed!!
        }
        if (
            calendar.get(Calendar.HOUR_OF_DAY) > 15 ||
            (calendar.get(Calendar.HOUR_OF_DAY) == 15 && calendar.get(Calendar.MINUTE) >= 0)
        ) {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = chinaTimeZone
        }.format(calendar.time)
    }

    fun isWeekend(date: String): Boolean {
        val format = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = chinaTimeZone
        }
        val position = ParsePosition(0)
        val parsed = format.parse(date, position)
        require(parsed != null && position.index == date.length && format.format(parsed) == date) {
            "净值日期格式错误"
        }
        return Calendar.getInstance(chinaTimeZone, Locale.US).apply {
            time = parsed!!
        }.get(Calendar.DAY_OF_WEEK) in setOf(Calendar.SATURDAY, Calendar.SUNDAY)
    }
}
