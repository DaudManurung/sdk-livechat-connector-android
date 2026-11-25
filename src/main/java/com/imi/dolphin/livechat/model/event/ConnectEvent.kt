package com.imi.dolphin.livechat.model.event

data class ConnectEvent(
    val message: String? = null,
    val status: Status,
    /** Hanya terisi untuk `FAILED`. Null kalau penyebabnya tidak diketahui. */
    val failureReason: ConnectFailureReason? = null,
    /** Kode HTTP kalau kegagalan berasal dari respons server (401, 503, ...). */
    val httpCode: Int? = null,
) {
    enum class Status {
        SUCCESS, FAILED, CLOSE
    }
}

