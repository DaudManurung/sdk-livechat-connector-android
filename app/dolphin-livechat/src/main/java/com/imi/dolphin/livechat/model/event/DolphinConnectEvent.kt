package com.imi.dolphin.livechat.model.event

data class DolphinConnectEvent(val status: ConnectStatus, val message: String? = null,) {
    enum class ConnectStatus {
        SUCCESS, FAILED, CLOSE
    }
}

