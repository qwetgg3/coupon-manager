package com.discount.coupon.data

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.time.LocalDate

/**
 * Published NAV dates determine dealing days. Calendar gaps are skipped by selecting
 * the next available NAV row; no weekend or statutory-holiday table is hard-coded.
 */
object FundTradeDate {
    private val chinaTimeZone = TimeZone.getTimeZone("Asia/Shanghai")

    /**
     * 旧版投资记录可能没有 tradeDate，只保留 createdAt。
     * 用中国时区还原原始时间，再沿用同一套 15:00 申购规则。
     */
    fun effectiveNavDate(tradeDateTime: String?, createdAt: Long): String {
        val raw = tradeDateTime?.takeIf { it.isNotBlank() } ?: SimpleDateFormat(
            "yyyy-MM-dd HH:mm", Locale.US
        ).apply { timeZone = chinaTimeZone }.format(java.util.Date(createdAt))
        return effectiveNavDate(raw)
    }

    fun effectiveNavDate(tradeDateTime: String): String {
        // 兼容旧版投资记录：历史数据可能只保存 yyyy-MM-dd，没有时分。
        // 日期-only 记录按该日作为净值匹配起点；不能因缺少时分而永久跳过。
        if (tradeDateTime.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            return runCatching { LocalDate.parse(tradeDateTime).toString() }
                .getOrElse { throw IllegalArgumentException("投入日期格式错误，请使用 yyyy-MM-dd 或 yyyy-MM-dd HH:mm") }
        }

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

        val local = LocalDate.parse(tradeDateTime.substring(0, 10))
        val time = tradeDateTime.substring(11, 16)
        val target = if (time >= "15:00") local.plusDays(1) else local
        return target.toString()
    }

    /**
     * 从申购规则对应的起始日期开始，选取第一条已抓取到的有效净值。
     * 日期缺口直接按净值序列跳过，不再依赖静态交易日历。
     * 实际采用的 navDate 会写入账本，供用户事后复核。
     */
    fun firstPublishedNavOnOrAfter(
        rows: List<FundNav>,
        startDate: String,
        todayChina: String
    ): FundNav? {
        val target = runCatching { LocalDate.parse(startDate) }.getOrNull()
            ?: throw IllegalArgumentException("目标净值日期格式错误")
        val today = runCatching { LocalDate.parse(todayChina) }.getOrNull()
            ?: throw IllegalArgumentException("当前日期格式错误")
        if (target.isAfter(today)) return null

        return rows.asSequence()
            .filter { row ->
                row.navDate >= startDate &&
                    row.navDate <= todayChina &&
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

        return rows.asSequence()
            .filter { row ->
                row.navDate > pricingDate &&
                    row.navDate <= todayChina &&
                    row.unitNav > 0.0 &&
                    row.unitNav.isFinite()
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
