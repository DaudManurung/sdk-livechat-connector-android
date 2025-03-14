package com.imi.dolphin.livechat.helper

import android.webkit.MimeTypeMap
import java.io.File

fun File.getMimeType(): String? {
    val extension = MimeTypeMap.getFileExtensionFromUrl(this.path)
    return MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension)?.lowercase()
}
