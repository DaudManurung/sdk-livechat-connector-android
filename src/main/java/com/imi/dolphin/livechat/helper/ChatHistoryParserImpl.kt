package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.DolphinAgent
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.DolphinAccessToken
import java.util.Calendar


internal class ChatHistoryParserImpl(dolphinCore: DolphinCore, dolphinAccessToken: DolphinAccessToken) : BaseChatParser(dolphinCore, dolphinAccessToken),
    ChatHistoryParser {
    override fun convertTicketListToChatList(dolphinTickets: List<DolphinTicket>): List<Chat> {
        val chatList: MutableList<Chat> = ArrayList()

        for (ticket in dolphinTickets) {
            var dataValid = true
            var chat: Chat = Chat()

            ticket.message?.takeIf { it.isNotEmpty() }?.let { message ->
                chat = when {
                    message.matches(regexQuickReply) -> parseChatHistoryQuickReply(ticket)
                    message.matches(regexButtonCarousel) -> parseHistoryButtonCarousel(ticket)
                    message != dolphinCore.triggerMenu || dolphinCore.showTriggerMenu -> parseHistoryChatText(ticket)
                    else -> {
                        dataValid = false
                        Chat()
                    }
                }
            } ?: run {
                getTicketMediaType(ticket)?.let { mediaType ->
                    chat = parseMediaFromTicket(ticket, mediaType)
                } ?: run {
                    dataValid = false
                }
            }

            if (dataValid) {
                chat.state = Chat.State.SENT
                chat.dolphinAgent = convertTicketToAgent(ticket)
                chatList.add(chat)
            }

        }

        chatList.sort()
        return chatList
    }

    private fun convertTicketToAgent(ticket: DolphinTicket): DolphinAgent {
        val isHumanAgent = !ticket.agentName.isNullOrEmpty() && ticket.assignedAgent != CONSTANT_TICKET_AUTOMATION

        return DolphinAgent(
            userId = ticket.assignedAgent.orEmpty().ifEmpty { "bot" },
            name = if (isHumanAgent) ticket.agentName else "bot",
            avatar = ticket.agentAvatar.orEmpty(),
            isHumanAgent = isHumanAgent
        )
    }

    private fun parseHistoryChatText(ticket: DolphinTicket): Chat {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ticket.createdDate
        val displayText = reactionEmojiFromRawMessage(ticket.message) ?: ticket.message
        val split = if (ticket.answer) ChatComponentParser.split(displayText) else null

        return Chat(
            id = ticket.transactionId?.takeIf { it.isNotEmpty() } ?: ticket.id, // transactionId bisa "" (balasan dialog), jangan jadi id kosong
            answer = ticket.answer,
            text = split?.text ?: displayText,
            type = Chat.Type.TEXT,
            createdAt = cal.time,
            feedbackFormUrl = extractFeedbackFormUrl(ticket.message),
            sourceDocuments = parseSourceDocuments(ticket.sourceDocument),
            components = split?.components?.takeIf { it.isNotEmpty() },
        )
    }

    private fun parseChatHistoryQuickReply(dolphinTicket: DolphinTicket): Chat {
        val cal = Calendar.getInstance()
        cal.setTimeInMillis(dolphinTicket.createdDate)
        val chat = Chat(
            answer = true,
            type = Chat.Type.QUICK_REPLY,
            createdAt = cal.time,
        )

        buildQuickReplyListFromMessage(dolphinTicket.message ?: "", chat)

        return chat
    }

    private fun parseHistoryButtonCarousel(dolphinTicket: DolphinTicket): Chat {
        val cal = Calendar.getInstance()
        cal.timeInMillis = dolphinTicket.createdDate
        val chat = Chat(
            answer = true,
            type = Chat.Type.BUTTON_CAROUSEL,
            createdAt = cal.time,
        )

        buildButtonCarouselListFromMessage(
            dolphinTicket.message!!.replace("'", "\"").replace("\"{", "{").replace("}\"", "}")
                .replace("\"[", "[").replace("]\"", "]"), chat
        )

        return chat
    }

    private fun getTicketMediaType(ticket: DolphinTicket): Chat.Type? {
        return when {
            !ticket.audioLink.isNullOrEmpty() -> Chat.Type.AUDIO
            !ticket.documentLink.isNullOrEmpty() -> Chat.Type.DOCUMENT
            !ticket.pictureLink.isNullOrEmpty() -> Chat.Type.IMAGE
            !ticket.videoLink.isNullOrEmpty() -> Chat.Type.VIDEO
            else -> null
        }
    }
}