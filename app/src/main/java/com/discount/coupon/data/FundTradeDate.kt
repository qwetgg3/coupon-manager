package com.discount.coupon.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.time.LocalDate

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
        if (calendar.get(Calendar.HOUR_OF_DAY) >= 15) {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = chinaTimeZone
        }.format(calendar.time)
    }

    /**
     * 查找目标日期及之后第一个已经公布的有效净值日。
     * 仅接受不晚于中国当前日期的记录：目标日就是今天但净值尚未公布时，
     * 保持等待，不提前使用未来净值；目标日已经过去但没有净值记录时，
     * 按非交易日（周末/节假日）处理，顺延到第一条实际公布的有效净值。
     */
    fun firstPublishedNavOnOrAfter(
        rows: List<FundNav>,
        effectiveDate: String,
        todayChina: String
    ): FundNav? {
        val target = runCatching { LocalDate.parse(effectiveDate) }.getOrNull()
            ?: throw IllegalArgumentException("目标净值日期格式错误")
        val today = runCatching { LocalDate.parse(todayChina) }.getOrNull()
            ?: throw IllegalArgumentException("当前日期格式错误")
        if (target.isAfter(today)) return null

        return rows.asSequence()
            .filter { row ->
                val date = runCatching { LocalDate.parse(row.navDate) }.getOrNull()
                date != null &&
                    !date.isBefore(target) &&
                    !date.isAfter(today) &&
                    row.unitNav > 0.0 &&
                    row.unitNav.isFinite()
            }
            .minByOrNull { it.navDate }
    }

    /** 找到申购计价净值日之后第一个实际公布净值日，作为份额到账/持仓生效日。 */
    fun firstPublishedNavAfter(
        rows: List<FundNav>,
        pricingDate: String,
        todayChina: String
    ): FundNav? {
        val target = runCatching { LocalDate.parse(pricingDate) }.getOrNull()
            ?: throw IllegalArgumentException("申购计价日期格式错误")
        val today = runCatching { LocalDate.parse(todayChina) }.getOrNull()
            ?: throw IllegalArgumentException("当前日期格式错误")
        if (!target.isBefore(today)) return null
        return rows.asSequence()
            .filter { row ->
                val date = runCatching { LocalDate.parse(row.navDate) }.getOrNull()
                date != null && date.isAfter(target) && !date.isAfter(today) &&
                    row.unitNav > 0.0 && row.unitNav.isFinite()
            }
            .minByOrNull { it.navDate }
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
