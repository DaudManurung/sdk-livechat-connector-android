package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.Chat

data class ChatEvent
    (
    var chatId: String? = null,
    var chat: Chat? = null,
    var status: Status,
    var type: Type,
    var errorMessage : String? = null,
    ) {
    enum class Status {
        INCOMING, MESSAGE_SENT, MESSAGE_SEND_FAILED, MESSAGE_READ, AGENT_TYPING
    }

    enum class Type {
        INCOMING, OUTGOING
    }
}