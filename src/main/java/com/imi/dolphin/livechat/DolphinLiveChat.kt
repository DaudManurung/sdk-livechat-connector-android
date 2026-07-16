package com.imi.dolphin.livechat

import android.content.Context
import com.imi.dolphin.livechat.contract.ChatConnector
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile

interface DolphinLiveChat {

    fun init(dolphinCore: DolphinCore)

    fun getConnector(dolphinProfile: DolphinProfile, context: Context): ChatConnector

}