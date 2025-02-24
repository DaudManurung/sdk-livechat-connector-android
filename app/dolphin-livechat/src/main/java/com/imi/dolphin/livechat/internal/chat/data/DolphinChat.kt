//package com.imi.dolphin.livechat.internal.chat.data
//
//import java.util.Date
//
//internal data class DolphinChat(
//    var id: String? = null,
//    var isAnswer: Boolean = false,
//    var text: String? = null,
//    var type: Type? = null,
//    var state: State? = null,
//    var mediaLink: String? = null,
//    var createdAt: Date? = null,
//    private var dolphinAgent: DolphinAgent? = null,
//    private var quickReplies: List<DolphinQuickReply>? = null,
//    private var dolphinCarousels: List<DolphinCarousel>? = null
//) : Comparable<DolphinChat> {
//
//    fun getDolphinAgent(): DolphinAgent? = dolphinAgent
//    fun setDolphinAgent(agent: DolphinAgent?) { this.dolphinAgent = agent }
//
//    fun getQuickReplies(): List<DolphinQuickReply>? = quickReplies
//    fun setQuickReplies(replies: List<DolphinQuickReply>?) { this.quickReplies = replies }
//
//    fun getDolphinCarousels(): List<DolphinCarousel>? = dolphinCarousels
//    fun setDolphinCarousels(carousels: List<DolphinCarousel>?) { this.dolphinCarousels = carousels }
//
//    override fun compareTo(other: DolphinChat): Int = createdAt?.compareTo(other.createdAt) ?: 0
//
//    override fun toString(): String {
//        return "DolphinChat(id=$id, isAnswer=$isAnswer, text=$text, type=$type, " +
//                "dolphinAgent=$dolphinAgent, state=$state, quickReplies=$quickReplies, " +
//                "dolphinCarousels=$dolphinCarousels, mediaLink=$mediaLink, createdAt=$createdAt)"
//    }
//
//    enum class State {
//        SENT, SENDING, READ, FAILED
//    }
//
//    enum class Type {
//        QUICK_REPLY, BUTTON_CAROUSEL, TEXT, IMAGE, DOCUMENT, AUDIO, VIDEO
//    }
//}
