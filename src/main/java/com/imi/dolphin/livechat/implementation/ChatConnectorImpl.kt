package com.imi.dolphin.livechat.implementation

import android.content.Context
import com.imi.dolphin.livechat.contract.ChatConnector
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.QuickReply
import java.io.File

class ChatConnectorImpl(
    dolphinCore: DolphinCore,
    dolphinProfile: DolphinProfile,
    context: Context
) : ChatConnector {
    private var stompConnector: StompConnector = StompConnector(dolphinCore, dolphinProfile, context)

    override fun connect() {
        stompConnector.connect()
    }

    override fun dispose() {
        stompConnector.dispose()
    }

    override fun sendFile(file: File, type: Chat.Type) {
        stompConnector.sendFile(file, type)
    }

    override fun sendMessage(message: String) {
        stompConnector.sendMessage(message)
    }

    override fun sendReaction(quickReply: QuickReply) {
        stompConnector.sendReaction(quickReply)
    }

    override fun cancelStreaming(transactionId: String) {
        stompConnector.cancelStreaming(transactionId)
    }

    override fun setTriggerMenu(menu: String, showTriggerMenu: Boolean) {
        stompConnector.setTriggerMenu(menu, showTriggerMenu)
    }

    override fun isHandedOverToAgent(): Boolean {
        return stompConnector.isHandedOverToAgent()
    }
}