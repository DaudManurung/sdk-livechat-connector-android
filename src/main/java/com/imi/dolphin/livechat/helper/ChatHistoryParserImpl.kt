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
                // Ikut isi dolphinAgent dari data ticket, sama seperti pesan live, supaya history
                // lama juga bisa dipakai app buat cek chat.dolphinAgent?.isHumanAgent (mis. render
                // ulang badge "sudah di-handle agent" saat history di-load).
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
            // ticket.assignedAgent dideklarasikan non-null di model, tapi Gson (skip
            // constructor Kotlin lewat Unsafe) beneran bisa ninggalin ini null kalau field
            // "assignedAgent" gak ada di JSON (kejadian nyata di pesan jawaban bot) — makanya
            // .orEmpty() dulu sebelum .ifEmpty, biar gak NPE di isEmpty() virtual call.
            userId = ticket.assignedAgent.orEmpty().ifEmpty { "bot" },
            name = if (isHumanAgent) ticket.agentName else "bot",
            avatar = ticket.agentAvatar.orEmpty(),
            isHumanAgent = isHumanAgent
        )
    }

    private fun parseHistoryChatText(ticket: DolphinTicket): Chat {
        val cal = Calendar.getInstance()
        cal.timeInMillis = ticket.createdDate

        // Kalau ticket ini sebenarnya reaction bar yang tersimpan sebagai teks mentah
        // ("{like-survey:xxxx}" / "{dislike-survey:xxxx}"), tampilkan sebagai emoji,
        // bukan teks mentahnya — sama seperti histori di web.
        val displayText = reactionEmojiFromRawMessage(ticket.message) ?: ticket.message

        return Chat(
            id = ticket.transactionId ?: ticket.id,
            answer = ticket.answer,
            text = displayText,
            type = Chat.Type.TEXT,
            createdAt = cal.time,
            feedbackFormUrl = extractFeedbackFormUrl(ticket.message),
            sourceDocuments = parseSourceDocuments(ticket.sourceDocument),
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