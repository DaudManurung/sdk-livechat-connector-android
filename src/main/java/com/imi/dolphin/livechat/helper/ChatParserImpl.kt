package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.model.ButtonCarousel
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinCore
import org.json.JSONException
import org.json.JSONObject
import java.util.Date

internal class ChatParserImpl(dolphinCore: DolphinCore, dolphinAccessToken: DolphinAccessToken) :
    BaseChatParser(dolphinCore, dolphinAccessToken), ChatParser {


    override fun parseTextMessage(message: ChatPayload): Chat {
        // Marker {showSummaryButton=...} cuma diproses & dibersihkan kalau fitur Document
        // Library aktif, persis seperti `if (Chat.enable_summary_document) payload.message =
        // parseSummaryDocument(payload.message);` di web.
        val (cleanedText, showDocumentLibrary) = if (dolphinCore.enableSummaryDocument) {
            extractShowDocumentLibrary(message.message)
        } else {
            message.message to false
        }

        val chat = Chat(
            id = message.transactionId ?: System.currentTimeMillis().toString(),
            answer = message.outbound ?: false,
            text = cleanedText,
            type = Chat.Type.TEXT,
            createdAt = Date(),
            feedbackFormUrl = extractFeedbackFormUrl(cleanedText),
            showDocumentLibrary = showDocumentLibrary,
        )
        chat.dolphinAgent = convertMessageToAgent(message)

        return chat
    }

    override fun parseButtonCarousel(message: ChatPayload): Chat {
        val chat = Chat(
            answer = true,
            type = Chat.Type.BUTTON_CAROUSEL,
            createdAt = Date(),
            dolphinAgent = convertMessageToAgent(message)
        )

        val buttonCarouselList: MutableList<ButtonCarousel> = ArrayList()
        val msg: String = message.message ?: ""

        try {
            val jsonObject = JSONObject(msg)
            val jsonArray = jsonObject.getJSONArray("button")
            for (i in 0 until jsonArray.length()) {
                val carousel = ButtonCarousel()
                val `object` = jsonArray.getJSONObject(i)
                if (`object`.has(CONSTANT_ID)) {
                    carousel.id = `object`.getString(CONSTANT_ID)
                } else {
                    carousel.id = chat.id.generateMD5()
                }
                carousel.title = `object`.getString(CONSTANT_SUBTITLE)
                carousel.buttonValues = setButtonProperties(`object`.getString("buttonValues"))
                carousel.buttonActions = parseButtonActions(carousel.buttonValues)
                carousel.isShown = false

                if (`object`.has(CONSTANT_PICTURE_LINK)) {
                    carousel.pictureLink =
                        `object`.getString(
                            CONSTANT_PICTURE_LINK
                        )
                } else {
                    carousel.pictureLink = ""
                }

                buttonCarouselList.add(carousel)
            }
            chat.buttonCarouselList = buttonCarouselList
        } catch (e: JSONException) {
            e.printStackTrace()
        }

        return chat

    }

    override fun parseQuickReply(message: ChatPayload): Chat {
        val chat = Chat(
            answer = true,
            type = Chat.Type.QUICK_REPLY,
            createdAt = Date(),
        )

        buildQuickReplyListFromMessage(message.message ?: "", chat)

        return chat
    }
}