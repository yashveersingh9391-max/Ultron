package com.ultron.assistant

import android.content.Context
import android.content.SharedPreferences

class UltronConfig(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("ultron_config", Context.MODE_PRIVATE)

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var llmProvider: String
        get() = prefs.getString("llm_provider", "GEMINI") ?: "GEMINI"
        set(value) = prefs.edit().putString("llm_provider", value).apply()

    var voiceProvider: String
        get() = prefs.getString("voice_provider", "ANDROID_TTS") ?: "ANDROID_TTS"
        set(value) = prefs.edit().putString("voice_provider", value).apply()

    var customVoiceApiKey: String
        get() = prefs.getString("custom_voice_api_key", "") ?: ""
        set(value) = prefs.edit().putString("custom_voice_api_key", value.trim()).apply()

    var customVoiceId: String
        get() = prefs.getString("custom_voice_id", "") ?: ""
        set(value) = prefs.edit().putString("custom_voice_id", value.trim()).apply()

    var customVoiceUrl: String
        get() = prefs.getString("custom_voice_url", "") ?: ""
        set(value) = prefs.edit().putString("custom_voice_url", value.trim()).apply()

    var ttsPitch: Float
        get() = prefs.getFloat("tts_pitch", 0.72f)
        set(value) = prefs.edit().putFloat("tts_pitch", value).apply()

    var ttsRate: Float
        get() = prefs.getFloat("tts_rate", 0.95f)
        set(value) = prefs.edit().putFloat("tts_rate", value).apply()
}
