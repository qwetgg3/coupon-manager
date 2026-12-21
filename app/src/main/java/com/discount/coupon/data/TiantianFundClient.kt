
package com.discount.coupon.data


import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

data class FundDividendAnnouncement(val recordDate: String, val exDate: String, val amountPerShare: Double)

/**
 * 使用东方财富 pingzhongdata JS 数据获取基金历史净值。
 */
class TiantianFundClient {

    /**
     * 获取最近 pageSize 条历史净值。
     * 保留原有调用方式，兼容现有同步功能。
     */
    suspend fun history(
        code: String,
        pageSize: Int = 90
    ): List<FundNav> = withContext(Dispatchers.IO) {

        require(pageSize > 0) {
            "净值记录数量必须大于 0"
        }

        loadAllHistory(code).takeLast(pageSize)
    }

    /**
     * Fetch every officially published historical dividend from Eastmoney F10.
     * Deliberately does not truncate by the user's imported investment date.
     */
    suspend fun dividendHistory(code: String): List<FundDividendAnnouncement> =
        withContext(Dispatchers.IO) {
            require(code.matches(Regex("\\d{6}"))) { "基金代码必须为 6 位数字" }
            val connection = (URL("https://fundf10.eastmoney.com/fhsp_\${code}.html").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
                setRequestProperty("Referer", "https://fundf10.eastmoney.com/")
                setRequestProperty("Accept", "text/html,*/*")
            }
            try {
                val status = connection.responseCode
                if (status !in 200..299) error("基金分红公告请求失败：HTTP $status")
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                parseDividendHtml(code, html)
            } finally {
                connection.disconnect()
            }
        }

    internal fun parseDividendHtml(code: String, html: String): List<FundDividendAnnouncement> {
        require(code.matches(Regex("\\d{6}")))
        val normalized = html.replace("&nbsp;", " ").replace("&#160;", " ")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'")
        val tables = Regex("(?is)<table\\b[^>]*>(.*?)</table>").findAll(normalized)
            .map { it.groupValues[1] }.toList()
        for (table in tables) {
            val rows = Regex("(?is)<tr\\b[^>]*>(.*?)</tr>").findAll(table).map { row ->
                Regex("(?is)<t[dh]\\b[^>]*>(.*?)</t[dh]>").findAll(row.groupValues[1]).map { cell ->
                    cell.groupValues[1].replace(Regex("(?is)<[^>]+>"), " ")
                        .replace(Regex("\\s+"), " ").trim()
                }.toList()
            }.filter { it.isNotEmpty() }.toList()
            val headerIndex = rows.indexOfFirst { row ->
                row.any { it.contains("权益登记日") } && row.any { it.contains("除息日") } &&
                    row.any { it.contains("每份分红") }
            }
            if (headerIndex < 0) continue
            val headers = rows[headerIndex]
            val recordIndex = headers.indexOfFirst { it.contains("权益登记日") }
            val exIndex = headers.indexOfFirst { it.contains("除息日") }
            val amountIndex = headers.indexOfFirst { it.contains("每份分红") }
            return rows.drop(headerIndex + 1).mapNotNull { row ->
                val record = row.getOrNull(recordIndex)?.let(::parseAnnouncementDate) ?: return@mapNotNull null
                val ex = row.getOrNull(exIndex)?.let(::parseAnnouncementDate) ?: return@mapNotNull null
                val raw = row.getOrNull(amountIndex).orEmpty()
                val amount = Regex("[0-9]+(?:\\.[0-9]+)?").find(raw)?.value?.toDoubleOrNull()
                    ?: return@mapNotNull null
                if (amount <= 0.0 || record > ex) return@mapNotNull null
                FundDividendAnnouncement(record, ex, amount)
            }.distinctBy { it.recordDate }.sortedBy { it.recordDate }
        }
        if (normalized.contains("暂无分红信息")) return emptyList()
        error("基金分红公告页面结构变化：未找到权益登记日/除息日/每份分红表头")
    }

