package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.event.ConnectFailureReason
import retrofit2.adapter.rxjava3.HttpException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal data class ConnectFailure(val reason: ConnectFailureReason, val httpCode: Int? = null)

/** Memetakan exception (termasuk yang dibungkus lewat `cause`) ke [ConnectFailure]. */
internal object ConnectFailureClassifier {

    // OkHttp WebSocket yang ditolak saat upgrade: "Expected HTTP 101 response but was '503 Service Unavailable'"
    private val REGEX_WS_UPGRADE_CODE = Regex("""Expected HTTP 101 response but was '(\d{3})""")

    fun classify(error: Throwable?, fallback: ConnectFailureReason = ConnectFailureReason.UNKNOWN): ConnectFailure {
        var t = error
        var depth = 0
        while (t != null && depth++ < 8) {
            when (t) {
                is HttpException -> return fromHttpCode(t.code())
                is UnknownHostException -> return ConnectFailure(ConnectFailureReason.NO_INTERNET)
                is ConnectException, is SocketTimeoutException, is NoRouteToHostException, is SocketException ->
                    return ConnectFailure(ConnectFailureReason.SERVER_UNREACHABLE)
            }
            REGEX_WS_UPGRADE_CODE.find(t.message.orEmpty())?.let {
                return fromHttpCode(it.groupValues[1].toInt())
            }
            t = t.cause
        }
        return ConnectFailure(fallback)
    }

    fun fromHttpCode(code: Int): ConnectFailure = ConnectFailure(
        when (code) {
            401, 403 -> ConnectFailureReason.UNAUTHORIZED
            in 500..599 -> ConnectFailureReason.SERVER_ERROR
            else -> ConnectFailureReason.UNKNOWN
        },
        code,
    )
}
