package com.discount.coupon.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

object DateUtils {

    private val zone: ZoneId get() = ZoneId.systemDefault()
    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
    private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA)

    fun endOfDay(date: LocalDate): Long =
        date.atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()

    fun toLocalDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()

    fun formatDate(millis: Long?): String =
        millis?.let { dateFormatter.format(toLocalDate(it)) } ?: "长期有效"

    fun formatDateTime(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(dateTimeFormatter)

    /** Compact date for timeline rows, e.g. 12-20. */
    fun formatShortDate(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("MM-dd", Locale.CHINA))

    /** Full timestamp for record details, including seconds. */
    fun formatFullDateTime(millis: Long): String =
        Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.CHINA))

    /** Whole days from today until the expiry date. 0 means it expires today. */
    fun daysLeft(expireAt: Long): Long =
        ChronoUnit.DAYS.between(LocalDate.now(zone), toLocalDate(expireAt))

    fun isExpired(expireAt: Long): Boolean =
        System.currentTimeMillis() > expireAt

    fun expiryLabel(expireAt: Long?): String {
        if (expireAt == null) return "长期有效"
        val days = daysLeft(expireAt)
        return when {
            days < 0 -> "已过期"
            days == 0L -> "今天到期"
            days == 1L -> "明天到期"
            days <= 7L -> "剩 $days 天"
            else -> "${formatDate(expireAt)} 到期"
        }
    }

    /** 12.5 -> "12.5", 10.0 -> "10" */
    fun money(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "0"
        val rounded = Math.round(value * 100.0) / 100.0
        return if (rounded % 1.0 == 0.0) rounded.toLong().toString()
        else String.format(Locale.CHINA, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }

    fun parseDate(text: String?): LocalDate? {
        if (text.isNullOrBlank()) return null
        val cleaned = text.trim()
        if (cleaned.contains("长期") || cleaned.equals("null", true)) return null
        val dateOnly = cleaned.substringBefore('T').substringBefore(' ')
        val normalized = dateOnly
            .replace('年', '-')
            .replace('月', '-')
            .replace("日", "")
            .replace('/', '-')
            .replace('.', '-')
            .trim()
        val parts = normalized.split('-').filter { it.isNotBlank() }
        return try {
            when {
                parts.size == 3 -> LocalDate.of(parts[0].toInt(), parts[1].toInt(), parts[2].toInt())
                parts.size == 2 -> {
                    val candidate = LocalDate.of(LocalDate.now(zone).year, parts[0].toInt(), parts[1].toInt())
                    if (candidate.isBefore(LocalDate.now(zone))) candidate.plusYears(1) else candidate
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}
