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
    // Terisi kalau `text` mengandung URL survey/feedback (pattern "view=widget", sama seperti
    // di web). App bisa pakai ini buat nampilin tombol "Rate My Service" di bawah bubble ini.
    var feedbackFormUrl: String? = null,
    // Terisi kalau bot ngirim marker {showSummaryButton=true} (atau nggak ngirim marker
    // sama sekali, karena default-nya true seperti di web) di teks jawabannya, sambil
    // fitur enableSummaryDocument di DolphinCore aktif. App bisa pakai ini buat nampilin
    // tombol "Document Library" di bawah bubble ini.
    var showDocumentLibrary: Boolean = false,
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