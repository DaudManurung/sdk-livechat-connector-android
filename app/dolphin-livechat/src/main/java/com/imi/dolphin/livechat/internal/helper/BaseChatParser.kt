package com.imi.dolphin.livechat.internal.helper

internal open class BaseChatParser {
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

        var accessToken: String? = null
    }
}