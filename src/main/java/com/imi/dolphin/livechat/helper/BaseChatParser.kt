package com.imi.dolphin.livechat.helper

import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.ButtonAction
import com.imi.dolphin.livechat.model.ButtonActionType
import com.imi.dolphin.livechat.model.ButtonCarousel
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ChatPayload
import com.imi.dolphin.livechat.model.ChatSourceDocument
import com.imi.dolphin.livechat.model.DolphinTicket
import com.imi.dolphin.livechat.model.QuickReply
import com.imi.dolphin.livechat.model.QuickReplyReactionType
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

        // --- Pattern untuk klasifikasi ButtonActionType, porting dari renderButton() di web ---
        private const val CONSTANT_ACTION_NAME = "name"
        private const val CONSTANT_ACTION_VALUE = "value"
        private const val MARKER_FORM = "form.client"
        private const val MARKER_PAYMENT = "payment.client"
        private const val MARKER_THINK = "think.3dolphins.ai"
        private const val MARKER_WIDGET = "view=widget"

        // Marker internal server buat automation/bot flow, BUKAN agent manusia beneran
        // (dipakai buat exclude dari deteksi handover, lihat convertMessageToAgent()).
        const val CONSTANT_TICKET_AUTOMATION = "ticket-automation"

        // --- Reaction bar (👍/👎): quick reply yang value-nya berupa marker survey ini ---
        private const val MARKER_LIKE_SURVEY = "{like-survey:"
        private const val MARKER_DISLIKE_SURVEY = "{dislike-survey:"
        const val REACTION_EMOJI_LIKE = "👍"
        const val REACTION_EMOJI_DISLIKE = "👎"

        // Regex generik pendeteksi URL di dalam teks pesan (porting dari urlify() di web),
        // dipakai buat nemuin link "Rate My Service" (URL yang mengandung "view=widget").
        private val REGEX_URL_IN_TEXT = Regex(
            "https?://(www\\.)?[-a-zA-Z0-9@:%.,_+~#=|]{1,256}\\.[a-zA-Z0-9()]{1,6}\\b([-a-zA-Z0-9()@:%_+.,~#?&/=|]*)" +
                    "|(www\\.)?[-a-zA-Z0-9@:%.,_+~#=|]{1,256}\\.[a-zA-Z0-9()]{1,6}\\b([-a-zA-Z0-9()@:%_+.,~#?&/=|]*)"
        )

        // Sama persis dengan regex isValidUrl() di web (js/chat.js)
        private val REGEX_VALID_URL =
            Regex("(http|https)://(\\w+:{0,1}\\w*)?(\\S+)(:[0-9]+)?(/|/([\\w#!:.?+=&%!\\-/]))?")

        // Deteksi sederhana markup HTML mentah (pengganti DOMParser di web, yang tidak tersedia di Android)
        private val REGEX_HTML_TAG = Regex("<[a-zA-Z][\\s\\S]*>")
    }

    /**
     * Parse mentah JSONArray `buttonValues` menjadi list [ButtonAction] yang sudah
     * terklasifikasi tipenya (deeplink/form/payment/think/widget/html/quick reply).
     */
    fun parseButtonActions(buttonValues: JSONArray?): List<ButtonAction> {
        if (buttonValues == null) return emptyList()

        val actions = mutableListOf<ButtonAction>()
        for (i in 0 until buttonValues.length()) {
            val actionObject = buttonValues.optJSONObject(i) ?: continue
            val name = actionObject.optString(CONSTANT_ACTION_NAME)
            val value = actionObject.optString(CONSTANT_ACTION_VALUE)
            actions.add(ButtonAction(name = name, value = value, type = classifyButtonActionType(value)))
        }
        return actions
    }

    private fun classifyButtonActionType(rawValue: String): ButtonActionType {
        val value = rawValue.trim()
        return when {
            isHtmlString(value) -> ButtonActionType.HTML
            !isValidActionUrl(value) -> ButtonActionType.QUICK_REPLY
            value.contains(MARKER_FORM) -> ButtonActionType.FORM
            value.contains(MARKER_PAYMENT) -> ButtonActionType.PAYMENT
            value.contains(MARKER_THINK) -> ButtonActionType.THINK
            value.contains(MARKER_WIDGET) -> ButtonActionType.WIDGET
            else -> ButtonActionType.DEEPLINK
        }
    }

    private fun isValidActionUrl(value: String): Boolean = REGEX_VALID_URL.containsMatchIn(value)

    private fun isHtmlString(value: String): Boolean = REGEX_HTML_TAG.containsMatchIn(value)

    /** Klasifikasi apakah sebuah quick reply itu reaction bar (like/dislike) atau quick reply biasa. */
    fun classifyQuickReplyReaction(value: String): QuickReplyReactionType = when {
        value.startsWith(MARKER_LIKE_SURVEY) -> QuickReplyReactionType.LIKE
        value.startsWith(MARKER_DISLIKE_SURVEY) -> QuickReplyReactionType.DISLIKE
        else -> QuickReplyReactionType.NONE
    }

    /** Emoji yang ditampilkan buat reaction tertentu, atau null kalau bukan reaction. */
    fun reactionEmoji(reactionType: QuickReplyReactionType): String? = when (reactionType) {
        QuickReplyReactionType.LIKE -> REACTION_EMOJI_LIKE
        QuickReplyReactionType.DISLIKE -> REACTION_EMOJI_DISLIKE
        QuickReplyReactionType.NONE -> null
    }

    /**
     * Kalau teks pesan mentah ini sebenarnya reaction bar yang tersimpan sebagai history
     * (mis. ticket.message == "{like-survey:xxxx}"), kembalikan emoji penggantinya.
     * Null kalau teks ini bukan reaction survey.
     */
    fun reactionEmojiFromRawMessage(rawMessage: String?): String? {
        if (rawMessage.isNullOrEmpty()) return null
        return reactionEmoji(classifyQuickReplyReaction(rawMessage))
    }

    /**
     * Cari URL "Rate My Service" (mengandung "view=widget") di dalam sebuah teks pesan.
     * Null kalau tidak ada URL semacam itu di teks tersebut.
     */
    fun extractFeedbackFormUrl(text: String?): String? {
        if (text.isNullOrEmpty()) return null
        return REGEX_URL_IN_TEXT.findAll(text)
            .map { it.value }
            .firstOrNull { it.contains(MARKER_WIDGET) }
    }

    /**
     * Parse `sourceDocument` (JSON string array of {title, file_path, downloadable, id}) jadi
     * List<ChatSourceDocument>, porting dari buildSourceDocumentHtml() di web.
     *
     * Null kalau: fitur dimatikan (enableShowDocumentSource = false), raw-nya kosong,
     * gagal di-parse, atau hasilnya bukan array/array kosong — sama seperti web yang
     * return string kosong ('') di semua kondisi itu (biar app cukup cek null utk skip render).
     */
    fun parseSourceDocuments(raw: String?): List<ChatSourceDocument>? {
        if (!dolphinCore.enableShowDocumentSource) return null
        if (raw.isNullOrEmpty()) return null

        return try {
            val jsonArray = JSONArray(raw)
            if (jsonArray.length() == 0) return null

            (0 until jsonArray.length()).mapNotNull { i ->
                val obj = jsonArray.optJSONObject(i) ?: return@mapNotNull null
                val filePath = obj.optString("file_path").takeIf { it.isNotEmpty() }
                ChatSourceDocument(
                    id = obj.optString(CONSTANT_ID).takeIf { it.isNotEmpty() },
                    title = obj.optString(CONSTANT_TITLE).takeIf { it.isNotEmpty() } ?: "Document",
                    filePath = filePath,
                    downloadable = obj.optBoolean("downloadable", false),
                    url = filePath?.let { parseFileLink(it) },
                )
            }.takeIf { it.isNotEmpty() }
        } catch (e: JSONException) {
            Timber.tag("parseSourceDocuments").e(e)
            null
        }
    }

    /** `file_path` adalah JSON string bersarang `{bucket, filename, contentType, fileLink}`. */
    private fun parseFileLink(filePathJson: String): String? {
        return try {
            JSONObject(filePathJson).optString("fileLink").takeIf { it.isNotEmpty() }
        } catch (e: JSONException) {
            null
        }
    }

    fun setButtonProperties(`object`: String): JSONArray {
        var jsonArray: JSONArray

        try {
            jsonArray = JSONArray(`object`)
        } catch (e: JSONException) {
            jsonArray = JSONArray()
            Timber.tag("setButtonProperties").e(e)
        }

        return jsonArray
    }

    private fun setButtonPictureLink(bucketLink: String): String {
        var pictureLink: String
        try {
            if (bucketLink.startsWith(CONSTANT_HTTPS) || bucketLink.startsWith(CONSTANT_HTTP)) {
                pictureLink = bucketLink
            } else {
                val `object` = JSONObject(bucketLink)
                pictureLink =
                    (dolphinCore.channelUrl + WEBCHAT_OUT_BUTTON) + `object`.getString(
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
                quickReplies.add(
                    QuickReply(
                        label = quickReply[0],
                        value = quickReply[1],
                        reactionType = classifyQuickReplyReaction(quickReply[1])
                    )
                )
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


                val rawButtonValues = setButtonProperties(`object`.optString("buttonValues"))
                val carousel = ButtonCarousel(
                    id = getId(),
                    title = `object`.optString(CONSTANT_TITLE),
                    subTitle = `object`.optString(CONSTANT_SUBTITLE),
                    buttonValues = rawButtonValues,
                    buttonActions = parseButtonActions(rawButtonValues),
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
            Timber.e(e)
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
            Timber.e(e)
            ""
        }
    }

    fun convertMessageToAgent(message: ChatPayload): DolphinAgent {
        // FIX: sebelumnya kode ini cek `agent.userId`/`agent.name`/`agent.avatar` yang baru saja
        // dibuat dari `DolphinAgent()` (selalu null/kosong), bukan `message.xxx` yang datang dari
        // server. Akibatnya agent.name SELALU jatuh ke fallback "bot", walau pesannya sebenarnya
        // dari agent manusia. Ini yang bikin handover nggak pernah kedetek.
        //
        // isHumanAgent = true kalau agentName ada isinya DAN bukan "ticket-automation"
        // (marker internal buat automation/bot, bukan agent manusia beneran) — mengikuti logic
        // di web (incomingMessage(): isEmptyData(payload.agentName) && payload.agent !== "ticket-automation").
        val isHumanAgent = !message.agentName.isNullOrEmpty() && message.agent != CONSTANT_TICKET_AUTOMATION

        return DolphinAgent(
            userId = message.agent ?: "bot",
            name = if (isHumanAgent) message.agentName else "bot",
            avatar = message.agentAvatar.orEmpty(),
            isHumanAgent = isHumanAgent
        )
    }
}