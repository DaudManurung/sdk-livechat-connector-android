package com.imi.dolphin.livechat.model

/**
 * Klasifikasi "reaction bar" — quick reply yang sebenarnya adalah reaksi 👍/👎 terhadap
 * jawaban bot, bukan quick reply topik biasa. Terdeteksi dari pattern `value`-nya:
 * `{like-survey:...}` / `{dislike-survey:...}` (lihat BaseChatParser.classifyQuickReplyReaction()).
 */
enum class QuickReplyReactionType {
    NONE, LIKE, DISLIKE
}

data class QuickReply(
    var label : String,
    var value : String,
    var shown : Boolean = true,
    var reactionType : QuickReplyReactionType = QuickReplyReactionType.NONE,
)