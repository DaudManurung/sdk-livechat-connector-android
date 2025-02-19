package com.imi.dolphin.livechat.client

import android.os.*
import android.util.*
import okhttp3.*
import okio.ByteString
import org.json.JSONObject

class WebSocketClient(
    private val wsUrl: String,
    private val wsListener: WebSocketListener? = null
) {
    private var client: OkHttpClient = OkHttpClient()
    var webSocket: WebSocket? = null
    private val listener: WebSocketListener = wsListener ?: object : WebSocketListener() {
        private var reconnectRetryCount = 0
        private val reconnectMaxRetryCount = 3

        override fun onOpen(webSocket: WebSocket, response: Response) {
            reconnectRetryCount = 0
            // Handle connection open
        }

        override fun onMessage(webSocket: WebSocket, text: String) {
            Handler(Looper.getMainLooper()).post {
//                onReceiveMessage(text)
            }
        }

        override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
            // Handle binary message (if needed)
        }

        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
            webSocket.close(code, reason) // Menggunakan kode dan alasan yang diberikan
        }

        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            Log.e("WebSocket", "Error: ${t.message}", t) // Tambahkan logging untuk debugging
        }

        private fun reconnectWebSocket() {
            if (reconnectRetryCount >= reconnectMaxRetryCount) {
                Log.e("WebSocket", "Max retries reached. Stopping reconnection.")
                return
            }

            Handler(Looper.getMainLooper()).postDelayed({
                Log.d("WebSocket", "Reconnecting... Attempt ${reconnectRetryCount + 1}")
                webSocket = WebSocketClient(wsUrl).webSocket
            }, 5000)
        }
    }

    init {
        connect()
    }

    private fun connect() {
        val request = Request.Builder().url(wsUrl).build()
        webSocket = client.newWebSocket(request, listener)
    }

    fun sendMessage(message: String) {
        webSocket?.send(message)
    }

    fun sendBinaryMessage(byteString: ByteString) {
        webSocket?.send(byteString)
    }

    fun startHeartbeat() {
        val handler = Handler(Looper.getMainLooper())
        val runnable = object : Runnable {
            override fun run() {
                if (webSocket != null) {
                    webSocket?.send(JSONObject().apply {
                        put("type", "PING")
                    }.toString())
                }
                handler.postDelayed(this, 10000)
            }
        }
        handler.post(runnable)
    }

    fun close(code: Int = 1000, reason: String? = null) {
        webSocket?.close(code, reason)
    }
}
