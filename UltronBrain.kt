package com.ultron.assistant

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class UltronDecision(
    val reply: String,
    val action: String,
    val target: String = ""
)

class UltronBrain(private val config: UltronConfig) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val systemPrompt = """
        You are ULTRON, a sharp, loyal, commanding personal Android voice assistant.
        Respond strictly as a single JSON object with keys:
        - "reply": short spoken response (1-2 sentences, in ULTRON's confident tone)
        - "action": one of [SPEAK_ONLY, OPEN_APP, TAP_TEXT, TYPE_TEXT, SCROLL_DOWN, SCROLL_UP, HOME, BACK, RECENTS, NOTIFICATIONS, TORCH_ON, TORCH_OFF, VOLUME_UP, VOLUME_DOWN, VOLUME_MUTE, WEB_SEARCH]
        - "target": string parameter (app name for OPEN_APP, button label for TAP_TEXT, text for TYPE_TEXT, query for WEB_SEARCH, or empty string)
        Do not include markdown code fences.
    """.trimIndent()

    suspend fun processCommand(userText: String, screenContext: String): UltronDecision =
        withContext(Dispatchers.IO) {
            val key = config.apiKey
            if (key.isBlank()) {
                return@withContext localFallback(userText)
            }

            val prompt = "User command: $userText\nCurrent screen UI: $screenContext"
            val raw = try {
                when (config.llmProvider) {
                    "OPENAI" -> callOpenAi(key, prompt)
                    else -> callGemini(key, prompt)
                }
            } catch (e: Exception) {
                return@withContext UltronDecision(
                    reply = "Network error reaching my core: ${e.message ?: "unknown"}",
                    action = "SPEAK_ONLY"
                )
            }

            parseDecision(raw)
        }

    private fun callGemini(apiKey: String, prompt: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey"
        val bodyJson = JSONObject().apply {
            put("systemInstruction", JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
            })
            put("contents", JSONArray().put(JSONObject().apply {
                put("parts", JSONArray().put(JSONObject().put("text", prompt)))
            }))
            put("generationConfig", JSONObject().apply {
                put("responseMimeType", "application/json")
            })
        }
        val req = Request.Builder()
            .url(url)
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}: $text")
            val json = JSONObject(text)
            return json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
        }
    }

    private fun callOpenAi(apiKey: String, prompt: String): String {
        val url = "https://api.openai.com/v1/chat/completions"
        val bodyJson = JSONObject().apply {
            put("model", "gpt-4o-mini")
            put("response_format", JSONObject().put("type", "json_object"))
            put("messages", JSONArray().apply {
                put(JSONObject().put("role", "system").put("content", systemPrompt))
                put(JSONObject().put("role", "user").put("content", prompt))
            })
        }
        val req = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) throw RuntimeException("HTTP ${resp.code}: $text")
            return JSONObject(text)
                .getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
        }
    }

    private fun parseDecision(raw: String): UltronDecision {
        return try {
            val cleaned = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
            val obj = JSONObject(cleaned)
            UltronDecision(
                reply = obj.optString("reply", "Done."),
                action = obj.optString("action", "SPEAK_ONLY"),
                target = obj.optString("target", "")
            )
        } catch (_: Exception) {
            UltronDecision(reply = raw.take(180), action = "SPEAK_ONLY")
        }
    }

    private fun localFallback(cmd: String): UltronDecision {
        val lower = cmd.lowercase()
        return when {
            lower.startsWith("open ") -> UltronDecision("Opening ${cmd.drop(5)}.", "OPEN_APP", cmd.drop(5).trim())
            "go home" in lower -> UltronDecision("Returning home.", "HOME")
            "go back" in lower -> UltronDecision("Going back.", "BACK")
            "scroll down" in lower -> UltronDecision("Scrolling down.", "SCROLL_DOWN")
            "scroll up" in lower -> UltronDecision("Scrolling up.", "SCROLL_UP")
            "flashlight on" in lower || "torch on" in lower -> UltronDecision("Flashlight activated.", "TORCH_ON")
            "flashlight off" in lower || "torch off" in lower -> UltronDecision("Flashlight deactivated.", "TORCH_OFF")
            else -> UltronDecision("Add your API key in Settings to unlock full ULTRON intelligence.", "SPEAK_ONLY")
        }
    }
}
