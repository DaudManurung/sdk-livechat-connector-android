package com.imi.dolphin.livechat.helper

internal object DolphinLiveChatHelper {

    fun convertHttpUrlToWsUrl(httpUrl: String): String {
        return when {
            httpUrl.startsWith("https://") -> httpUrl.replace("https://", "wss://")
            httpUrl.startsWith("http://") -> httpUrl.replace("http://", "ws://")
            else -> httpUrl
        }
    }

}
