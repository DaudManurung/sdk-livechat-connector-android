package com.imi.dolphin.livechat.model

enum class QuickReplyReactionType {
    NONE, LIKE, DISLIKE
}

data class QuickReply(
    var label : String,
    var value : String,
    var shown : Boolean = true,
    var reactionType : QuickReplyReactionType = QuickReplyReactionType.NONE,
)