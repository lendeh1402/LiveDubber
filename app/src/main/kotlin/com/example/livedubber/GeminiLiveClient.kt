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
    val dubbingMode: String = "AUDIO_AND_SUBTITLES",
    val modelName: String = "models/gemini-4-live"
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
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null

    @Volatile
    private var isConnected = false

    @Volatile
    private var sentAudioChunks = 0

    fun connect() {
        val cleanKey = config.apiKey.trim()
        if (cleanKey.isEmpty()) {
            onStatus("کلید API وارد نشده است")
            return
        }

        sentAudioChunks = 0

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
                    append("You are a real-time live dubbing and translation assistant. ")
                    append("Listen to incoming speech and immediately translate/dub it naturally into ")
                    append(config.targetLanguage)
                    append(" (code: ").append(langCode).append("). ")
                    if (config.accent.isNotBlank() && config.accent != "معیار / پیش‌فرض") {
                        append("Style/accent: ").append(config.accent).append(". ")
                    }
                    append("Respond ONLY with the translated speech in ").append(config.targetLanguage).append(".")
                }

                val modalities = JSONArray().apply {
                    when (config.dubbingMode) {
                        "AUDIO_ONLY" -> put("AUDIO")
                        "SUBTITLES_ONLY" -> put("TEXT")
                        else -> {
                            put("AUDIO")
                            put("TEXT")
                        }
                    }
                }

                val generationConfigObj = JSONObject().apply {
                    put("responseModalities", modalities)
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
                        put("model", config.modelName)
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
                onStatus("متصل شد — در حال گوش دادن...")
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

                    if (root.has("setupComplete")) {
                        onStatus("آماده دریافت صدا — صحبت کنید یا صدا پخش کنید")
                        return
                    }

                    val serverContent = root.optJSONObject("serverContent")
                    if (serverContent == null) {
                        onStatus("پیام از سرور: ${text.take(60)}")
                        return
                    }

                    val outTranscript = serverContent
                        .optJSONObject("outputTranscription")
                        ?.optString("text")
                        .orEmpty()
                    if (outTranscript.isNotBlank()) {
                        onStatus("در حال پخش دوبله فارسی...")
                        onTextReceived(outTranscript)
                    }

                    val parts = serverContent
                        .optJSONObject("modelTurn")
                        ?.optJSONArray("parts")
                    if (parts == null) {
                        if (serverContent.optBoolean("turnComplete", false)) {
                            onStatus("منتظر دریافت صدا...")
                        }
                        return
                    }

                    for (i in 0 until parts.length()) {
                        val part = parts.optJSONObject(i) ?: continue

                        val replyText = part.optString("text").orEmpty()
                        if (replyText.isNotBlank()) {
                            onStatus("در حال پخش دوبله فارسی...")
                            onTextReceived(replyText)
                        }

                        val inlineData = part.optJSONObject("inlineData")
                        val mimeType = inlineData?.optString("mimeType").orEmpty()
                        val base64Audio = inlineData?.optString("data").orEmpty()
                        if (mimeType.startsWith("audio/pcm") && base64Audio.isNotBlank()) {
                            val pcmBytes = Base64.decode(base64Audio, Base64.DEFAULT)
                            onStatus("در حال پخش دوبله فارسی...")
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
        sentAudioChunks++
        if (sentAudioChunks == 1) {
            onStatus("در حال ارسال صدا به جمینای...")
        }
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
