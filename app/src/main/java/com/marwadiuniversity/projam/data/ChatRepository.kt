package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.ChatMessage
import com.marwadiuniversity.projam.model.TeamConversation
import kotlinx.coroutines.flow.Flow

interface ChatRepository {
    suspend fun getTeamConversation(teamId: String): Result<TeamConversation>

    suspend fun getMessages(teamId: String, limit: Int = 50, before: String? = null): Result<List<ChatMessage>>

    suspend fun sendMessage(teamId: String, messageText: String): Result<ChatMessage>

    suspend fun deleteMessage(messageId: String, teamId: String): Result<Unit>

    suspend fun markMessagesAsRead(teamId: String): Result<Unit>

    fun observeConversationMessages(teamId: String): Flow<ChatMessage>

    fun observeConversationUpdates(): Flow<String>
}
