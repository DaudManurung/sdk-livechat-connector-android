package com.imi.dolphin.livechat.contract

import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.FileValidationResult
import com.imi.dolphin.livechat.model.GenerativeRatingType
import com.imi.dolphin.livechat.model.QuickReply
import java.io.File

interface ChatConnector {

    fun connect();
    fun dispose();
    fun sendFile(file : File, type : Chat.Type)
    fun validateFile(file : File) : FileValidationResult
    fun sendMessage(message : String);
    fun sendReaction(quickReply: QuickReply);
    fun cancelStreaming(transactionId : String);
    fun setTriggerMenu(menu : String, showTriggerMenu : Boolean = true);
    fun isHandedOverToAgent() : Boolean
    fun fetchGenerativeChatId(transactionId: String)
    fun sendGenerativeRating(generativeChatId: String, rating: GenerativeRatingType, feedback: String? = null)
    fun toggleFavoriteChat(generativeChatId: String, isFavorite: Boolean)
    fun getHistoryList(count: Int = 5)
    fun getTicketHistory(ticketNumber: String)
    fun deleteHistoryItem(ticketNumber: String)
    fun startNewChat()
}