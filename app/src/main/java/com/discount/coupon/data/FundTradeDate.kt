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
     * 申购计价必须使用目标交易日自身的正式单位净值。
     *
     * 绝不因目标日期缺少净值记录而自动顺延到下一条记录：净值缺失可能是接口漏数，
     * 不能据此推断为周末/节假日。历史日期缺失时保持待处理，避免把 T+1 净值
     * 错用于 T 日申购。只有经过独立交易日历确认的非交易日，才允许显式顺延。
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
                row.navDate == effectiveDate &&
                    row.unitNav > 0.0 &&
                    row.unitNav.isFinite()
            }
            .minByOrNull { it.navDate }
    }

    /**
     * 找到 T 日之后的下一交易日净值记录，作为申购份额确定日和持仓生效日。
     * NAV 历史应覆盖连续交易日；若数据源漏掉下一交易日，当前实现只能识别下一条实际记录，
     * 因此需要由净值同步/数据完整性检查避免把缺失交易日误当成正常顺延。
     */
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

        // 先按周末规则推导紧邻的下一个候选交易日，不能直接取“下一条有数据的净值”。
        // 若候选日缺少净值，可能是数据源漏数，也可能是法定节假日；没有权威交易日历
        // 证明其为休市日之前，一律保持待核验，避免把更晚交易日误记为份额确定日。
        var expected = target.plusDays(1)
        while (expected.dayOfWeek.value >= 6) {
            expected = expected.plusDays(1)
        }
        if (expected.isAfter(today)) return null

        return rows.firstOrNull { row ->
            row.navDate == expected.toString() &&
                row.unitNav > 0.0 && row.unitNav.isFinite()
        }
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
