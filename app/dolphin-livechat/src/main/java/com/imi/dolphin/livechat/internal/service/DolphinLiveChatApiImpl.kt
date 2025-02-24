package com.imi.dolphin.livechat.internal.service

import com.imi.dolphin.livechat.data.DolphinCore
import com.imi.dolphin.livechat.internal.client.DolphinApiService
import com.imi.dolphin.livechat.internal.client.RetrofitClient
import com.imi.dolphin.livechat.internal.data.DolphinAccessToken
import com.imi.dolphin.livechat.internal.helper.AuthHelper
import io.reactivex.rxjava3.core.Single
import org.greenrobot.eventbus.Subscribe
import org.greenrobot.eventbus.ThreadMode
import timber.log.Timber

internal class DolphinLiveChatApiImpl(private val dolphinCore: DolphinCore) : DolphinLiveChatApi {

    companion object {
        const val USERNAME = "username"
        const val PASSWORD = "password"
        const val GRANT_TYPE = "grant_type"
        const val REFRESH_TOKEN = "refresh_token"
        const val BASIC = "Basic "
    }

    private val apiService: DolphinApiService =
        RetrofitClient(dolphinCore.channelUrl).instance.create(DolphinApiService::class.java)


    override fun getAccessToken(refreshToken: String?): Single<DolphinAccessToken> {

        val data = if (refreshToken != null) {
            mapOf(
                GRANT_TYPE to REFRESH_TOKEN, REFRESH_TOKEN to refreshToken
            )
        } else {
            mapOf(
                USERNAME to dolphinCore.clientId,
                GRANT_TYPE to PASSWORD,
                PASSWORD to dolphinCore.clientSecret
            )
        }

        val auth = BASIC + AuthHelper.generateBasicToken(dolphinCore)

        return apiService.getToken(
            data = data,
            auth = auth,
        ).doOnSuccess { token ->
            Timber.tag("TOKEN_SUCCESS").d("Received token: $token")
        }.doOnError { error ->
                Timber.tag("TOKEN_ERROR").e(error, "Token request failed")
        }
    }
}
