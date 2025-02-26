package com.imi.dolphin.livechat.internal.helper

import android.R
import com.imi.dolphin.livechat.internal.chat.data.ButtonCarousel
import com.imi.dolphin.livechat.internal.chat.data.DolphinAgent
import com.imi.dolphin.livechat.internal.chat.data.DolphinChat
import com.imi.dolphin.livechat.internal.chat.data.DolphinMessage
import com.imi.dolphin.livechat.internal.chat.data.QuickReply
import org.json.JSONException
import org.json.JSONObject
import java.util.Date


internal class ChatParserImpl(private val accessToken: String) : BaseChatParser(), ChatParser {


    private fun convertMessageToAgent(message: DolphinMessage): DolphinAgent {
        val agent = DolphinAgent()

        agent.userId = if (!agent.userId.isNullOrEmpty()) message.agent else "bot"
        agent.name = if (!agent.name.isNullOrEmpty()) message.agentName else "bot"
        agent.avatar = if (!agent.avatar.isNullOrEmpty()) message.agentAvatar else ""

        return agent
    }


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
        val dolphinChat = DolphinChat(
            id = message.transactionId ?: System.currentTimeMillis().toString(),
            answer = message.outbound,
            type = type,
            createdAt = Date(),
        )

        if (!message.attUrl.isNullOrEmpty()) {
            val mediaLink: String =
                if (message.attUrl!!.startsWith(CONSTANT_HTTP) || message.attUrl!!.startsWith(
                        CONSTANT_HTTPS
                    )
                ) {
                    message.attUrl + QUERY_ACCESS_TOKEN + accessToken
                } else {
                    message.attUrl!!
                }

            dolphinChat.mediaLink = mediaLink
        }

        if (!message.outbound) dolphinChat.state = DolphinChat.State.SENDING
        dolphinChat.dolphinAgent = convertMessageToAgent(message)

        return dolphinChat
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

        val buttonCarouselList : MutableList<QuickReply> = ArrayList()
        val msg : String = message.message ?: ""

        try {
            val jsonObject: JSONObject = JSONObject(msg)
            val jsonArray = jsonObject.getJSONArray("button")
            for (i in 0 until jsonArray.length()) {
                val carousel: ButtonCarousel = ButtonCarousel()
                val `object` = jsonArray.getJSONObject(i)
                if (`object`.has(CONSTANT_ID)) {
                    carousel.setId(`object`.getString(CONSTANT_ID))
                } else {
                    carousel.setId(DolphinUtils.generateMD5(dolphinChat.id))
                }
                carousel.setTitle(`object`.getString(CONSTANT_TITLE))
                carousel.setSubTitle(`object`.getString(CONSTANT_SUBTITLE))
                carousel.setButtonValues(setButtonProperties(`object`.getString("buttonValues")))
                carousel.setShown(false)

                if (`object`.has(CONSTANT_PICTURE_LINK)) {
                    carousel.setPictureLink(
                        setButtonPictureLink(
                            `object`.getString(
                                CONSTANT_PICTURE_LINK
                            )
                        )
                    )
                } else {
                    carousel.setPictureLink("")
                }

                dolphinCarousels.add(carousel)
            }
            dolphinChat.setDolphinCarousels(dolphinCarousels)
        } catch (e: JSONException) {
            e.printStackTrace()
        }

    }

    override fun parseQuickReply(message: DolphinMessage): DolphinChat {
        val dolphinChat = DolphinChat(
            answer = true,
            type = DolphinChat.Type.QUICK_REPLY,
            createdAt = Date(),
        )
        val quickReplies: MutableList<QuickReply> = ArrayList()
        val message1 : String = message.message ?: ""

        var prefix: Int = message1.lastIndexOf("replies:")
        val reply: String = message1.substring(prefix + 8, message1.length - 1);
        val replyArray : Array<String> = reply.split(",".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()

        for (replyText in replyArray) {
            if (!replyText.startsWith("title=") && !replyText.startsWith("Title=")) {
                val quickReply =
                    replyText.split(QUICK_REPLY_SEPARATOR.toRegex()).dropLastWhile { it.isEmpty() }
                        .toTypedArray()
                quickReplies.add(QuickReply(quickReply[0], quickReply[1]))
            } else {
                prefix = replyText.lastIndexOf("title=")
                dolphinChat.text = replyText.substring(prefix + 6)
                if (dolphinChat.text!!.startsWith("=")) {
                    dolphinChat.text = replyText.substring(1)
                }
            }
        }

        dolphinChat.quickReplyList = quickReplies

        return dolphinChat
    }
}