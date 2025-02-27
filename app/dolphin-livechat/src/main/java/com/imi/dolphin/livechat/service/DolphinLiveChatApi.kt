package com.imi.dolphin.livechat.service

import com.google.gson.JsonElement
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinChat
import io.reactivex.rxjava3.core.Single

internal interface DolphinLiveChatApi {
    fun getAccessToken(refreshToken: String? = null): Single<DolphinAccessToken>

    fun getConversation(token: String, accountId: String): Single<List<DolphinChat?>>

    fun getQueue(token: String, accessToken: String, accountId: String): Single<Int>

}