package com.imi.dolphin.livechat.event

class DolphinConnectEvent(val status: ConnectStatus, message: String? = null) {
    var message: String? = message
        private set

    enum class ConnectStatus {
        SUCCESS, FAILED, CLOSE
    }
}

