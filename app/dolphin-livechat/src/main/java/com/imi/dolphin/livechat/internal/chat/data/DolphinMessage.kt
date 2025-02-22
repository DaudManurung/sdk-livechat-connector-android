package com.imi.dolphin.livechat.internal.chat.data

data class DolphinMessage(
    var agent: String? = null,
    var agentAvatar: String? = null,
    var agentName: String? = null,
    var label: String? = null,
    var message: String? = null,
    var token: String? = null,
    var sessionId: String? = null,
    var inbound: Boolean = false,
    var outbound: Boolean = false,
    var disconnect: Boolean = false,
    var attFilename: String? = null,
    var attFiletype: String? = null,
    var attFilepath: String? = null,
    var attUrl: String? = null,
    var attFilesize: Long = 0L,
    var event: String? = null,
    var iv: String? = null,
    var salt: String? = null,
    var messageHash: String? = null,
    var latitude: Double? = null,
    var longitude: Double? = null,
    var transactionId: String? = null,
    var language: String? = null,
    var customVariables: String? = null
)
