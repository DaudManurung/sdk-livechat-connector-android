package com.imi.dolphin.livechat.helper

import timber.log.Timber

object TimberHelper {
    fun logThis(): Timber.Tree {
        val functionName = Thread.currentThread().stackTrace[3].methodName
        return Timber.tag(functionName)
    }
}

