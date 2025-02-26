package com.imi.dolphin.livechat.connector

interface ChatConnector {

    @Throws(Exception::class)
    fun connect()

}