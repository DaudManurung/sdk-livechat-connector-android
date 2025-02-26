package com.imi.dolphin.livechat.internal.chat.data

import java.util.Date

data class DolphinChat(
    var id: String = System.currentTimeMillis().toString(),
    var answer: Boolean = false,
    var text: String? = null,
    var type: Type? = null,
    var state: State? = null,
    var mediaLink: String? = null,
    var createdAt: Date? = null,
    var dolphinAgent: DolphinAgent? = null,
    var buttonCarouselList : List<ButtonCarousel>? = null,
    var quickReplyList: List<QuickReply>? = null,
) {
    enum class State {
        SENT, SENDING, READ, FAILED
    }

    enum class Type {
        QUICK_REPLY, BUTTON_CAROUSEL, TEXT, IMAGE, DOCUMENT, AUDIO, VIDEO
    }
}
