package com.imi.dolphin.livechat.implementation

import com.imi.dolphin.livechat.DolphinLiveChat
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import timber.log.Timber

internal class DolphinLiveChatImpl : DolphinLiveChat {
    private lateinit var dolphinCore : DolphinCore

    fun Timber.taggedLog(message: String) {
        val tag = Throwable().stackTrace[1].methodName
        Timber.tag(tag).d(message)
    }

    init {
        Timber.plant(Timber.DebugTree())
    }

    override fun init(dolphinCore: DolphinCore) {
        this.dolphinCore = dolphinCore
    }


    override fun getConnector(dolphinProfile: DolphinProfile) : com.imi.dolphin.livechat.contract.ChatConnector {
        return ChatConnector(dolphinCore = this.dolphinCore ,dolphinProfile = dolphinProfile);
    }
}