package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinChat
import com.imi.dolphin.livechat.model.DolphinMessage

internal interface ChatParser {
    fun parseTextMessage(message: DolphinMessage) : DolphinChat

    fun parseMedia(message: DolphinMessage, type : DolphinChat.Type) : DolphinChat

    fun parseButtonCarousel(message: DolphinMessage) : DolphinChat

    fun parseQuickReply(message: DolphinMessage) : DolphinChat

}