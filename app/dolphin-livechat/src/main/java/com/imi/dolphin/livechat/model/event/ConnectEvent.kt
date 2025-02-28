package com.imi.dolphin.livechat.model.event

data class ConnectEvent(
    val message: String? = null,
    val status: Status,
) {
    enum class Status {
        SUCCESS, FAILED, CLOSE
    }
}

