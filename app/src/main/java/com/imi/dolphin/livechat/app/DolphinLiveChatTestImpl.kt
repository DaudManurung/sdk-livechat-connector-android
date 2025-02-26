package com.imi.dolphin.livechat.app

import com.imi.dolphin.livechat.DolphinLiveChat
import com.imi.dolphin.livechat.DolphinLiveChatFactory
import com.imi.dolphin.livechat.model.DolphinCore

class DolphinLiveChatTestImpl(private val dolphinCore : DolphinCore) : DolphinLiveChatTest {
    private val dolphinLiveChat : DolphinLiveChat = DolphinLiveChatFactory.create()

    init {
        dolphinLiveChat.init(dolphinCore)
    }


}