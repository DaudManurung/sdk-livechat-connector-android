package com.imi.dolphin.livechat.internal.helper

import com.imi.dolphin.livechat.internal.chat.data.DolphinChat
import com.imi.dolphin.livechat.internal.chat.data.DolphinMessage

internal interface ChatParser {
    fun parseTextMessage(message: DolphinMessage) : DolphinChat

    fun parseMedia(message: DolphinMessage, type : DolphinChat.Type) : DolphinChat

    fun parseButtonCarousel(message: DolphinMessage) : DolphinChat

    fun parseQuickReply(message: DolphinMessage) : DolphinChat

}