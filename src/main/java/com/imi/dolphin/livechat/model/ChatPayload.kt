package com.imi.dolphin.livechat.model

import com.imi.dolphin.livechat.model.annotation.Encrypt

internal data class ChatPayload(
    @Encrypt var agent: String? = null,
    @Encrypt var agentAvatar: String? = null,
    @Encrypt var agentName: String? = null,
    @Encrypt var label: String? = null,
    @Encrypt var message: String? = null,
    @Encrypt var token: String? = null,
    @Encrypt var sessionId: String? = null,
    var inbound: Boolean? = null,
    var outbound: Boolean? = null,
    var disconnect: Boolean? = null,
    @Encrypt var attFilename: String? = null,
    @Encrypt var attFiletype: String? = null,
    @Encrypt var attFilepath: String? = null,
    @Encrypt var attUrl: String? = null,
    var attFilesize: Long? = null,
    @Encrypt var event: String? = null,
    var iv: String? = null,
    var salt: String? = null,
    var messageHash: String? = null,
    var latitude: Double? = null,
    var longitude: Double? = null,
    @Encrypt var transactionId: String? = System.currentTimeMillis().toString(),
    var language: String? = null,
    var customVariables: String? = null,
    var messageType: String? = null,
    // Diisi saat user tap "SUMMARY" pada dokumen tertentu di Document Library, supaya
    // bot menjawab berdasarkan dokumen itu. TIDAK di-@Encrypt karena di web pun field
    // ini dikirim plain (lihat encrypt() di chat.js — documentId tidak ada di whitelist-nya).
    var documentId: String? = null,
) {
    companion object {
        const val DISCONNECT = "disconnect"
        const val READ = "read"
        const val TYPING = "typing"

        const val MESSAGE_TYPE_STREAMING_FIRST = "streaming_first"
        const val MESSAGE_TYPE_STREAMING = "streaming"
        const val MESSAGE_TYPE_GENERATED = "generated"
    }
}