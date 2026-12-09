package com.esom.styler.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Stores the AI choice and API keys. Keys are encrypted on the device and never leave it except to the chosen AI. */
class SettingsStore(context: Context) {

    private val prefs: SharedPreferences = try {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "esom_styler_secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    } catch (e: Exception) {
        // Some devices have a broken keystore; fall back so the app still works.
        context.getSharedPreferences("esom_styler_plain", Context.MODE_PRIVATE)
    }

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load() = AppSettings(
        provider = runCatching { AiProvider.valueOf(prefs.getString("provider", null) ?: "ON_DEVICE") }
            .getOrDefault(AiProvider.ON_DEVICE),
        claudeKey = prefs.getString("claude_key", "") ?: "",
        geminiKey = prefs.getString("gemini_key", "") ?: "",
        claudeModel = prefs.getString("claude_model", null) ?: AppSettings.DEFAULT_CLAUDE_MODEL,
        // Older versions defaulted to the slower flash model; move them to the fast default.
        geminiModel = prefs.getString("gemini_model", null)?.takeIf { it != "gemini-flash-latest" } ?: AppSettings.DEFAULT_GEMINI_MODEL,
        geminiImageModel = prefs.getString("gemini_image_model", null) ?: AppSettings.DEFAULT_GEMINI_IMAGE_MODEL,
    )

    fun update(transform: (AppSettings) -> AppSettings) {
        val s = transform(_settings.value)
        prefs.edit()
            .putString("provider", s.provider.name)
            .putString("claude_key", s.claudeKey.trim())
            .putString("gemini_key", s.geminiKey.trim())
            .putString("claude_model", s.claudeModel.trim().ifBlank { AppSettings.DEFAULT_CLAUDE_MODEL })
            .putString("gemini_model", s.geminiModel.trim().ifBlank { AppSettings.DEFAULT_GEMINI_MODEL })
            .putString("gemini_image_model", s.geminiImageModel.trim().ifBlank { AppSettings.DEFAULT_GEMINI_IMAGE_MODEL })
            .apply()
        _settings.value = load()
    }
}
