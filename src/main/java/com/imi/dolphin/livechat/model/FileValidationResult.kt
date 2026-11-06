package com.imi.dolphin.livechat.model

sealed class FileValidationResult {

    object Valid : FileValidationResult()

    data class Invalid(
        val reason: Reason,
        val message: String,
    ) : FileValidationResult()

    enum class Reason {
        RESTRICTED_CHARACTER,
        EXTENSION_NOT_ACCEPTED,
        EXCEEDS_MAX_SIZE,
        FILE_NOT_READABLE,
    }
}