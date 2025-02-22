package com.imi.dolphin.livechat.internal.chat.connector

interface ChatConnector {

    @Throws(Exception::class)
    fun connect()

}