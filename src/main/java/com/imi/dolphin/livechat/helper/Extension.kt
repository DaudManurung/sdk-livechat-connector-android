package com.imi.dolphin.livechat.helper

import android.webkit.MimeTypeMap
import java.io.File

fun File.getMimeType(): String? {
    val extension = this.extension
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.lowercase())
        ?: "application/octet-stream"
}
