package com.discount.coupon.ai

import android.os.SystemClock
import com.discount.coupon.util.DateUtils
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * DeepSeek official API client (OpenAI-compatible chat completions + JSON output).
 * Only the OCR text is sent — the coupon photo never leaves the device.
 */
class DeepSeekClient {

    data class ConnectionTest(val latencyMs: Long, val reply: String)

    suspend fun extract(apiKey: String, model: String, ocrText: String): CouponExtraction =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) throw DeepSeekException("请先在设置中填写 DeepSeek API Key")
            val today = LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            val messages = JSONArray()
                .put(JSONObject().put("role", "system").put("content", SYSTEM_PROMPT))
                .put(
                    JSONObject().put(
                        "role",
                        "user"
                    ).put("content", buildUserPrompt(today, ocrText.take(6000)))
                )
            val body = baseBody(apiKey, model)
                .put("messages", messages)
                .put("response_format", JSONObject().put("type", "json_object"))
                .put("max_tokens", 1600)
            val content = post(apiKey, body)
            parseExtraction(content)
        }

    suspend fun testConnection(apiKey: String, model: String): ConnectionTest =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) throw DeepSeekException("请先填写 API Key")
            val started = SystemClock.elapsedRealtime()
            val messages = JSONArray().put(
                JSONObject().put("role", "user").put("content", "只回复两个字母：OK")
            )
            val body = baseBody(apiKey, model)
                .put("messages", messages)
                .put("max_tokens", 16)
            val reply = post(apiKey, body).trim()
            ConnectionTest(SystemClock.elapsedRealtime() - started, reply)
        }

    private fun baseBody(apiKey: String, model: String): JSONObject {
        val resolved = model.trim().ifBlank { DEFAULT_MODEL }
        val body = JSONObject()
            .put("model", resolved)
            .put("stream", false)
        if (supportsThinkingSwitch(resolved)) {
            // Extraction does not need chain-of-thought; disabling it keeps latency and cost low.
            body.put("thinking", JSONObject().put("type", "disabled"))
        }
        return body
    }

    private fun supportsThinkingSwitch(model: String): Boolean =
        model.contains("flash", ignoreCase = true) || model.contains("v4", ignoreCase = true)

    private fun post(apiKey: String, body: JSONObject): String {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 20_000
                readTimeout = 90_000
                doOutput = true
                useCaches = false
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Authorization", "Bearer ${apiKey.trim()}")
            }
            connection.outputStream.use { output ->
                output.write(body.toString().toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val payload = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()

            if (status !in 200..299) {
                throw DeepSeekException(friendlyError(status, payload), status)
            }
            val content = runCatching {
                JSONObject(payload)
                    .getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .optString("content")
            }.getOrElse {
                throw DeepSeekException("无法解析 DeepSeek 返回内容，请重试")
            }
            if (content.isBlank()) {
                throw DeepSeekException("DeepSeek 未返回有效内容，请重试")
            }
            return content
        } catch (e: DeepSeekException) {
            throw e
        } catch (e: SocketTimeoutException) {
            throw DeepSeekException("请求超时，请检查网络后重试")
        } catch (e: UnknownHostException) {
            throw DeepSeekException("网络不可用，请检查网络连接")
        } catch (e: SSLException) {
            throw DeepSeekException("安全连接失败，请检查网络或代理设置")
        } catch (e: IOException) {
            throw DeepSeekException("网络请求失败：${e.message ?: "未知错误"}")
        } catch (e: Exception) {
            throw DeepSeekException("调用失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            connection?.disconnect()
        }
    }

    private fun friendlyError(status: Int, payload: String): String {
        val detail = runCatching {
            JSONObject(payload).optJSONObject("error")?.optString("message").orEmpty()
        }.getOrDefault("")
        return when (status) {
            400 -> "请求被拒绝${if (detail.isNotBlank()) "：$detail" else ""}"
            401 -> "API Key 无效或已过期，请到设置中检查"
            402 -> "DeepSeek 账户余额不足，请充值后重试"
            422 -> "请求参数有误，请检查模型名称"
            429 -> "请求太频繁，请稍后重试"
            in 500..599 -> "DeepSeek 服务暂时不可用（HTTP $status），请稍后重试"
            else -> "调用失败（HTTP $status）${if (detail.isNotBlank()) "：$detail" else ""}"
        }
    }

    private fun parseExtraction(content: String): CouponExtraction {
        val jsonText = extractJsonObject(content)
            ?: throw DeepSeekException("DeepSeek 返回的内容无法解析为 JSON")
        val json = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            throw DeepSeekException("DeepSeek 返回的 JSON 格式有误")
        }
        val today = LocalDate.now()
        val expireAt = DateUtils.parseDate(textValue(json, "expireDate"))?.let { date ->
            // Guard against a model hallucinating a date years away.
            if (date.year in (today.year - 1)..(today.year + 5)) DateUtils.endOfDay(date) else null
        }
        return CouponExtraction(
            platform = textValue(json, "platform").ifBlank { "其他" },
            title = textValue(json, "title"),
            amount = numberValue(json, "amount").coerceIn(0.0, 1_000_000.0),
            threshold = numberValue(json, "threshold").coerceIn(0.0, 1_000_000.0),
            expireAt = expireAt,
            note = textValue(json, "note"),
            category = textValue(json, "category"),
        )
    }

    private fun extractJsonObject(content: String): String? {
        var text = content.trim()
        if (text.startsWith("```")) {
            text = text.removePrefix("```json").removePrefix("```").trim()
            if (text.endsWith("```")) text = text.dropLast(3).trim()
        }
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return text.substring(start, end + 1)
    }

    private fun textValue(json: JSONObject, key: String): String {
        val value = json.opt(key) ?: return ""
        if (value == JSONObject.NULL) return ""
        return value.toString().trim().let { if (it.equals("null", true)) "" else it }
    }

    private fun numberValue(json: JSONObject, key: String): Double {
        return when (val value = json.opt(key)) {
            is Number -> value.toDouble()
            is String -> value.replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }

    private fun buildUserPrompt(today: String, ocrText: String): String = buildString {
        append("今天是 ")
        append(today)
        append("。以下是从优惠券图片中识别出的原始文字（可能存在错字或乱序）：\n")
        append("\"\"\"\n")
        append(ocrText)
        append("\n\"\"\"\n")
        append("请提取优惠券信息，并按要求只输出 json。")
    }

    companion object {
        const val DEFAULT_MODEL = "deepseek-flash"
        private const val ENDPOINT = "https://api.deepseek.com/chat/completions"

        private val SYSTEM_PROMPT = """
            你是专业的优惠券信息提取助手。用户会提供一张优惠券图片的 OCR 文字，其中可能包含噪声、错字或多余内容。
            请提取真实存在的优惠券信息，只输出一个 json 对象，不要输出解释、markdown 或代码块。

            json 格式示例：
            {"platform":"美团","title":"外卖满30减10","amount":10,"threshold":30,"expireDate":"2026-12-31","note":"限外卖使用","category":"外卖"}

            字段要求：
            - platform：平台或商家名称（如 美团、饿了么、京东、淘宝、拼多多、肯德基、麦当劳、瑞幸咖啡、滴滴、中石化），无法判断时填 "其他"。
            - title：不超过 20 字的简短标题。
            - amount：优惠金额（数字，单位元），无法判断时填 0。满减券取减免金额，例如“满100减30”是 amount=30、threshold=100。
            - threshold：使用门槛金额（数字，单位元），无门槛填 0。
            - expireDate：有效期截止日期，格式 yyyy-MM-dd；没有明确日期填 null；只有“30天内有效”等相对描述时，按今天推算。
            - note：使用限制等补充信息，没有填 ""。
            - category：分类（外卖、电商、出行、餐饮、商超、娱乐、其他）。

            只提取文字中确实存在的信息，不要编造。金额必须是数字类型。
        """.trimIndent()
    }
}
