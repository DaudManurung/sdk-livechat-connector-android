package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.ButtonCarousel
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.QuickReply
import com.imi.dolphin.livechat.model.DolphinAccessToken
import com.imi.dolphin.livechat.helper.AuthHelper.generateMD5
import com.imi.dolphin.livechat.model.DolphinAgent
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.util.Date


internal open class BaseChatParser(
    var dolphinCore: DolphinCore, var dolphinAccessToken: DolphinAccessToken
) {
    companion object {
        const val MEDIA_IMAGES_BUTTON: String = "media-images-button"
        const val QUERY_ACCESS_TOKEN: String = "?access_token="
        const val WEBCHAT_OUT_BUTTON: String = "/webchat/out/button/"
        const val WEBCHAT_OUT_IMAGE: String = "/webchat/out/image/"
        const val WEBCHAT_IN_IMAGE: String = "/webchat/in/image/"
        const val WEBCHAT_IN_VIDEO: String = "/webchat/in/video/"
        const val WEBCHAT_IN_AUDIO: String = "/webchat/in/audio/"
        const val WEBCHAT_IN_DOCUMENT: String = "/webchat/in/document/"
        const val CONSTANT_PICTURE_LINK: String = "pictureLink"
        const val CONSTANT_FILENAME: String = "filename"
        const val CONSTANT_ID: String = "id"
        const val CONSTANT_TITLE: String = "title"
        const val CONSTANT_SUBTITLE: String = "subTitle"
        const val CONSTANT_HTTPS: String = "https://"
        const val CONSTANT_HTTP: String = "http://"

        const val QUICK_REPLY_SEPARATOR = "@===@"

        val regexQuickReply: Regex = Regex(".*\\{replies.*")
        val regexButtonCarousel: Regex = Regex(".*\\{button.*")
    }

    fun Timber.Forest.logThis(): Timber.Tree {
        return Timber.tag(Thread.currentThread().stackTrace[2].methodName)
    }


    fun setButtonProperties(`object`: String): JSONArray {
        var jsonArray: JSONArray

        try {
            jsonArray = JSONArray(`object`)
        } catch (e: JSONException) {
            jsonArray = JSONArray()
            Timber.tag("setButtonProperties").e(e)
        }

        return jsonArray;
    }

    fun setButtonPictureLink(bucketLink: String): String {
        var pictureLink: String
        try {
            if (bucketLink.startsWith(CONSTANT_HTTPS) || bucketLink.startsWith(CONSTANT_HTTP)) {
                pictureLink = bucketLink
            } else {
                val `object` = JSONObject(bucketLink)
                pictureLink =
                    (dolphinCore.channelUrl + WEBCHAT_OUT_BUTTON).toString() + `object`.getString(
                        CONSTANT_FILENAME
                    ) + QUERY_ACCESS_TOKEN + dolphinAccessToken.accessToken
            }
        } catch (e: JSONException) {
            pictureLink = ""
            e.printStackTrace()
        }
        return pictureLink
    }

    fun buildQuickReplyListFromMessage(message: String, chat: Chat) {
        val quickReplies: MutableList<QuickReply> = ArrayList()

        var prefix = message.lastIndexOf("replies:")
        val reply = message.substring(prefix + 8, message.length - 1)
        val replyArray = reply.split(",".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()

        for (replyText in replyArray) {
            if (!replyText.startsWith("title=") && !replyText.startsWith("Title=")) {
                val quickReply =
                    replyText.split(QUICK_REPLY_SEPARATOR.toRegex()).dropLastWhile { it.isEmpty() }
                        .toTypedArray()
                quickReplies.add(QuickReply(quickReply[0], quickReply[1]))
            } else {
                prefix = replyText.lastIndexOf("title=")
                chat.text = replyText.substring(prefix + 6)
                if (chat.text!!.startsWith("=")) {
                    chat.text = replyText.substring(1)
                }
            }
        }

        chat.quickReplyList = quickReplies
    }

    fun buildButtonCarouselListFromMessage(message: String, chat: Chat) {
        val dolphinCarousels: MutableList<ButtonCarousel> = ArrayList()

        try {
            val messageJson = JSONObject(message)

            val jsonArray = messageJson.getJSONArray("button")
            for (i in 0 until jsonArray.length()) {
                val `object`: JSONObject = jsonArray.getJSONObject(i)

                fun getId(): String? {
                    return if (`object`.has(CONSTANT_ID) && !`object`.optString(CONSTANT_ID)
                            .isNullOrEmpty()
                    ) {
                        `object`.optString(CONSTANT_ID)
                    } else {
                        chat.id.generateMD5()
                    }
                }


                val carousel: ButtonCarousel = ButtonCarousel(
                    id = getId(),
                    title = `object`.optString(CONSTANT_TITLE),
                    subTitle = `object`.optString(CONSTANT_SUBTITLE),
                    buttonValues = setButtonProperties(`object`.optString("buttonValues")),
                    pictureLink = if (`object`.has(CONSTANT_PICTURE_LINK)) setButtonPictureLink(
                        `object`.optString(
                            CONSTANT_PICTURE_LINK
                        )
                    ) else null
                )

                dolphinCarousels.add(carousel)
            }

            chat.buttonCarouselList = dolphinCarousels

        } catch (e: JSONException) {
            Timber.logThis().e(e)
        }

    }

    open fun parseMedia(message: ChatPayload, type: Chat.Type): Chat {
        val chat = Chat(
            id = message.transactionId ?: System.currentTimeMillis().toString(),
            answer = message.outbound ?: false,
            type = type,
            createdAt = Date(),
        )

        if (!message.attUrl.isNullOrEmpty()) {
            val mediaLink: String =
                if (message.attUrl!!.startsWith(CONSTANT_HTTP) || message.attUrl!!.startsWith(
                        CONSTANT_HTTPS
                    )
                ) {
                    message.attUrl + QUERY_ACCESS_TOKEN + dolphinAccessToken.accessToken
                } else {
                    message.attUrl!!
                }

            chat.mediaLink = mediaLink
        }

        if (message.outbound != true) chat.state = Chat.State.SENDING
        chat.dolphinAgent = convertMessageToAgent(message)

        return chat
    }

    fun parseMediaFromTicket(ticket: DolphinTicket, type: Chat.Type): Chat {
        val createdAt = Date(ticket.createdDate)

        val chat = Chat(
            answer = ticket.answer,
            type = type,
            createdAt = createdAt,
            mediaLink = getChatImageMediaLink(ticket, type)
        )

        return chat
    }

    private fun getChatImageMediaLink(
        ticket: DolphinTicket, type: Chat.Type
    ): String {
        val mediaLinkJson = JSONObject(
            when (type) {
                Chat.Type.AUDIO -> ticket.audioLink.orEmpty()
                Chat.Type.DOCUMENT -> ticket.documentLink.orEmpty()
                Chat.Type.IMAGE -> ticket.pictureLink.orEmpty()
                Chat.Type.VIDEO -> ticket.videoLink.orEmpty()
                else -> ""
            }
        )

        return try {
            val baseUrl = dolphinCore.channelUrl
            val filename = mediaLinkJson.optString(CONSTANT_FILENAME)
            val accessToken = "$QUERY_ACCESS_TOKEN${dolphinAccessToken.accessToken}"

            if (ticket.answer) {
                when (type) {
                    Chat.Type.IMAGE -> {
                        when {
                            filename.matches(Regex("^http")) -> filename
                            mediaLinkJson.optString("bucket") == MEDIA_IMAGES_BUTTON -> "$baseUrl$WEBCHAT_OUT_BUTTON$filename$accessToken"
                            else -> "$baseUrl$WEBCHAT_OUT_IMAGE$filename$accessToken"
                        }
                    }

                    Chat.Type.AUDIO, Chat.Type.DOCUMENT, Chat.Type.VIDEO -> "$baseUrl$WEBCHAT_OUT_BUTTON$filename$accessToken"
                    else -> ""
                }
            } else {
                val mediaPath = when (type) {
                    Chat.Type.AUDIO -> WEBCHAT_IN_AUDIO
                    Chat.Type.DOCUMENT -> WEBCHAT_IN_DOCUMENT
                    Chat.Type.IMAGE -> WEBCHAT_IN_IMAGE
                    Chat.Type.VIDEO -> WEBCHAT_IN_VIDEO
                    else -> ""
                }
                "$baseUrl$mediaPath$filename$accessToken"
            }
        } catch (e: JSONException) {
            Timber.logThis().e(e)
            ""
        }
    }

    fun convertMessageToAgent(message: ChatPayload): DolphinAgent {
        val agent = DolphinAgent()

        agent.userId = if (!agent.userId.isNullOrEmpty()) message.agent else "bot"
        agent.name = if (!agent.name.isNullOrEmpty()) message.agentName else "bot"
        agent.avatar = if (!agent.avatar.isNullOrEmpty()) message.agentAvatar else ""

        return agent
    }
}