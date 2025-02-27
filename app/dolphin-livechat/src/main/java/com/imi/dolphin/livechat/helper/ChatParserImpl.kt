package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.model.ButtonCarousel
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.model.DolphinChat
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinMessage
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.QuickReply
import org.json.JSONException
import org.json.JSONObject
import java.util.Date

internal class ChatParserImpl(dolphinCore: DolphinCore, dolphinAccessToken: DolphinAccessToken) :
    BaseChatParser(dolphinCore, dolphinAccessToken), ChatParser {


    override fun parseTextMessage(message: DolphinMessage): DolphinChat {
        val dolphinChat = DolphinChat(
            id = message.transactionId ?: System.currentTimeMillis().toString(),
            answer = message.outbound,
            text = message.message,
            type = DolphinChat.Type.TEXT,
            createdAt = Date(),
        )
        dolphinChat.dolphinAgent = convertMessageToAgent(message)

        return dolphinChat
    }

    override fun parseMedia(message: DolphinMessage, type: DolphinChat.Type): DolphinChat {
        return super.parseMedia(message, type)
    }

    private fun getDolphinChatPath(type: DolphinChat.Type): String? {
        return when (type) {
            DolphinChat.Type.AUDIO -> WEBCHAT_IN_AUDIO
            DolphinChat.Type.BUTTON_CAROUSEL -> WEBCHAT_OUT_BUTTON
            DolphinChat.Type.DOCUMENT -> WEBCHAT_IN_DOCUMENT
            DolphinChat.Type.IMAGE -> WEBCHAT_IN_IMAGE
            else -> null
        }
    }

    override fun parseButtonCarousel(message: DolphinMessage): DolphinChat {
        val dolphinChat = DolphinChat(
            answer = true,
            type = DolphinChat.Type.BUTTON_CAROUSEL,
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
                    carousel.id = dolphinChat.id.generateMD5()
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
            dolphinChat.buttonCarouselList = buttonCarouselList
        } catch (e: JSONException) {
            e.printStackTrace()
        }

        return dolphinChat

    }

    override fun parseQuickReply(message: DolphinMessage): DolphinChat {
        val dolphinChat = DolphinChat(
            answer = true,
            type = DolphinChat.Type.QUICK_REPLY,
            createdAt = Date(),
        )
        val quickReplies: MutableList<QuickReply> = ArrayList()

        buildQuickReplyListFromMessage(message.message ?: "", dolphinChat)

        return dolphinChat
    }
}