package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.model.ButtonCarousel
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.QuickReply
import org.json.JSONException
import org.json.JSONObject
import java.util.Date

internal class ChatParserImpl(dolphinCore: DolphinCore, dolphinAccessToken: DolphinAccessToken) :
    BaseChatParser(dolphinCore, dolphinAccessToken), ChatParser {


    override fun parseTextMessage(message: ChatPayload): Chat {
        val chat = Chat(
            id = message.transactionId ?: System.currentTimeMillis().toString(),
            answer = message.outbound ?: false,
            text = message.message,
            type = Chat.Type.TEXT,
            createdAt = Date(),
        )
        chat.dolphinAgent = convertMessageToAgent(message)

        return chat
    }

    override fun parseMedia(message: ChatPayload, type: Chat.Type): Chat {
        return super.parseMedia(message, type)
    }

    private fun getDolphinChatPath(type: Chat.Type): String? {
        return when (type) {
            Chat.Type.AUDIO -> WEBCHAT_IN_AUDIO
            Chat.Type.BUTTON_CAROUSEL -> WEBCHAT_OUT_BUTTON
            Chat.Type.DOCUMENT -> WEBCHAT_IN_DOCUMENT
            Chat.Type.IMAGE -> WEBCHAT_IN_IMAGE
            else -> null
        }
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
            val jsonObject: JSONObject = JSONObject(msg)
            val jsonArray = jsonObject.getJSONArray("button")
            for (i in 0 until jsonArray.length()) {
                val carousel: ButtonCarousel = ButtonCarousel()
                val `object` = jsonArray.getJSONObject(i)
                if (`object`.has(CONSTANT_ID)) {
                    carousel.id = `object`.getString(CONSTANT_ID)
                } else {
                    carousel.id = chat.id.generateMD5()
                }
                carousel.title = `object`.getString(CONSTANT_SUBTITLE)
                carousel.buttonValues = setButtonProperties(`object`.getString("buttonValues"))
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
        val quickReplies: MutableList<QuickReply> = ArrayList()

        buildQuickReplyListFromMessage(message.message ?: "", chat)

        return chat
    }
}