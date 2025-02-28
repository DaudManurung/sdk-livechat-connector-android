package com.imi.dolphin.livechat.model

import io.reactivex.rxjava3.disposables.CompositeDisposable
import ua.naiksoftware.stomp.StompClient

internal data class ConnectState(
    var dolphinAccessToken: DolphinAccessToken? = null,
    val dolphinCore: DolphinCore,
    val dolphinProfile: DolphinProfile,
    val compositeDisposable: CompositeDisposable? = null,
    var stompClient: StompClient? = null,
    var sessionId : String? = null,
    var sessionToken : String? = null,

    var connected : Boolean = false,
)
