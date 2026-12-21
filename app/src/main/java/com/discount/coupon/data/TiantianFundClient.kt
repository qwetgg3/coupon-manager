
package com.discount.coupon.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * 使用东方财富 pingzhongdata JS 数据获取基金历史净值。
 */
class TiantianFundClient {

    /**
     * 通过天天基金公开基金代码表验证基金代码并读取官方名称。
     * 只接受精确代码匹配，避免把搜索结果中的相似基金误加入基金库。
     */
    suspend fun findFund(code: String): FundCatalog? = withContext(Dispatchers.IO) {
        require(code.matches(Regex("\\d{6}"))) { "基金代码必须为 6 位数字" }
        val connection = (URL("https://fund.eastmoney.com/js/fundcode_search.js").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 20000
            setRequestProperty("User-Agent", "Mozilla/5.0")
            setRequestProperty("Referer", "https://fund.eastmoney.com/")
        }
        try {
            if (connection.responseCode !in 200..299) {
                error("基金信息查询失败：HTTP ${connection.responseCode}")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val start = body.indexOf('[')
            val end = body.lastIndexOf(']')
            require(start >= 0 && end > start) { "基金信息接口格式异常" }
            val rows = JSONArray(body.substring(start, end + 1))
            for (i in 0 until rows.length()) {
                val row = rows.optJSONArray(i) ?: continue
                if (row.optString(0) == code) {
                    val name = row.optString(2).trim()
                    require(name.isNotBlank()) { "基金名称为空，暂不能加入" }
                    return@withContext FundCatalog(
                        code = code,
                        name = name,
                        tag = row.optString(3).ifBlank { "自定义基金" },
                        isBuiltIn = false
                    )
                }
            }
            throw IllegalArgumentException("未查询到基金代码 $code，请检查代码是否正确")
        } finally {
            connection.disconnect()
        }
    }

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
