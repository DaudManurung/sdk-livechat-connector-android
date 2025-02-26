package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinChat
import com.imi.dolphin.livechat.model.DolphinTicket

interface ChatHistoryParser {

    fun parseChatHistoryToChatMessageTicket(dolphinTickets: List<DolphinTicket>): List<DolphinChat>
}