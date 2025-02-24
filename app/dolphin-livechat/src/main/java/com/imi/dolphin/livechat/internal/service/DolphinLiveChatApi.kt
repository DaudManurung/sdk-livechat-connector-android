package com.imi.dolphin.livechat.internal.service

import com.imi.dolphin.livechat.internal.data.DolphinAccessToken
import io.reactivex.rxjava3.core.Single

internal interface DolphinLiveChatApi {
    fun getAccessToken(refreshToken: String? = null) : Single<DolphinAccessToken>
}