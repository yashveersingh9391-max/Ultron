package com.ultron.assistant

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.Locale

class UltronVoiceManager(
    private val context: Context,
    private val config: UltronConfig,
    private val onPartialOrFinalResult: (String, Boolean) -> Unit,
    private val onListeningStateChanged: (Boolean) -> Unit
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = TextToSpeech(context, this)
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private val httpClient = OkHttpClient()
    private var mediaPlayer: MediaPlayer? = null

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        if (ttsReady) {
            tts?.language = Locale.US
            tts?.setPitch(config.ttsPitch)
            tts?.setSpeechRate(config.ttsRate)
        }
    }

    fun startListening() {
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onPartialOrFinalResult("Speech recognition unavailable on this device.", true)
            return
        }
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(context).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = onListeningStateChanged(true)
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() = onListeningStateChanged(false)
                override fun onError(error: Int) {
                    onListeningStateChanged(false)
                }
                override fun onResults(results: Bundle?) {
                    onListeningStateChanged(false)
                    val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    val text = matches?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) onPartialOrFinalResult(text, true)
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        ?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) onPartialOrFinalResult(text, false)
                }
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
        }
        speechRecognizer?.startListening(intent)
    }

    fun speak(text: String) {
        when (config.voiceProvider) {
            "ELEVENLABS" -> speakWithElevenLabs(text)
            "CUSTOM_URL" -> speakWithCustomUrl(text)
            else -> speakWithAndroidTts(text)
        }
    }

    private fun speakWithAndroidTts(text: String) {
        if (!ttsReady) return
        tts?.setPitch(config.ttsPitch)
        tts?.setSpeechRate(config.ttsRate)
        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ultron_utt")
    }

    private fun speakWithElevenLabs(text: String) {
        val key = config.customVoiceApiKey
        val voiceId = config.customVoiceId
        if (key.isBlank() || voiceId.isBlank()) {
            speakWithAndroidTts(text)
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val url = "https://api.elevenlabs.io/v1/text-to-speech/$voiceId"
                val payload = JSONObject().apply {
                    put("text", text)
                    put("model_id", "eleven_multilingual_v2")
                }.toString()
                val req = Request.Builder()
                    .url(url)
                    .addHeader("xi-api-key", key)
                    .addHeader("Accept", "audio/mpeg")
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes()
                    if (resp.isSuccessful && bytes != null) {
                        playAudioBytes(bytes)
                    } else {
                        speakWithAndroidTts(text)
                    }
                }
            } catch (_: Exception) {
                speakWithAndroidTts(text)
            }
        }
    }

    private fun speakWithCustomUrl(text: String) {
        val endpoint = config.customVoiceUrl
        if (endpoint.isBlank()) {
            speakWithAndroidTts(text)
            return
        }
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val payload = JSONObject().apply {
                    put("text", text)
                    put("voice_id", config.customVoiceId)
                }.toString()
                val req = Request.Builder()
                    .url(endpoint)
                    .apply {
                        if (config.customVoiceApiKey.isNotBlank()) {
                            addHeader("Authorization", "Bearer ${config.customVoiceApiKey}")
                        }
                    }
                    .post(payload.toRequestBody("application/json".toMediaType()))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    val bytes = resp.body?.bytes()
                    if (resp.isSuccessful && bytes != null) {
                        playAudioBytes(bytes)
                    } else {
                        speakWithAndroidTts(text)
                    }
                }
            } catch (_: Exception) {
                speakWithAndroidTts(text)
            }
        }
    }

    private fun playAudioBytes(bytes: ByteArray) {
        val tmp = File(context.cacheDir, "ultron_voice.mp3")
        tmp.writeBytes(bytes)
        mediaPlayer?.release()
        mediaPlayer = MediaPlayer().apply {
            setDataSource(tmp.absolutePath)
            prepare()
            start()
        }
    }

    fun release() {
        speechRecognizer?.destroy()
        tts?.shutdown()
        mediaPlayer?.release()
    }
}
