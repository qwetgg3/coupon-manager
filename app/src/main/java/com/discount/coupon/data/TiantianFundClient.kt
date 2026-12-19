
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

    suspend fun history(
        code: String,
        pageSize: Int = 90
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
            readTimeout = 20000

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

            val arrayEnd = body.indexOf("];", arrayStart)

            if (arrayEnd < 0) {
                error("接口数据格式错误：净值数组没有结束")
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
            }
                .sortedBy { it.navDate }
                .takeLast(pageSize)

        } finally {
            connection.disconnect()
        }
    }
}
