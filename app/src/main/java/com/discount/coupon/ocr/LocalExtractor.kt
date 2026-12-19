package com.discount.coupon.ocr

import com.discount.coupon.ai.CouponExtraction
import com.discount.coupon.util.DateUtils
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

/**
 * Rule-based fallback used when no API key is configured, the network is down,
 * or DeepSeek returns an error. Intentionally conservative: it extracts what it
 * can see and leaves the rest for the user to correct.
 */
object LocalExtractor {

    private val platformKeywords = listOf(
        "美团", "饿了么", "京东", "淘宝", "天猫", "拼多多", "抖音", "快手", "唯品会", "苏宁",
        "肯德基", "麦当劳", "汉堡王", "必胜客", "瑞幸", "星巴克", "库迪", "蜜雪冰城", "茶百道",
        "滴滴", "高德", "携程", "飞猪", "同程", "盒马", "永辉", "沃尔玛", "大润发", "华润万家",
        "中石化", "中石油", "中国移动", "中国联通", "中国电信", "支付宝", "微信", "云闪付",
        "小米", "华为", "苹果", "网易", "腾讯", "爱奇艺", "优酷", "芒果TV", "哔哩哔哩",
    )

    private val fullReduction = Regex("""满\s*(\d+(?:\.\d+)?)\s*元?\s*减\s*(\d+(?:\.\d+)?)""")
    private val thresholdOnly = Regex("""满\s*(\d+(?:\.\d+)?)\s*元?\s*(?:可用|使用|起用)""")
    private val amountPatterns = listOf(
        Regex("""(?:立减|直减|优惠|减)\s*[¥￥]?\s*(\d+(?:\.\d+)?)"""),
        Regex("""[¥￥]\s*(\d+(?:\.\d+)?)"""),
        Regex("""(\d+(?:\.\d+)?)\s*元(?:优惠券|代金券|券|红包|无门槛|立减|抵扣)"""),
        Regex("""(\d+(?:\.\d+)?)\s*元"""),
    )
    private val fullDate = Regex("""(20\d{2})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})""")
    private val monthDay = Regex("""(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
    private val daysValid = Regex("""(\d{1,3})\s*天内有效""")

    fun extract(rawText: String): CouponExtraction {
        val text = rawText.replace('｜', '|').replace('\u00A0', ' ')
        val platform = platformKeywords.firstOrNull { text.contains(it) }.orEmpty()

        var amount = 0.0
        var threshold = 0.0
        val full = fullReduction.find(text)
        if (full != null) {
            threshold = full.groupValues[1].toDoubleOrNull() ?: 0.0
            amount = full.groupValues[2].toDoubleOrNull() ?: 0.0
        } else {
            threshold = thresholdOnly.find(text)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            for (pattern in amountPatterns) {
                val value = pattern.find(text)?.groupValues?.get(1)?.toDoubleOrNull()
                if (value != null && value > 0.0 && value < 100000.0) {
                    amount = value
                    break
                }
            }
        }

        val expireAt = parseExpiry(text)
        val title = when {
            amount > 0.0 && threshold > 0.0 ->
                "满${DateUtils.money(threshold)}减${DateUtils.money(amount)}"
            amount > 0.0 -> "立减${DateUtils.money(amount)}元"
            else -> firstMeaningfulLine(text)
        }

        return CouponExtraction(
            platform = platform,
            title = title,
            amount = amount,
            threshold = threshold,
            expireAt = expireAt,
            note = "",
            category = "",
        )
    }

    private fun firstMeaningfulLine(text: String): String =
        text.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.length >= 2 && it.any { ch -> ch.isLetterOrDigit() } }
            ?.take(20)
            .orEmpty()

    private fun parseExpiry(text: String): Long? {
        fullDate.find(text)?.let { match ->
            val year = match.groupValues[1].toIntOrNull() ?: return@let
            val month = match.groupValues[2].toIntOrNull() ?: return@let
            val day = match.groupValues[3].toIntOrNull() ?: return@let
            runCatching { LocalDate.of(year, month, day) }.getOrNull()?.let {
                return DateUtils.endOfDay(it)
            }
        }

        monthDay.find(text)?.let { match ->
            val month = match.groupValues[1].toIntOrNull() ?: return@let
            val day = match.groupValues[2].toIntOrNull() ?: return@let
            val today = LocalDate.now(ZoneId.systemDefault())
            var date = runCatching { LocalDate.of(today.year, month, day) }.getOrNull() ?: return@let
            if (date.isBefore(today.minusDays(1))) date = date.plusYears(1)
            return DateUtils.endOfDay(date)
        }

        daysValid.find(text)?.let { match ->
            val days = match.groupValues[1].toLongOrNull() ?: return@let
            return DateUtils.endOfDay(LocalDate.now(ZoneId.systemDefault()).plusDays(days))
        }

        return null
    }

    /** Used only for tests/preview: estimate of the parsed amount. */
    fun amountOf(text: String): Long = extract(text).amount.roundToLong()
}
