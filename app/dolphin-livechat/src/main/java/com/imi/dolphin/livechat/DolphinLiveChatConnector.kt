package com.imi.dolphin.livechat

import com.imi.dolphin.livechat.model.DolphinProfile

interface DolphinLiveChatConnector {

    fun connect(dolphinProfile: DolphinProfile)

}