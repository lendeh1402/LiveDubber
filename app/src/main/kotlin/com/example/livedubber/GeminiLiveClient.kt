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
    private val onStatus: (String) -> Unit,
    private val onTextReceived: (String) -> Unit = {}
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
                val setupPayload = JSONObject().apply {
                    put("setup", JSONObject().apply {
                        put("model", "models/gemini-2.0-flash-exp")
                        put("generationConfig", JSONObject().apply {
                            put("responseModalities", JSONArray().put("AUDIO"))
                        })
                    })
                }
                webSocket.send(setupPayload.toString())
                onStatus("متصل شد — جلسه آماده است")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val root = JSONObject(text)
                val parts = root.optJSONObject("serverContent")
                    ?.optJSONObject("modelTurn")
                    ?.optJSONArray("parts") ?: return

                for (i in 0 until parts.length()) {
                    val replyText = parts.optJSONObject(i)?.optString("text").orEmpty()
                    if (replyText.isNotBlank()) {
                        onTextReceived(replyText)
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                val code = response?.code?.let { " (کد $it)" } ?: ""
                onStatus("خطای اتصال$code: ${t.message ?: "نامشخص"}")
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                onStatus("اتصال بسته شد")
            }
        })
    }

    fun disconnect() {
        webSocket?.close(1000, "User disconnected")
        webSocket = null
        onStatus("قطع شد")
    }
}
