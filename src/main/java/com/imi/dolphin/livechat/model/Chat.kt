package com.imi.dolphin.livechat.model

import java.util.Date

data class Chat(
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
    var feedbackFormUrl: String? = null,
    var sourceDocuments: List<ChatSourceDocument>? = null,
    /** Komponen interaktif (radio, dst.) yang dipisah dari [text]. Null/kosong kalau gak ada. */
    var components: List<ChatComponent>? = null,
    /**
     * URL ikon untuk bubble pesan keluar yang berasal dari `sendReaction` (mis. pill menu yang di-tap).
     * Null untuk pesan biasa dan seluruh pesan masuk. Tidak dipulihkan dari riwayat.
     */
    var icon: String? = null,
) : Comparable<Chat> {

    enum class State {
        SENT, SENDING, READ, FAILED, STREAMING_FIRST, STREAMING, GENERATED
    }

    enum class Type {
        QUICK_REPLY, BUTTON_CAROUSEL, TEXT, IMAGE, DOCUMENT, AUDIO, VIDEO
    }

    override fun compareTo(other: Chat): Int {
        return this.createdAt.compareTo(other.createdAt)
    }
}