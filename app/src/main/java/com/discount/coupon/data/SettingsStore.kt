package com.discount.coupon.data

import android.content.Context
import com.discount.coupon.ai.DeepSeekClient
import com.discount.coupon.util.Crypto

class SettingsStore(context: Context) {

    private val prefs = context.getSharedPreferences("discount_settings", Context.MODE_PRIVATE)

    var apiKey: String
        get() {
            val stored = prefs.getString(KEY_API, null) ?: return ""
            val plain = Crypto.decrypt(stored)
            if (plain == null) {
                // Keystore key was invalidated (e.g. restored backup): drop the unreadable value.
                prefs.edit().remove(KEY_API).apply()
                return ""
            }
            return plain
        }
        set(value) {
            val trimmed = value.trim()
            prefs.edit().apply {
                if (trimmed.isEmpty()) remove(KEY_API)
                else putString(KEY_API, Crypto.encrypt(trimmed))
            }.apply()
        }

    var model: String
        get() = prefs.getString(KEY_MODEL, null)?.takeIf { it.isNotBlank() }
            ?: DeepSeekClient.DEFAULT_MODEL
        set(value) {
            prefs.edit().putString(KEY_MODEL, value.trim().ifBlank { DeepSeekClient.DEFAULT_MODEL }).apply()
        }

    val hasApiKey: Boolean get() = apiKey.isNotBlank()

    companion object {
        private const val KEY_API = "deepseek_api_key_enc"
        private const val KEY_MODEL = "deepseek_model"
    }
}
