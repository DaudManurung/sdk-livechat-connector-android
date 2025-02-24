package com.imi.dolphin.livechat

import com.imi.dolphin.livechat.implementation.DolphinLiveChatImpl

object DolphinLiveChatFactory {
    fun create(): DolphinLiveChat = DolphinLiveChatImpl()
}