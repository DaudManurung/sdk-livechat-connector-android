package com.imi.dolphin.livechat.model

import java.util.Date

data class DolphinChat(
    var id: String = System.currentTimeMillis().toString(),
    var answer: Boolean = false,
    var text: String? = null,
    var type: Type? = null,
    var state: State? = null,
    var mediaLink: String? = null,
    var createdAt: Date = Date(),
    var dolphinAgent: DolphinAgent? = null,
    var buttonCarouselList : List<ButtonCarousel>? = null,
    var quickReplyList: List<QuickReply>? = null,
) : Comparable<DolphinChat> {

    enum class State {
        SENT, SENDING, READ, FAILED
    }

    enum class Type {
        QUICK_REPLY, BUTTON_CAROUSEL, TEXT, IMAGE, DOCUMENT, AUDIO, VIDEO
    }

    override fun compareTo(other: DolphinChat): Int {
        return this.createdAt.compareTo(other.createdAt)
    }
}
