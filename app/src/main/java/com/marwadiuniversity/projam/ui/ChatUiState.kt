package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.ChatMessage
import com.marwadiuniversity.projam.model.TeamConversation

sealed interface TeamChatListUiState {
    data object Loading : TeamChatListUiState
    data class NoTeam(val message: String = "You must belong to an active project team to participate in team chat.") : TeamChatListUiState
    data class Success(val conversation: TeamConversation) : TeamChatListUiState
    data class Error(val message: String) : TeamChatListUiState
}

sealed interface ConversationUiState {
    data object Loading : ConversationUiState
    data class Success(
        val conversation: TeamConversation,
        val messages: List<ChatMessage>,
        val currentUserId: String,
        val isSending: Boolean = false,
        val sendError: String? = null
    ) : ConversationUiState
    data class Error(val message: String) : ConversationUiState
}

sealed interface DeleteMessageUiState {
    data object Idle : DeleteMessageUiState
    data class Deleting(val messageId: String) : DeleteMessageUiState
    data object Success : DeleteMessageUiState
    data class Error(val message: String) : DeleteMessageUiState
}
