package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinChat
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.DolphinAccessToken
import java.util.Calendar


internal class ChatHistoryParserImpl(dolphinCore: DolphinCore, dolphinAccessToken: DolphinAccessToken) : BaseChatParser(dolphinCore, dolphinAccessToken),
    ChatHistoryParser {
    override fun parseChatHistoryToChatMessageTicket(dolphinTickets: List<DolphinTicket>): List<DolphinChat> {
        val dolphinChatList: MutableList<DolphinChat> = ArrayList()

        for (ticket in dolphinTickets) {
            var dataValid = true
            var dolphinChat: DolphinChat = DolphinChat()

            ticket.message?.takeIf { it.isNotEmpty() }?.let { message ->
                dolphinChat = when {
                    message.matches(regexQuickReply) -> parseChatHistoryQuickReply(ticket)
                    message.matches(regexButtonCarousel) -> parseHistoryButtonCarousel(ticket)
                    message != dolphinCore.triggerMenu || dolphinCore.showTriggerMenu -> parseHistoryChatText(ticket)
                    else -> {
                        dataValid = false
                        DolphinChat()
                    }
                }
            } ?: run {
                getTicketMediaType(ticket)?.let { mediaType ->
                    dolphinChat = parseMediaFromTicket(ticket, mediaType)
                } ?: run {
                    dataValid = false
                }
            }

            if (dataValid) {
                dolphinChat.state = DolphinChat.State.SENT
                dolphinChatList.add(dolphinChat)
            }

        }

        dolphinChatList.sort()
        return dolphinChatList
    }

    private fun parseHistoryChatText(ticket: DolphinTicket): DolphinChat {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ticket.createdDate
        return DolphinChat(
            ticket.transactionId!!,
            ticket.answer,
            ticket.message,
            DolphinChat.Type.TEXT,
        )
    }

    private fun parseChatHistoryQuickReply(dolphinTicket: DolphinTicket): DolphinChat {
        val cal = Calendar.getInstance()
        cal.setTimeInMillis(dolphinTicket.createdDate)
        val dolphinChat = DolphinChat(
            answer = true,
            type = DolphinChat.Type.QUICK_REPLY,
        )

        buildQuickReplyListFromMessage(dolphinTicket.message ?: "", dolphinChat)

        return dolphinChat
    }

    private fun parseHistoryButtonCarousel(dolphinTicket: DolphinTicket): DolphinChat {
        val cal = Calendar.getInstance()
        cal.timeInMillis = dolphinTicket.createdDate
        val dolphinChat = DolphinChat(
            answer = true,
            type = DolphinChat.Type.BUTTON_CAROUSEL,
        )

        buildButtonCarouselListFromMessage(
            dolphinTicket.message!!.replace("'", "\"").replace("\"{", "{").replace("}\"", "}")
                .replace("\"[", "[").replace("]\"", "]"), dolphinChat
        )

        return dolphinChat
    }

    private fun getTicketMediaType(ticket: DolphinTicket): DolphinChat.Type? {
        return when {
            !ticket.audioLink.isNullOrEmpty() -> DolphinChat.Type.AUDIO
            !ticket.documentLink.isNullOrEmpty() -> DolphinChat.Type.DOCUMENT
            !ticket.pictureLink.isNullOrEmpty() -> DolphinChat.Type.IMAGE
            !ticket.videoLink.isNullOrEmpty() -> DolphinChat.Type.VIDEO
            else -> null
        }
    }
}