package com.discount.coupon.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.discount.coupon.DiscountApp
import com.discount.coupon.ai.CouponExtraction
import com.discount.coupon.data.Coupon
import com.discount.coupon.data.CouponStatus
import com.discount.coupon.ocr.LocalExtractor
import com.discount.coupon.util.DateUtils
import com.discount.coupon.util.ImageStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class RecognitionPhase { IDLE, OCR, AI, DONE }

class AddViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as DiscountApp).container
    private val repository = container.repository
    private val settings = container.settings
    private val ocr = container.ocr
    private val ai = container.ai
    private val appContext = application.applicationContext

    var couponId by mutableStateOf<Long?>(null)
        private set
    var imagePath by mutableStateOf<String?>(null)
        private set
    var originalImagePath by mutableStateOf<String?>(null)
        private set
    var phase by mutableStateOf(RecognitionPhase.IDLE)
        private set
    var importing by mutableStateOf(false)
        private set
    var ocrText by mutableStateOf("")
        private set
    var sourceLabel by mutableStateOf("")
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var saving by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set

    var platform by mutableStateOf("")
    var title by mutableStateOf("")
    var amountText by mutableStateOf("")
    var thresholdText by mutableStateOf("")
    var expireAt by mutableStateOf<Long?>(null)
    var note by mutableStateOf("")
    var status by mutableStateOf(CouponStatus.UNUSED)

    private var createdAt: Long? = null
    private var usedAt: Long? = null
    private var saved = false

    fun loadById(id: Long) {
        if (couponId == id) return
        loading = true
        viewModelScope.launch {
            val coupon = repository.find(id)
            if (coupon == null) {
                error = "优惠券不存在或已被删除"
            } else {
                load(coupon)
            }
            loading = false
        }
    }

    fun load(coupon: Coupon) {
        if (couponId == coupon.id) return
        couponId = coupon.id
        originalImagePath = coupon.imagePath
        imagePath = coupon.imagePath
        platform = coupon.platform
        title = coupon.title
        amountText = DateUtils.money(coupon.amount)
        thresholdText = if (coupon.threshold > 0) DateUtils.money(coupon.threshold) else ""
        expireAt = coupon.expireAt
        note = coupon.note
        status = coupon.statusEnum
        ocrText = coupon.ocrText
        sourceLabel = if (coupon.ocrText.isNotBlank()) "已保存的识别结果" else ""
        createdAt = coupon.createdAt
        usedAt = coupon.usedAt
        phase = RecognitionPhase.DONE
    }

    fun onGalleryPicked(uri: Uri) {
        if (importing) return
        viewModelScope.launch {
            importing = true
            error = null
            try {
                val path = withContext(Dispatchers.IO) { ImageStore.importFromUri(appContext, uri) }
                replaceImage(path)
                recognize()
            } catch (t: Throwable) {
                error = t.message ?: "图片导入失败，请重试"
                phase = RecognitionPhase.DONE
            } finally {
                importing = false
            }
        }
    }

    fun onCameraCaptured(path: String) {
        if (importing) return
        viewModelScope.launch {
            importing = true
            error = null
            try {
                val imported = withContext(Dispatchers.IO) { ImageStore.importFromFile(appContext, path) }
                replaceImage(imported)
                recognize()
            } catch (t: Throwable) {
                error = t.message ?: "照片导入失败，请重试"
                phase = RecognitionPhase.DONE
            } finally {
                importing = false
            }
        }
    }

    private fun replaceImage(path: String) {
        val previous = imagePath
        if (previous != null && previous != originalImagePath) {
            ImageStore.delete(previous)
        }
        imagePath = path
    }

    private suspend fun recognize() {
        val path = imagePath ?: return
        error = null
        phase = RecognitionPhase.OCR
        val text = runCatching { ocr.recognizeFile(path) }.getOrElse { "" }
        if (text.isBlank()) {
            ocrText = ""
            sourceLabel = ""
            phase = RecognitionPhase.DONE
            error = "未能从图片中识别出文字，请手动填写"
            return
        }
        ocrText = text

        if (settings.apiKey.isBlank()) {
            apply(LocalExtractor.extract(text))
            sourceLabel = "本地规则提取"
            phase = RecognitionPhase.DONE
            error = "未配置 DeepSeek API Key，已用本地规则提取，请核对后保存"
            return
        }

        phase = RecognitionPhase.AI
        try {
            val extraction = ai.extract(settings.apiKey, settings.model, text)
            apply(extraction)
            sourceLabel = "DeepSeek 智能提取"
            phase = RecognitionPhase.DONE
        } catch (t: Throwable) {
            apply(LocalExtractor.extract(text))
            sourceLabel = "本地规则提取"
            phase = RecognitionPhase.DONE
            error = "${t.message ?: "DeepSeek 调用失败"}（已用本地规则提取，请核对）"
        }
    }

    fun retryAi() {
        val text = ocrText
        if (text.isBlank()) return
        val key = settings.apiKey
        if (key.isBlank()) {
            error = "请先在设置中填写 DeepSeek API Key"
            return
        }
        if (phase == RecognitionPhase.AI || phase == RecognitionPhase.OCR) return
        viewModelScope.launch {
            error = null
            phase = RecognitionPhase.AI
            try {
                apply(ai.extract(key, settings.model, text))
                sourceLabel = "DeepSeek 智能提取"
                phase = RecognitionPhase.DONE
            } catch (t: Throwable) {
                phase = RecognitionPhase.DONE
                error = "重试失败：${t.message ?: "DeepSeek 调用失败"}"
            }
        }
    }

    private fun apply(extraction: CouponExtraction) {
        val platformValue = extraction.platform.trim()
        if (platformValue.isNotEmpty() && !(platformValue == "其他" && platform.isNotBlank())) {
            platform = platformValue
        }
        if (extraction.title.isNotBlank()) title = extraction.title
        if (extraction.amount > 0) amountText = DateUtils.money(extraction.amount)
        thresholdText = if (extraction.threshold > 0) DateUtils.money(extraction.threshold) else ""
        extraction.expireAt?.let { expireAt = it }
        if (extraction.note.isNotBlank()) note = extraction.note
    }

    fun save(onSaved: () -> Unit) {
        if (saving) return
        val amount = amountText.trim().toDoubleOrNull()
        if (amount == null || amount <= 0.0) {
            error = "请填写大于 0 的优惠金额"
            return
        }
        val threshold = thresholdText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val expiry = expireAt
        val now = System.currentTimeMillis()
        val finalStatus = when {
            status == CouponStatus.UNUSED && expiry != null && expiry < now -> CouponStatus.EXPIRED
            else -> status
        }
        val finalPlatform = platform.trim().ifBlank { "其他" }
        val finalTitle = title.trim().ifBlank {
            if (threshold > 0) "满${DateUtils.money(threshold)}减${DateUtils.money(amount)}"
            else "立减${DateUtils.money(amount)}元"
        }

        saving = true
        viewModelScope.launch {
            try {
                val existing = couponId?.let { repository.find(it) }
                val base = Coupon(
                    platform = finalPlatform,
                    title = finalTitle,
                    amount = amount,
                    threshold = threshold,
                    expireAt = expiry,
                    status = finalStatus.name,
                    imagePath = imagePath,
                    note = note.trim(),
                    ocrText = ocrText,
                    createdAt = createdAt ?: now,
                    updatedAt = now,
                    usedAt = when (finalStatus) {
                        CouponStatus.USED -> usedAt ?: now
                        else -> null
                    },
                )
                if (existing == null) {
                    repository.add(base)
                } else {
                    repository.update(base.copy(id = existing.id))
                }
                val oldImage = originalImagePath
                if (existing != null && oldImage != null && oldImage != imagePath) {
                    ImageStore.delete(oldImage)
                }
                saved = true
                onSaved()
            } catch (t: Throwable) {
                error = "保存失败：${t.message ?: "未知错误"}"
            } finally {
                saving = false
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        val path = imagePath
        if (!saved && path != null && path != originalImagePath) {
            ImageStore.delete(path)
        }
    }
}
