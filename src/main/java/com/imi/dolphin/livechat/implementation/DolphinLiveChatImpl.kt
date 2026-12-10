package com.imi.dolphin.livechat.implementation

import android.content.Context
import com.imi.dolphin.livechat.DolphinLiveChat
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import timber.log.Timber

internal class DolphinLiveChatImpl : DolphinLiveChat {
    private lateinit var dolphinCore: DolphinCore

    override fun init(dolphinCore: DolphinCore) {
        this.dolphinCore = dolphinCore
        // Log SDK hanya aktif kalau diminta eksplisit; default mati supaya tidak ada data ke Logcat di produksi.
        if (dolphinCore.enableDebugLog && Timber.treeCount == 0) Timber.plant(Timber.DebugTree())
    }

    override fun getConnector(dolphinProfile: DolphinProfile, context: Context): com.imi.dolphin.livechat.contract.ChatConnector {
        return ChatConnectorImpl(
            dolphinCore = this.dolphinCore,
            dolphinProfile = dolphinProfile,
            context = context
        )
    }
}