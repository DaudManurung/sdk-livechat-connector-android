package com.imi.dolphin.livechat.model

enum class QuickReplyReactionType {
    NONE, LIKE, DISLIKE
}

data class QuickReply(
    var label : String,
    var value : String,
    var shown : Boolean = true,
    var reactionType : QuickReplyReactionType = QuickReplyReactionType.NONE,
    /**
     * URL ikon opsional. Kalau diisi, dibawa ke bubble user sebagai [Chat.icon] saat dikirim lewat
     * `sendReaction`. Tidak ikut dikirim ke server.
     */
    var icon : String? = null,
)