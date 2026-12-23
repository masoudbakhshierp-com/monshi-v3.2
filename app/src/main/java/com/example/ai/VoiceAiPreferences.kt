package com.example.ai

import android.content.Context
import com.example.data.remote.SecurePrefsHelper

enum class VoiceEngineMode(
    val storageKey: String,
    val title: String,
    val description: String
) {
    OFFLINE_FIRST(
        storageKey = "offline_first",
        title = "ترکیبی هوشمند (بدون فیلترشکن • پیشنهادی ایران)",
        description = "گفتار روی گوشی تشخیص داده می‌شود؛ اگر درگاه ابری بدون فیلترشکن تنظیم باشد از آن استفاده می‌کند وگرنه کاملاً آفلاین روی گوشی تحلیل می‌شود."
    ),
    STRICT_OFFLINE(
        storageKey = "strict_offline",
        title = "کاملاً آفلاین (بدون مصرف اینترنت)",
        description = "تمام مراحل تشخیص گفتار و استخراج سفارش روی خود دستگاه بدون ارتباط با اینترنت انجام می‌شود."
    ),
    IRAN_CLOUD_GATEWAY(
        storageKey = "iran_cloud_gateway",
        title = "درگاه ابری بدون فیلترشکن (سفارشی)",
        description = "اتصال مستقیم به درگاه‌های سازگار با OpenAI داخل ایران (آوالای، گپ‌جی‌پی‌تی، لیارا یا سرور کارخانه) با پشتیبان آفلاین."
    ),
    FIREBASE_GEMINI(
        storageKey = "firebase_gemini",
        title = "Gemini مستقیم (نیازمند VPN در ایران)",
        description = "تحلیل صوت چندوجهی از طریق سرویس Firebase AI Logic؛ در ایران فقط با فیلترشکن فعال قابل دسترس است."
    );

    companion object {
        fun fromKey(raw: String?): VoiceEngineMode =
            entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: OFFLINE_FIRST
    }
}

data class VoiceGatewayPreset(
    val id: String,
    val name: String,
    val baseUrl: String,
    val chatModel: String,
    val audioModel: String
)

class VoiceAiPreferences(context: Context) {

    private val securePrefs = SecurePrefsHelper(context, PREFS_NAME)

    companion object {
        private const val PREFS_NAME = "zm_voice_ai_prefs"
        private const val KEY_MODE = "voice_engine_mode"
        private const val KEY_BASE_URL = "voice_custom_base_url"
        private const val KEY_API_KEY = "voice_custom_api_key"
        private const val KEY_CHAT_MODEL = "voice_custom_chat_model"
        private const val KEY_AUDIO_MODEL = "voice_custom_audio_model"

        const val DEFAULT_CHAT_MODEL = "gpt-4o-mini"
        const val DEFAULT_AUDIO_MODEL = "whisper-1"

        val IRAN_PRESETS = listOf(
            VoiceGatewayPreset(
                id = "avalai",
                name = "آوالای (AvalAI)",
                baseUrl = "https://api.avalai.ir/v1",
                chatModel = "gpt-4o-mini",
                audioModel = "whisper-1"
            ),
            VoiceGatewayPreset(
                id = "gapgpt",
                name = "گپ‌جی‌پی‌تی (GapGPT)",
                baseUrl = "https://api.gapgpt.app/v1",
                chatModel = "gpt-4o-mini",
                audioModel = "whisper-1"
            ),
            VoiceGatewayPreset(
                id = "custom",
                name = "رله سرور شخصی / پنل",
                baseUrl = "",
                chatModel = "gpt-4o-mini",
                audioModel = "whisper-1"
            )
        )
    }

    fun getEngineMode(): VoiceEngineMode =
        VoiceEngineMode.fromKey(securePrefs.getPlainString(KEY_MODE, VoiceEngineMode.OFFLINE_FIRST.storageKey))

    fun setEngineMode(mode: VoiceEngineMode) {
        securePrefs.putPlainString(KEY_MODE, mode.storageKey)
    }

    fun getCustomBaseUrl(): String =
        securePrefs.getPlainString(KEY_BASE_URL, "").trim().removeSuffix("/")

    fun getCustomApiKey(): String =
        securePrefs.getSensitiveString(KEY_API_KEY, "").trim()

    fun getCustomChatModel(): String =
        securePrefs.getPlainString(KEY_CHAT_MODEL, DEFAULT_CHAT_MODEL).trim().ifBlank { DEFAULT_CHAT_MODEL }

    fun getCustomAudioModel(): String =
        securePrefs.getPlainString(KEY_AUDIO_MODEL, DEFAULT_AUDIO_MODEL).trim().ifBlank { DEFAULT_AUDIO_MODEL }

    fun isCustomGatewayConfigured(): Boolean {
        val url = getCustomBaseUrl()
        val key = getCustomApiKey()
        return (url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)) &&
            key.isNotBlank()
    }

    fun saveGatewayConfig(
        mode: VoiceEngineMode,
        baseUrl: String,
        apiKey: String,
        chatModel: String,
        audioModel: String
    ) {
        setEngineMode(mode)
        val cleanUrl = baseUrl.trim().removeSuffix("/")
        securePrefs.putPlainString(KEY_BASE_URL, cleanUrl.ifBlank { null })
        val cleanKey = apiKey.trim()
        securePrefs.putSensitiveString(KEY_API_KEY, cleanKey.ifBlank { null })
        securePrefs.putPlainString(KEY_CHAT_MODEL, chatModel.trim().ifBlank { DEFAULT_CHAT_MODEL })
        securePrefs.putPlainString(KEY_AUDIO_MODEL, audioModel.trim().ifBlank { DEFAULT_AUDIO_MODEL })
    }
}
