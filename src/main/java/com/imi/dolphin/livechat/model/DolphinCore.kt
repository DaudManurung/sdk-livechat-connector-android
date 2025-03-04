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
) {
    val basicToken : String = AuthHelper.generateBasicToken(clientId, clientSecret)


}
