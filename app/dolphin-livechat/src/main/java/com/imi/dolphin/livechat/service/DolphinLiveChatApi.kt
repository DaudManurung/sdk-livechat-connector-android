package com.imi.dolphin.livechat.service

import com.imi.dolphin.livechat.model.DolphinAccessToken
import io.reactivex.rxjava3.core.Single

internal interface DolphinLiveChatApi {
    fun getAccessToken(refreshToken: String? = null) : Single<DolphinAccessToken>
}