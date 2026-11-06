package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.FileValidationResult

data class FileValidationEvent(
    val reason: FileValidationResult.Reason,
    val message: String,
    val fileName: String,
)