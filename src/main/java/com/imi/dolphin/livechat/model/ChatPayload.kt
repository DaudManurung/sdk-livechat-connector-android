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
    // JSON string array of { title, file_path, downloadable, id } — dokumen rujukan jawaban
    // AI generative. Di-treat sebagai field ter-enkripsi (sama seperti `message`) karena satu
    // grup konten dengan pesan. Sebelumnya field ini gak dikasih @Encrypt padahal komentar di
    // atas eksplisit bilang harusnya di-enkripsi — kalau backend pernah ngirim ini terenkripsi,
    // parseSourceDocuments() bakal gagal JSON-parse ciphertext mentah & diem2 return null tanpa
    // error yang jelas ke app (cuma Timber.e). @Encrypt di sini nggak ngaruh kalau raw-nya
    // emang kosong/null dari server (processMessageProperties skip value kosong).
    @Encrypt var sourceDocument: String? = null,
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