package com.imi.dolphin.livechat.internal.chat.data.

class DolphinAgent {
    var userId: String? = null
    var name: String? = null
    var avatar: String? = null

    override fun toString(): String {
        return "DolphinAgent{" +
                "userId='" + userId + '\'' +
                ", name='" + name + '\'' +
                ", avatar='" + avatar + '\'' +
                '}'
    }
}