package com.imi.dolphin.livechat.model

data class ChatSourceDocument(
    val id: String? = null,
    val title: String? = null,
    val filePath: String? = null,
    val downloadable: Boolean = false,
    val url: String? = null,
)