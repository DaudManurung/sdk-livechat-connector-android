package com.imi.dolphin.livechat.factory

import com.imi.dolphin.livechat.model.DolphinLiveChat

object DolphinLiveChatFactory {
    fun create(): DolphinLiveChat = com.imi.dolphin.livechat.implementation.DolphinLiveChat()
}