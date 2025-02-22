package com.imi.dolphin.livechat.internal.chat.data

class DolphinConnectEvent(val status: ConnectStatus, message: String? = null) {
    var message: String? = message
        private set

    enum class ConnectStatus {
        SUCCESS, FAILED, CLOSE
    }
}

