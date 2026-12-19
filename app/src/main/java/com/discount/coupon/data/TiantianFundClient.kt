package com.discount.coupon.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 天天基金网页使用的历史净值数据接口。该接口属于网页数据服务，非正式开放 API，可能调整或限流。 */
class TiantianFundClient {
    suspend fun history(code: String, pageSize: Int = 90): List<FundNav> = withContext(Dispatchers.IO) {
        require(code.matches(Regex("\\d{6}"))) { "基金代码必须为 6 位数字" }
        val url = URL("https://api.fund.eastmoney.com/f10/lsjz?" +
            "fundCode=${URLEncoder.encode(code, "UTF-8")}&pageIndex=1&pageSize=$pageSize&startDate=&endDate=")
        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 12000
            readTimeout = 15000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36")
            setRequestProperty("Referer", "https://fund.eastmoney.com/$code.html")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        try {
            val status = connection.responseCode
            if (status !in 200..299) error("天天基金数据请求失败：HTTP $status")
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONObject(body)
            val data = root.optJSONObject("Data") ?: error("数据格式变化：缺少 Data")
            val rows = data.optJSONArray("LSJZList") ?: error("该基金暂无历史净值或接口格式已变化")
            buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.getJSONObject(i)
                    val date = row.optString("净值日期")
                    val unit = row.optString("单位净值").toDoubleOrNull()
                    if (date.isBlank() || unit == null || unit <= 0.0) continue
                    add(FundNav(
                        code = code,
                        navDate = date,
                        unitNav = unit,
                        accumulatedNav = row.optString("累计净值").toDoubleOrNull(),
                        dailyGrowthRate = row.optString("日增长率").replace("%", "").toDoubleOrNull(),
                    ))
                }
            }
        } finally { connection.disconnect() }
    }
}
