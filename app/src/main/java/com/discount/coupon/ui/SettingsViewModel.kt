package com.discount.coupon.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.discount.coupon.DiscountApp
import com.discount.coupon.ai.DeepSeekClient
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(application: Application) : AndroidViewModel(application) {

    data class DataStats(
        val total: Int = 0,
        val used: Int = 0,
        val imageBytes: Long = 0,
    )

    private val container = (application as DiscountApp).container
    private val settings = container.settings
    private val repository = container.repository
    private val ai = container.ai

    var apiKeyInput by mutableStateOf(settings.apiKey)
    var modelInput by mutableStateOf(settings.model)
    var showKey by mutableStateOf(false)

    var savedMessage by mutableStateOf<String?>(null)
        private set
    var testing by mutableStateOf(false)
        private set
    var testMessage by mutableStateOf<String?>(null)
        private set
    var testOk by mutableStateOf<Boolean?>(null)
        private set

    var stats by mutableStateOf(DataStats())
        private set
    var clearing by mutableStateOf(false)
        private set
    var backupBusy by mutableStateOf(false)
        private set
    var backupMessage by mutableStateOf<String?>(null)
        private set

    init {
        refreshStats()
    }

    fun toggleKeyVisibility() {
        showKey = !showKey
    }

    fun save() {
        savedMessage = try {
            settings.apiKey = apiKeyInput
            settings.model = modelInput
            "已保存，API Key 已使用 Android Keystore 加密存储"
        } catch (t: Throwable) {
            "保存失败：${t.message ?: "无法访问安全存储"}"
        }
    }

    fun resetModel() {
        modelInput = DeepSeekClient.DEFAULT_MODEL
    }

    fun test() {
        if (testing) return
        save()
        testing = true
        testMessage = null
        testOk = null
        viewModelScope.launch {
            try {
                val result = ai.testConnection(settings.apiKey, settings.model)
                testOk = true
                testMessage = "连接成功，用时 ${result.latencyMs} ms" +
                    if (result.reply.isNotBlank()) "（模型回复：${result.reply.take(20)}）" else ""
            } catch (t: Throwable) {
                testOk = false
                testMessage = t.message ?: "连接失败"
            } finally {
                testing = false
            }
        }
    }

    fun refreshStats() {
        viewModelScope.launch {
            val all = runCatching { repository.coupons.first() }.getOrDefault(emptyList())
            stats = DataStats(
                total = all.size,
                used = all.count { it.statusEnum == CouponStatus.USED },
                imageBytes = ImageStore.storageBytes(getApplication()),
            )
        }
    }

    /** 通过系统文件选择器导出完整备份（JSON，含图片、补录与基金实投记录）。 */
    fun exportTo(uri: Uri) {
        if (backupBusy) return
        viewModelScope.launch {
            backupBusy = true
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = repository.exportJson()
                    val stream = getApplication<Application>().contentResolver
                        .openOutputStream(uri, "wt") ?: error("无法打开所选文件")
                    stream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    json.length
                }
            }
            backupBusy = false
            backupMessage = result.fold(
                onSuccess = { "已导出备份（含优惠券、补录、基金实投记录和图片）" },
                onFailure = { "导出失败：${it.message ?: "未知错误"}" },
            )
        }
    }

    /** 从用户选择的备份文件导入，覆盖当前全部数据。 */
    fun importFrom(uri: Uri) {
        if (backupBusy) return
        viewModelScope.launch {
            backupBusy = true
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val json = getApplication<Application>().contentResolver
                        .openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: error("无法读取所选文件")
                    repository.importJson(json)
                }
            }
            backupBusy = false
            backupMessage = result.fold(
                onSuccess = {
                    "导入成功：优惠券 ${it.coupons} 张、补录 ${it.manualSavings} 条、基金实投 ${it.fundInvestments} 笔"
                },
                onFailure = { "导入失败：${it.message ?: "文件格式不正确"}" },
            )
            refreshStats()
        }
    }

    fun clearAll(onDone: () -> Unit) {
        if (clearing) return
        viewModelScope.launch {
            clearing = true
            runCatching { repository.clearAll() }
            clearing = false
            refreshStats()
            onDone()
        }
    }
}
