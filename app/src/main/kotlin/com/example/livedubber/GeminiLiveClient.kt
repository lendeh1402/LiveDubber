package com.example.livedubber

import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class LiveSessionConfig(
    val apiKey: String,
    val voiceName: String = "Puck",
    val targetLanguage: String = "Persian",
    val accent: String = "معیار / پیش‌فرض",
    val dubbingMode: String = "AUDIO_AND_SUBTITLES" // AUDIO_AND_SUBTITLES | AUDIO_ONLY | SUBTITLES_ONLY
)

private fun toBcp47LanguageCode(language: String): String {
    return when (language.lowercase()) {
        "persian", "fa", "farsi" -> "fa"
        "english", "en" -> "en"
        "arabic", "ar" -> "ar"
        "spanish", "es" -> "es"
        "french", "fr" -> "fr"
        else -> "fa"
    }
}

class GeminiLiveClient(
    private val config: LiveSessionConfig,
    private val onStatus: (String) -> Unit,
    private val onTextReceived: (String) -> Unit = {},
    private val onAudioReceived: (ByteArray) -> Unit = {},
    private val onSessionEnded: (String) -> Unit = {}
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null

    @Volatile
    private var isConnected = false

    fun connect() {
        val cleanKey = config.apiKey.trim()
        if (cleanKey.isEmpty()) {
            onStatus("کلید API وارد نشده است")
            return
        }

        val url =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", cleanKey)
            .build()

        onStatus("در حال اتصال به Gemini Live...")

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true

                val langCode = toBcp47LanguageCode(config.targetLanguage)

                val systemInstructionText = buildString {
                    append("You are a real-time live dubbing and translation engine. ")
                    append("Translate incoming speech directly into ")
                    append(config.targetLanguage)
                    append(" (language code: ").append(langCode).append("). ")
                    if (config.accent.isNotBlank() && config.accent != "معیار / پیش‌فرض") {
                        append("Use style/tone: ").append(config.accent).append(". ")
                    }
                    append("Output only the translated speech clearly and naturally.")
                }

                val translationObj = JSONObject().apply {
                    put("targetLanguageCode", langCode)
                    put("echoTargetLanguage", true)
                }

                val generationConfigObj = JSONObject().apply {
                    put("translationConfig", translationObj)
                    if (config.dubbingMode != "SUBTITLES_ONLY") {
                        put("speechConfig", JSONObject().apply {
                            put("voiceConfig", JSONObject().apply {
                                put("prebuiltVoiceConfig", JSONObject().apply {
                                    put("voiceName", config.voiceName)
                                })
                            })
                        })
                    }
                }

                val setup = JSONObject().apply {
                    put("setup", JSONObject().apply {
                        put("model", "models/gemini-4-live-translate")
                        put("generationConfig", generationConfigObj)
                        if (config.dubbingMode != "AUDIO_ONLY") {
                            put("outputAudioTranscription", JSONObject())
                        }
                        put("systemInstruction", JSONObject().apply {
                            put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", systemInstructionText))
                            )
                        })
                    })
                }

                webSocket.send(setup.toString())
                onStatus("متصل شد — در حال گوش دادن برای دوبله")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val root = JSONObject(text)

                    if (root.has("error")) {
                        val errMsg = root.optJSONObject("error")?.optString("message")
                            ?: "خطای سرور جمینای"
                        onStatus("خطای API: $errMsg")
                        return
                    }

                    val serverContent = root.optJSONObject("serverContent") ?: return

                    // دریافت زیرنویس خروجی ترجمه اگر ارسال شود
                    val outTranscript = serverContent
                        .optJSONObject("outputTranscription")
                        ?.optString("text")
                        .orEmpty()
                    if (outTranscript.isNotBlank()) {
                        onTextReceived(outTranscript)
                    }

                    val parts = serverContent
                        .optJSONObject("modelTurn")
                        ?.optJSONArray("parts") ?: return

                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue

                        val replyText = part.optString("text").orEmpty()
                        if (replyText.isNotBlank()) {
                            onTextReceived(replyText)
                        }

                        val inlineData = part.optJSONObject("inlineData")
                        val mimeType = inlineData?.optString("mimeType").orEmpty()
                        val base64Audio = inlineData?.optString("data").orEmpty()
                        if (mimeType.startsWith("audio/pcm") && base64Audio.isNotBlank()) {
                            val pcmBytes = Base64.decode(base64Audio, Base64.DEFAULT)
                            onAudioReceived(pcmBytes)
                        }
                    }
                } catch (e: Exception) {
                    onStatus("خطای پردازش پیام: ${e.message ?: "نامشخص"}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                val codePart = response?.code?.let { " (کد $it)" } ?: ""
                val msg = t.message?.takeIf { it.isNotBlank() } ?: "خطای شبکه یا timeout"
                val fullStatus = "خطا$codePart: $msg"
                onStatus(fullStatus)
                onSessionEnded(fullStatus)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                val msg = if (reason.isNotBlank()) "اتصال بسته شد ($code): $reason" else "اتصال بسته شد ($code)"
                onStatus(msg)
                onSessionEnded(msg)
            }
        })
    }

    fun sendAudioPcm(pcm16kMonoBytes: ByteArray) {
        if (!isConnected || pcm16kMonoBytes.isEmpty()) return
        val encoded = Base64.encodeToString(pcm16kMonoBytes, Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("audio", JSONObject().apply {
                    put("data", encoded)
                    put("mimeType", "audio/pcm;rate=16000")
                })
            })
        }
        webSocket?.send(payload.toString())
    }

    fun disconnect() {
        isConnected = false
        webSocket?.close(1000, "Disconnected")
        webSocket = null
    }
}
