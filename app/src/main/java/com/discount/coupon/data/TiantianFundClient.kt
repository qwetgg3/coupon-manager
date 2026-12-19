
package com.discount.coupon.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 天天基金移动端历史净值接口。
 * 使用 POST 请求获取历史净值。
 */
class TiantianFundClient {

    suspend fun history(
        code: String,
        pageSize: Int = 90
    ): List<FundNav> = withContext(Dispatchers.IO) {

        require(code.matches(Regex("\\d{6}"))) {
            "基金代码必须为 6 位数字"
        }

        val size = pageSize.coerceIn(1, 200)

        val url = URL(
            "https://fundmobapi.eastmoney.com/FundMNewApi/FundMNHisNetList"
        )

        val params = listOf(
            "FCODE" to code,
            "pageIndex" to "1",
            "pageSize" to size.toString(),
            "deviceid" to "coupon-manager-android",
            "version" to "6.2.4",
            "plat" to "Android"
        )

        val requestBody = params.joinToString("&") { (key, value) ->
            "${URLEncoder.encode(key, "UTF-8")}=" +
                URLEncoder.encode(value, "UTF-8")
        }

        val connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 20000
            doOutput = true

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
                "application/json, text/plain, */*"
            )
            setRequestProperty(
                "Content-Type",
                "application/x-www-form-urlencoded; charset=UTF-8"
            )
        }

        try {
            connection.outputStream.use { output ->
                output.write(requestBody.toByteArray(Charsets.UTF_8))
            }

            val status = connection.responseCode

            val responseStream = if (status in 200..299) {
                connection.inputStream
            } else {
                connection.errorStream
            }

            val body = responseStream?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                ?: ""

            if (status !in 200..299) {
                error("基金净值请求失败：HTTP $status，$body")
            }

            val root = JSONObject(body)

            val errorCode = root.optInt("ErrCode", 0)
            if (errorCode != 0) {
                error(
                    "基金数据接口返回错误：ErrCode=$errorCode，" +
                        root.optString("ErrMsg")
                )
            }

            val rows = root.optJSONArray("Datas")
                ?: error("基金数据格式异常：缺少 Datas，返回内容：$body")

            val result = buildList {
                for (i in 0 until rows.length()) {
                    val row = rows.optJSONObject(i) ?: continue

                    val date = row.optString("FSRQ")
                    val unit = row.optString("DWJZ")
                        .toDoubleOrNull()

                    if (date.isBlank() || unit == null || unit <= 0.0) {
                        continue
                    }

                    add(
                        FundNav(
                            code = code,
                            navDate = date,
                            unitNav = unit,
                            accumulatedNav = row.optString("LJJZ")
                                .toDoubleOrNull(),
                            dailyGrowthRate = row.optString("JZZZL")
                                .replace("%", "")
                                .toDoubleOrNull()
                        )
                    )
                }
            }

            if (result.isEmpty()) {
                error("基金 $code 没有取得有效历史净值数据")
            }

            result

        } finally {
            connection.disconnect()
        }
    }
}
