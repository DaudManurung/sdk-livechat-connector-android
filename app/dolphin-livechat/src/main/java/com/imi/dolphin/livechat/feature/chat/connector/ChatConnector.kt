package com.imi.dolphin.livechat.feature.chat.connector

import com.imi.dolphin.livechat.feature.auth.helper.AuthHelper
import com.imi.dolphin.livechat.feature.chat.data.DolphinProfile
import ua.naiksoftware.stomp.StompClient

class ChatConnector(
    profile: DolphinProfile,
) {
    var token: String = AuthHelper.generateBasicToken()
    lateinit var stompClient : StompClient

    @Throws(Exception::class)
    fun connect() {

    }


}