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

class GeminiLiveClient(
    private val apiKey: String,
    private val onStatus: (String) -> Unit,
    private val onTextReceived: (String) -> Unit = {},
    private val onAudioReceived: (ByteArray) -> Unit = {}
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null
    @Volatile
    private var isConnected = false

    fun connect() {
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        val req = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey.trim())
            .build()

        onStatus("در حال اتصال...")

        webSocket = client.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                val setup = JSONObject().apply {
                    put("setup", JSONObject().apply {
                        put("model", "models/gemini-2.0-flash-exp")
                        put("generationConfig", JSONObject().apply {
                            put("responseModalities", JSONArray().put("AUDIO"))
                        })
                    })
                }
                webSocket.send(setup.toString())
                onStatus("متصل شد — آماده ارسال و پخش صدا")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val root = JSONObject(text)
                val parts = root.optJSONObject("serverContent")
                    ?.optJSONObject("modelTurn")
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
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                val code = response?.code?.let { " (کد $it)" } ?: ""
                onStatus("خطا$code: ${t.message ?: "اتصال برقرار نشد"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                onStatus("اتصال بسته شد")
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
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        onStatus("قطع شد")
    }
}
