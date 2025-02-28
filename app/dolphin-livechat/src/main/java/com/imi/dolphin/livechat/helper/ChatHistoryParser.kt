package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.DolphinTicket

interface ChatHistoryParser {

    fun convertTicketListToChatList(dolphinTickets: List<DolphinTicket>): List<Chat>
}