package com.imi.dolphin.livechat.model.event

import com.imi.dolphin.livechat.model.Chat

// PENTING: JANGAN kasih modifier `internal` di sini. Event ini di-post lewat EventBus ke
// aplikasi yang memakai SDK, jadi app harus bisa menyebut tipenya untuk bikin @Subscribe.
// Kalau `internal`, class-nya cuma kelihatan di dalam module SDK dan app akan kena error
// "Cannot access 'ChatHistoryEvent': it is internal in file".
data class ChatHistoryEvent(
    var status : Status,
    var chatList : List<Chat?> = ArrayList(),
    var message : String? = null,
)