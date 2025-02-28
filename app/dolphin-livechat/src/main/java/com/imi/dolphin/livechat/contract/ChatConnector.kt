package com.imi.dolphin.livechat.contract

import com.imi.dolphin.livechat.model.Chat
import java.io.File

interface ChatConnector {

    fun connect();

    fun dispose();

    fun sendFile(file : File, type : Chat.Type)

    fun sendMessage(message : String);

}