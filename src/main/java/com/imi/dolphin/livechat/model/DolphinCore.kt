package com.imi.dolphin.livechat.model

import com.imi.dolphin.livechat.helper.AuthHelper

data class DolphinCore(
    val clientId : String,
    val clientSecret : String,
    val channelUrl : String,
    val triggerMenu : String? = null,
    val enableChatHistory : Boolean = false,
    val enableChatQueue : Boolean = false,
    val multiSession : Boolean? = null,
    val showTriggerMenu : Boolean = false,
    val enableGenerativeRating : Boolean = false,
    val generativeStreamIdleTimeoutMs : Long = 6000L,
    val enableShowDocumentSource : Boolean = false,
    val streamingType : String? = null,
    val acceptFile : String? = null,
    val maxUploadFileMb : Int? = null,
    val maxUploadMessage : String = "Ukuran file melebihi batas maksimum [max_filesize].",
    val enableNetworkLogging : Boolean = false,
    val networkLogger : ((String) -> Unit)? = null,
    /** Aktifkan log debug SDK (Timber) ke Logcat. Default mati. Jangan diaktifkan di build release. */
    val enableDebugLog : Boolean = false,
    /**
     * Pin sertifikat untuk host [channelUrl] (REST dan WebSocket), format OkHttp: `sha256/<base64>`.
     * Kosong = tanpa pinning. Sertakan minimal dua pin (aktif dan cadangan) supaya rotasi sertifikat tidak memutus app.
     */
    val certificatePins : List<String> = emptyList(),
    /** Izinkan `http://`/`ws://` (tanpa TLS). Hanya untuk development lokal; default ditolak. */
    val allowInsecureHttp : Boolean = false,
) {
    init {
        require(allowInsecureHttp || channelUrl.startsWith("https://", ignoreCase = true)) {
            "channelUrl harus memakai https://. Untuk development lokal set allowInsecureHttp = true."
        }
    }

    val basicToken : String = AuthHelper.generateBasicToken(clientId, clientSecret)

    /** Data class bawaan akan mencetak [clientSecret] dan [basicToken]; di sini disembunyikan. */
    override fun toString(): String =
        "DolphinCore(clientId=$clientId, clientSecret=***, channelUrl=$channelUrl, enableDebugLog=$enableDebugLog, " +
            "certificatePins=${certificatePins.size}, allowInsecureHttp=$allowInsecureHttp)"
}