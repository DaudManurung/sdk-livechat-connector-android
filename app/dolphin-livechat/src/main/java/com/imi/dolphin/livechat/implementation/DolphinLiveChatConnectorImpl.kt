package com.imi.dolphin.livechat.implementation

import com.imi.dolphin.livechat.DolphinLiveChatConnector
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.connector.ChatConnector
import com.imi.dolphin.livechat.connector.ChatConnectorImpl

internal class DolphinLiveChatConnectorImpl (
    val dolphinCore: DolphinCore,
    val dolphinProfile: DolphinProfile
) : DolphinLiveChatConnector {

    private val chatConnector : ChatConnector = ChatConnectorImpl(dolphinCore = dolphinCore, dolphinProfile = dolphinProfile)

    override fun connect(dolphinProfile: DolphinProfile) {
        chatConnector.connect()

    }
}