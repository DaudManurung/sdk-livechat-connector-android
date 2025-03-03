package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ChatPayload

internal interface ChatParser {
    fun parseTextMessage(message: ChatPayload) : Chat

    fun parseMedia(message: ChatPayload, type : Chat.Type) : Chat

    fun parseButtonCarousel(message: ChatPayload) : Chat

    fun parseQuickReply(message: ChatPayload) : Chat

}