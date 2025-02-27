package com.imi.dolphin.livechat.model

import com.imi.dolphin.livechat.model.annotation.Encrypt

data class DolphinMessage(
    @Encrypt
    var agent: String? = null,
    @Encrypt
    var agentAvatar: String? = null,
    @Encrypt
    var agentName: String? = null,
    @Encrypt
    var label: String? = null,
    @Encrypt
    var message: String? = null,
    @Encrypt
    var token: String? = null,
    @Encrypt
    var sessionId: String? = null,
    var inbound: Boolean = false,
    var outbound: Boolean = false,
    var disconnect: Boolean = false,
    @Encrypt
    var attFilename: String? = null,
    @Encrypt
    var attFiletype: String? = null,
    @Encrypt
    var attFilepath: String? = null,
    @Encrypt
    var attUrl: String? = null,
    var attFilesize: Long = 0L,
    @Encrypt
    var event: String? = null,
    var iv: String? = null,
    var salt: String? = null,
    var messageHash: String? = null,
    var latitude: Double? = null,
    var longitude: Double? = null,
    @Encrypt
    var transactionId: String? = System.currentTimeMillis().toString(),
    var language: String? = null,
    var customVariables: String? = null
) {
    companion object {
        const val DISCONNECT = "disconnect"
        const val READ = "read"
        const val TYPING = "typing"
    }

}
