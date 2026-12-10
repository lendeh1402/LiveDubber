package com.example.livedubber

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
    private val model: String = "models/gemini-2.0-flash-exp",
    private val systemPrompt: String = "You are a real-time dubbing assistant. Translate and dub incoming speech naturally into Persian.",
    private val onStatus: (String) -> Unit,
    private val onTextReceived: (String) -> Unit,
    private val onAudioBase64Received: (String) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private var webSocket: WebSocket? = null

    fun connect() {
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"

        val request = Request.Builder()
            .url(url)
            .addHeader("x-goog-api-key", apiKey.trim())
            .build()

        onStatus("در حال اتصال...")

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                onStatus("متصل شد — ارسال تنظیمات جلسه")
                sendSetupMessage(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                parseServerMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
                onStatus("در حال بستن اتصال ($code)")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onStatus("اتصال بسته شد")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val codeInfo = response?.code?.let { " (کد $it)" } ?: ""
                onStatus("خطای اتصال$codeInfo: ${t.message ?: "نامشخص"}")
            }
        })
    }

    private fun sendSetupMessage(ws: WebSocket) {
        val setupJson = JSONObject().apply {
            put("setup", JSONObject().apply {
                put("model", model)
                put("generationConfig", JSONObject().apply {
                    put("responseModalities", JSONArray().put("AUDIO"))
                })
                put("systemInstruction", JSONObject().apply {
                    put("parts", JSONArray().put(JSONObject().put("text", systemPrompt)))
                })
            })
        }
        ws.send(setupJson.toString())
        onStatus("جلسه دوبله آماده است")
    }

    fun sendPcm16kAudioBase64(base64Pcm: String) {
        val payload = JSONObject().apply {
            put("realtimeInput", JSONObject().apply {
                put("mediaChunks", JSONArray().put(JSONObject().apply {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", base64Pcm)
                }))
            })
        }
        webSocket?.send(payload.toString())
    }

    private fun parseServerMessage(rawJson: String) {
        val root = JSONObject(rawJson)
        val serverContent = root.optJSONObject("serverContent") ?: return
        val modelTurn = serverContent.optJSONObject("modelTurn") ?: return
        val parts = modelTurn.optJSONArray("parts") ?: return

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            part.optString("text", "").takeIf { it.isNotBlank() }?.let {
                onTextReceived(it)
            }
            part.optJSONObject("inlineData")?.let { inline ->
                val mime = inline.optString("mimeType", "")
                val data = inline.optString("data", "")
                if (mime.startsWith("audio/") && data.isNotBlank()) {
                    onAudioBase64Received(data)
                }
            }
        }
    }

    fun disconnect() {
        webSocket?.close(1000, "Client disconnect")
        webSocket = null
        onStatus("قطع شد")
    }
}
