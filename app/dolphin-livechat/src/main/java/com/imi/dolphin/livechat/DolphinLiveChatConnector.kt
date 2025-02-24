package com.imi.dolphin.livechat

import com.imi.dolphin.livechat.data.DolphinProfile

interface DolphinLiveChatConnector {

    fun connect(dolphinProfile: DolphinProfile)

}