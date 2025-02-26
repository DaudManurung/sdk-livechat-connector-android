package com.imi.dolphin.livechat.event

import com.imi.dolphin.livechat.internal.chat.data.DolphinChat

data class DolphinChatEvent
    (
    var chatId: String,
    var dolphinChat: DolphinChat? = null,
    var status: Status,
    var type: Type,

    ) {
    enum class Status {
        CHAT, MESSAGE_SENT, MESSAGE_SEND_FAILED, MESSAGE_READ, AGENT_TYPING
    }

    enum class Type {
        INCOMING, OUTGOING
    }
}