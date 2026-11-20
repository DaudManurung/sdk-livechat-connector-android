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
) {
    val basicToken : String = AuthHelper.generateBasicToken(clientId, clientSecret)
}