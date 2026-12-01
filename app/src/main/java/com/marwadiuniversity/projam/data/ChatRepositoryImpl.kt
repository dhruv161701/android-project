package com.marwadiuniversity.projam.data

import android.content.Context
import com.marwadiuniversity.projam.model.ChatMessage
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TeamConversation
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

class ChatRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : ChatRepository {

    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _messagesFlow = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 64)
    private val _conversationUpdatesFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)

    init {
        setupRealtimeSubscription()
    }

    private fun setupRealtimeSubscription() {
        repositoryScope.launch {
            try {
                val channel = client.channel("projam_chat_realtime")
                val chatMessagesFlow = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "chat_messages"
                }

                chatMessagesFlow.onEach { action ->
                    when (action) {
                        is PostgresAction.Insert -> {
                            val record = action.record
                            val currentUserId = client.auth.currentUserOrNull()?.id
                            val message = ChatMessage.fromJsonObject(record, currentUserId)
                            _messagesFlow.tryEmit(message)
                            _conversationUpdatesFlow.tryEmit("new_message")
                        }
                        is PostgresAction.Update -> {
                            val record = action.record
                            val currentUserId = client.auth.currentUserOrNull()?.id
                            val message = ChatMessage.fromJsonObject(record, currentUserId)
                            _messagesFlow.tryEmit(message)
                            _conversationUpdatesFlow.tryEmit("message_updated")
                        }
                        is PostgresAction.Delete -> {
                            _conversationUpdatesFlow.tryEmit("message_deleted")
                        }
                        else -> Unit
                    }
                }.catch {
                    // Suppress or handle channel disconnection
                }.launchIn(this)

                channel.subscribe()
            } catch (_: Exception) {
                // Ignore if realtime server is unreachable, fall back to local flow
            }
        }
    }

    override fun observeConversationMessages(teamId: String): Flow<ChatMessage> =
        _messagesFlow.asSharedFlow()

    override fun observeConversationUpdates(): Flow<String> =
        _conversationUpdatesFlow.asSharedFlow()

    override suspend fun getTeamConversation(teamId: String): Result<TeamConversation> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            val response = client.postgrest.rpc(
                function = "get_team_conversation",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val conversation = TeamConversation.fromJsonObject(jsonElement.jsonObject)
            Result.success(conversation)
        } catch (e: Exception) {
            // Local fallback simulation
            val cachedTeamJson = devRolePreferences.getCachedTeam(user.id)
            val teamName = if (!cachedTeamJson.isNullOrBlank()) {
                try {
                    StudentTeamDetails.fromJsonString(cachedTeamJson).team.name
                } catch (_: Exception) {
                    "Project Team"
                }
            } else {
                "Project Team"
            }

            val cachedMessages = getLocalMessages(teamId)
            val lastMsg = cachedMessages.lastOrNull()
            val lastRead = devRolePreferences.getLastReadTime(teamId)
            val unreadCount = if (lastRead != null) {
                cachedMessages.count { it.createdAt > lastRead && !it.isMine && !it.isDeleted }
            } else {
                cachedMessages.count { !it.isMine && !it.isDeleted }
            }

            val conv = TeamConversation(
                id = "conv_$teamId",
                teamId = teamId,
                teamName = teamName,
                memberCount = if (!cachedTeamJson.isNullOrBlank()) {
                    try {
                        StudentTeamDetails.fromJsonString(cachedTeamJson).members.size
                    } catch (_: Exception) {
                        2
                    }
                } else 2,
                lastMessageText = lastMsg?.messageText,
                lastMessageSenderName = lastMsg?.senderName,
                lastMessageAt = lastMsg?.createdAt,
                unreadCount = unreadCount
            )
            Result.success(conv)
        }
    }

    override suspend fun getMessages(
        teamId: String,
        limit: Int,
        before: String?
    ): Result<List<ChatMessage>> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            val response = client.postgrest.rpc(
                function = "get_team_messages",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    put("p_limit", limit)
                    if (before != null) put("p_before", before)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val list = jsonElement.jsonArray.map {
                ChatMessage.fromJsonObject(it.jsonObject, user.id)
            }
            Result.success(list)
        } catch (e: Exception) {
            // Fallback to local storage
            val messages = getLocalMessages(teamId)
            val list = messages.map { it.copy(isMine = it.senderId == user.id) }
            Result.success(list)
        }
    }

    override suspend fun sendMessage(
        teamId: String,
        messageText: String
    ): Result<ChatMessage> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        val trimmed = messageText.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("Message cannot be empty."))
        }

        return try {
            val response = client.postgrest.rpc(
                function = "send_chat_message",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                    put("p_message_text", trimmed)
                }
            )
            val jsonElement = Json.parseToJsonElement(response.data)
            val message = ChatMessage.fromJsonObject(jsonElement.jsonObject, user.id)
            _messagesFlow.tryEmit(message)
            _conversationUpdatesFlow.tryEmit("new_message")
            Result.success(message)
        } catch (e: Exception) {
            // Fallback to local message creation
            val userName = user.userMetadata?.get("full_name")?.jsonPrimitive?.content
                ?: user.userMetadata?.get("name")?.jsonPrimitive?.content
                ?: user.email?.substringBefore("@")
                ?: "Me"
            val nowStr = getIsoTimestamp()
            val newMsg = ChatMessage(
                id = UUID.randomUUID().toString(),
                conversationId = "conv_$teamId",
                teamId = teamId,
                senderId = user.id,
                senderName = userName,
                messageText = trimmed,
                isDeleted = false,
                createdAt = nowStr,
                isMine = true
            )
            addLocalMessage(teamId, newMsg)
            _messagesFlow.tryEmit(newMsg)
            _conversationUpdatesFlow.tryEmit("new_message")
            Result.success(newMsg)
        }
    }

    override suspend fun deleteMessage(
        messageId: String,
        teamId: String
    ): Result<Unit> {
        val user = client.auth.currentUserOrNull()
            ?: return Result.failure(IllegalStateException("User is not authenticated."))

        return try {
            client.postgrest.rpc(
                function = "delete_chat_message",
                parameters = buildJsonObject {
                    put("p_message_id", messageId)
                }
            )
            _conversationUpdatesFlow.tryEmit("message_deleted")
            Result.success(Unit)
        } catch (e: Exception) {
            // Local fallback
            val current = getLocalMessages(teamId)
            val updated = current.map {
                if (it.id == messageId) {
                    it.copy(isDeleted = true, messageText = "This message was deleted")
                } else {
                    it
                }
            }
            saveLocalMessages(teamId, updated)
            val updatedMsg = updated.firstOrNull { it.id == messageId }
            if (updatedMsg != null) {
                _messagesFlow.tryEmit(updatedMsg)
            }
            _conversationUpdatesFlow.tryEmit("message_deleted")
            Result.success(Unit)
        }
    }

    override suspend fun markMessagesAsRead(teamId: String): Result<Unit> {
        val nowStr = getIsoTimestamp()
        devRolePreferences.saveLastReadTime(teamId, nowStr)

        return try {
            client.postgrest.rpc(
                function = "mark_chat_messages_read",
                parameters = buildJsonObject {
                    put("p_team_id", teamId)
                }
            )
            _conversationUpdatesFlow.tryEmit("marked_read")
            Result.success(Unit)
        } catch (_: Exception) {
            _conversationUpdatesFlow.tryEmit("marked_read")
            Result.success(Unit)
        }
    }

    private fun getIsoTimestamp(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date())
    }

    private fun getLocalMessages(teamId: String): List<ChatMessage> {
        val jsonStr = devRolePreferences.getCachedMessages(teamId) ?: return emptyList()
        return try {
            val array = Json.parseToJsonElement(jsonStr).jsonArray
            array.mapNotNull { (it as? JsonObject)?.let { obj -> ChatMessage.fromJsonObject(obj) } }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun addLocalMessage(teamId: String, message: ChatMessage) {
        val current = getLocalMessages(teamId).toMutableList()
        current.add(message)
        saveLocalMessages(teamId, current)
    }

    private fun saveLocalMessages(teamId: String, messages: List<ChatMessage>) {
        val array = buildJsonArray {
            messages.forEach { add(it.toJsonObject()) }
        }
        devRolePreferences.saveCachedMessages(teamId, array.toString())
    }

    companion object {
        @Volatile
        private var instance: ChatRepositoryImpl? = null

        fun getInstance(context: Context): ChatRepositoryImpl {
            return instance ?: synchronized(this) {
                instance ?: ChatRepositoryImpl(
                    devRolePreferences = DevRolePreferences.getInstance(context)
                ).also { instance = it }
            }
        }
    }
}