    private fun parseAnnouncementDate(value: String): String? {
        for (pattern in listOf("yyyy-MM-dd", "yyyy/MM/dd", "yyyy年MM月dd日")) {
            val parser = SimpleDateFormat(pattern, Locale.CHINA).apply { isLenient = false }
            val date = runCatching { parser.parse(value.trim()) }.getOrNull() ?: continue
            return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date)
        }
        return null
    }

    /**
     * 获取指定日期及之后第一个有效交易日的净值。
     *
     * date 格式：yyyy-MM-dd
     *
     * 如果当天不是交易日，会自动使用之后第一个有净值的日期。
     */
    suspend fun historyOnOrAfter(
        code: String,
        date: String
    ): FundNav? = withContext(Dispatchers.IO) {

        val dateFormat = SimpleDateFormat(
            "yyyy-MM-dd",
            Locale.US
        ).apply {
            isLenient = false
        }

        require(runCatching { dateFormat.parse(date) }.getOrNull() != null) {
            "日期格式错误，请使用 yyyy-MM-dd"
        }

        loadAllHistory(code).firstOrNull {
            it.navDate >= date
        }
    }

    /**
     * 获取完整历史净值，不限制最近记录数量。
     */
    private suspend fun loadAllHistory(
        code: String
    ): List<FundNav> = withContext(Dispatchers.IO) {

        require(code.matches(Regex("\\d{6}"))) {
            "基金代码必须为 6 位数字"
        }

        val url = URL(
            "https://fund.eastmoney.com/pingzhongdata/$code.js"
        )

        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15000
            readTimeout = 30000

            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
            )
            setRequestProperty(
                "Referer",
                "https://fund.eastmoney.com/"
            )
            setRequestProperty(
                "Accept",
                "*/*"
            )
        }

        try {
            val status = connection.responseCode

            if (status !in 200..299) {
                error("基金数据请求失败：HTTP $status")
            }

            val body = connection.inputStream
                .bufferedReader(Charsets.UTF_8)
                .use { it.readText() }

            val marker = "Data_netWorthTrend"
            val markerIndex = body.indexOf(marker)

            if (markerIndex < 0) {
                error("接口数据格式变化：找不到 Data_netWorthTrend")
            }

            val arrayStart = body.indexOf('[', markerIndex)

            if (arrayStart < 0) {
                error("接口数据格式错误：找不到净值数组")
            }

            // 使用括号深度解析数组结束位置，避免依赖固定的 ]; 格式。
            var depth = 0
            var inString = false
            var escaped = false
            var arrayEnd = -1

            for (i in arrayStart until body.length) {
                val char = body[i]

                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (char == '\\') {
                        escaped = true
                    } else if (char == '"') {
                        inString = false
                    }
                    continue
                }

                when (char) {
                    '"' -> inString = true
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) {
                            arrayEnd = i
                            break
                        }
                    }
                }
            }

            if (arrayEnd < 0) {
                error("接口数据格式错误：净值数组没有完整结束")
            }

            val jsonText = body.substring(
                arrayStart,
                arrayEnd + 1
            )

            val rows = JSONArray(jsonText)

            if (rows.length() == 0) {
                error("基金 $code 暂无历史净值数据")
            }

            val dateFormat = SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.US
            ).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

            buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)

                    val timestamp = row.optLong("x", 0L)
                    val unitNav = row.optDouble("y", Double.NaN)

                    if (
                        timestamp <= 0L ||
                        unitNav.isNaN() ||
                        unitNav <= 0.0
                    ) {
                        continue
                    }

                    val date = dateFormat.format(timestamp)

                    val growth = if (row.has("equityReturn")) {
                        row.optDouble("equityReturn", Double.NaN)
                            .takeIf { !it.isNaN() }
                    } else {
                        null
                    }

                    add(
                        FundNav(
                            code = code,
                            navDate = date,
                            unitNav = unitNav,
                            accumulatedNav = null,
                            dailyGrowthRate = growth,
                            source = "Eastmoney/pingzhongdata"
                        )
                    )
                }
            }.distinctBy { it.navDate }
                .sortedBy { it.navDate }

        } finally {
            connection.disconnect()
        }
    }
}
