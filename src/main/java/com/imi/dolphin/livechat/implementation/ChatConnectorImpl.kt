package com.imi.dolphin.livechat.implementation

import android.content.Context
import com.imi.dolphin.livechat.contract.ChatConnector
import com.imi.dolphin.livechat.model.Chat
import com.imi.dolphin.livechat.model.ConfirmationAction
import com.imi.dolphin.livechat.model.DolphinCore
import com.imi.dolphin.livechat.model.DolphinProfile
import com.imi.dolphin.livechat.model.GenerativeRatingType
import com.imi.dolphin.livechat.model.QuickReply
import com.imi.dolphin.livechat.model.FileValidationResult
import java.io.File

class ChatConnectorImpl(
    dolphinCore: DolphinCore,
    dolphinProfile: DolphinProfile,
    context: Context
) : ChatConnector {
    private var stompConnector: StompConnector = StompConnector(dolphinCore, dolphinProfile, context)

    override fun connect() {
        stompConnector.connectFresh()
    }

    override fun dispose() {
        stompConnector.dispose()
    }

    override fun sendFile(file: File, type: Chat.Type) {
        stompConnector.sendFile(file, type)
    }

    override fun validateFile(file: File): FileValidationResult {
        return stompConnector.validateFile(file)
    }

    override fun sendMessage(message: String) {
        stompConnector.sendMessage(message)
    }

    override fun sendReaction(quickReply: QuickReply) {
        stompConnector.sendReaction(quickReply)
    }

    override fun sendConfirmation(action: ConfirmationAction) {
        stompConnector.sendConfirmation(action)
    }

    override fun cancelStreaming(transactionId: String) {
        stompConnector.cancelStreaming(transactionId)
    }

    override fun setTriggerMenu(menu: String, showTriggerMenu: Boolean) {
        stompConnector.setTriggerMenu(menu, showTriggerMenu)
    }

    override fun isHandedOverToAgent(): Boolean {
        return stompConnector.isHandedOverToAgent()
    }

    override fun fetchGenerativeChatId(transactionId: String) {
        stompConnector.fetchGenerativeChatId(transactionId)
    }

    override fun sendGenerativeRating(generativeChatId: String, rating: GenerativeRatingType, feedback: String?) {
        stompConnector.sendGenerativeRating(generativeChatId, rating, feedback)
    }

    override fun toggleFavoriteChat(generativeChatId: String, isFavorite: Boolean) {
        stompConnector.toggleFavoriteChat(generativeChatId, isFavorite)
    }

    override fun getHistoryList(count: Int) {
        stompConnector.getHistoryList(count)
    }

    override fun getTicketHistory(ticketNumber: String) {
        stompConnector.getTicketHistory(ticketNumber)
    }

    override fun deleteHistoryItem(ticketNumber: String) {
        stompConnector.deleteHistoryItem(ticketNumber)
    }

    override fun startNewChat() {
        stompConnector.startNewChat()
    }
}