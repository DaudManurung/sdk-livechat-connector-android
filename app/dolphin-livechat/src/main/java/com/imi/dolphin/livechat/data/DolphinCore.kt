package com.imi.dolphin.livechat.data

import com.imi.dolphin.livechat.internal.helper.AuthHelper

data class DolphinCore(
    val clientId : String,
    val clientSecret : String,
    val channelUrl : String,
    val triggerMenu : String? = null,
    val enableChatHistory : Boolean = false,
    val enableChatQueue : Boolean = false,
) {
    val basicToken : String = AuthHelper.generateBasicToken(clientId, clientSecret)

    val String.empty : String
        get() = ""

}
