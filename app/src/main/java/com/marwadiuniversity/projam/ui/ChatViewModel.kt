package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.AuthRepository
import com.marwadiuniversity.projam.data.AuthRepositoryImpl
import com.marwadiuniversity.projam.data.ChatRepository
import com.marwadiuniversity.projam.data.ChatRepositoryImpl
import com.marwadiuniversity.projam.data.StudentRepository
import com.marwadiuniversity.projam.data.StudentRepositoryImpl
import com.marwadiuniversity.projam.model.ChatMessage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

class ChatViewModel(
    private val authRepository: AuthRepository,
    private val studentRepository: StudentRepository,
    private val chatRepository: ChatRepository
) : ViewModel() {

    private val _chatListState = MutableStateFlow<TeamChatListUiState>(TeamChatListUiState.Loading)
    val chatListState: StateFlow<TeamChatListUiState> = _chatListState.asStateFlow()

    private val _conversationState = MutableStateFlow<ConversationUiState>(ConversationUiState.Loading)
    val conversationState: StateFlow<ConversationUiState> = _conversationState.asStateFlow()

    private val _deleteMessageState = MutableStateFlow<DeleteMessageUiState>(DeleteMessageUiState.Idle)
    val deleteMessageState: StateFlow<DeleteMessageUiState> = _deleteMessageState.asStateFlow()

    private var activeTeamId: String? = null
    private var realtimeJob: Job? = null

    init {
        loadChatList()
        observeConversationUpdates()
    }

    private fun observeConversationUpdates() {
        chatRepository.observeConversationUpdates()
            .onEach {
                loadChatList()
            }
            .catch { }
            .launchIn(viewModelScope)
    }

    fun loadChatList() {
        viewModelScope.launch {
            _chatListState.value = TeamChatListUiState.Loading

            val user = authRepository.getCurrentUserProfile()
            if (user == null) {
                _chatListState.value = TeamChatListUiState.Error("User is not authenticated.")
                return@launch
            }

            val teamResult = studentRepository.getMyTeamDetails()
            teamResult.fold(
                onSuccess = { teamDetails ->
                    if (teamDetails == null) {
                        _chatListState.value = TeamChatListUiState.NoTeam()
                    } else {
                        val convResult = chatRepository.getTeamConversation(teamDetails.team.id)
                        convResult.fold(
                            onSuccess = { conv ->
                                _chatListState.value = TeamChatListUiState.Success(conv)
                            },
                            onFailure = { err ->
                                _chatListState.value = TeamChatListUiState.Error(
                                    err.message ?: "Failed to load team conversation."
                                )
                            }
                        )
                    }
                },
                onFailure = { err ->
                    _chatListState.value = TeamChatListUiState.Error(
                        err.message ?: "Failed to load team information."
                    )
                }
            )
        }
    }

    fun loadConversation(teamId: String) {
        activeTeamId = teamId
        viewModelScope.launch {
            _conversationState.value = ConversationUiState.Loading

            val currentUser = authRepository.getCurrentUserProfile()
            val currentUserId = currentUser?.id ?: ""

            val convResult = chatRepository.getTeamConversation(teamId)
            val messagesResult = chatRepository.getMessages(teamId)

            if (convResult.isSuccess && messagesResult.isSuccess) {
                val conv = convResult.getOrThrow()
                val messages = messagesResult.getOrThrow()

                _conversationState.value = ConversationUiState.Success(
                    conversation = conv,
                    messages = messages,
                    currentUserId = currentUserId
                )

                // Mark messages as read
                chatRepository.markMessagesAsRead(teamId)
                loadChatList()

                // Start observing realtime messages for this conversation
                startRealtimeObservation(teamId, currentUserId)
            } else {
                val errorMsg = convResult.exceptionOrNull()?.message
                    ?: messagesResult.exceptionOrNull()?.message
                    ?: "Failed to load conversation."
                _conversationState.value = ConversationUiState.Error(errorMsg)
            }
        }
    }

    private fun startRealtimeObservation(teamId: String, currentUserId: String) {
        realtimeJob?.cancel()
        realtimeJob = chatRepository.observeConversationMessages(teamId)
            .onEach { incomingMessage ->
                val currentState = _conversationState.value
                if (currentState is ConversationUiState.Success) {
                    val existing = currentState.messages
                    val index = existing.indexOfFirst { it.id == incomingMessage.id }

                    val updatedList = if (index != -1) {
                        existing.toMutableList().apply {
                            set(index, incomingMessage.copy(isMine = incomingMessage.senderId == currentUserId))
                        }
                    } else {
                        existing.toMutableList().apply {
                            add(incomingMessage.copy(isMine = incomingMessage.senderId == currentUserId))
                        }
                    }

                    _conversationState.value = currentState.copy(
                        messages = updatedList,
                        conversation = currentState.conversation.copy(
                            lastMessageText = incomingMessage.messageText,
                            lastMessageSenderName = incomingMessage.senderName,
                            lastMessageAt = incomingMessage.createdAt
                        )
                    )

                    // Automatically mark as read if conversation is open
                    chatRepository.markMessagesAsRead(teamId)
                }
            }
            .catch { }
            .launchIn(viewModelScope)
    }

    fun sendMessage(teamId: String, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        val currentState = _conversationState.value
        if (currentState is ConversationUiState.Success) {
            _conversationState.value = currentState.copy(isSending = true, sendError = null)
        }

        viewModelScope.launch {
            val result = chatRepository.sendMessage(teamId, trimmed)
            val state = _conversationState.value
            if (state is ConversationUiState.Success) {
                result.fold(
                    onSuccess = { newMsg ->
                        val existing = state.messages
                        val updatedList = if (existing.none { it.id == newMsg.id }) {
                            existing + newMsg.copy(isMine = true)
                        } else {
                            existing
                        }
                        _conversationState.value = state.copy(
                            messages = updatedList,
                            isSending = false,
                            sendError = null
                        )
                        loadChatList()
                    },
                    onFailure = { err ->
                        _conversationState.value = state.copy(
                            isSending = false,
                            sendError = err.message ?: "Failed to send message."
                        )
                    }
                )
            }
        }
    }

    fun deleteMessage(messageId: String, teamId: String) {
        viewModelScope.launch {
            _deleteMessageState.value = DeleteMessageUiState.Deleting(messageId)

            val result = chatRepository.deleteMessage(messageId, teamId)
            result.fold(
                onSuccess = {
                    _deleteMessageState.value = DeleteMessageUiState.Success
                    val state = _conversationState.value
                    if (state is ConversationUiState.Success) {
                        val updated = state.messages.map {
                            if (it.id == messageId) {
                                it.copy(isDeleted = true, messageText = "This message was deleted")
                            } else {
                                it
                            }
                        }
                        _conversationState.value = state.copy(messages = updated)
                    }
                    loadChatList()
                },
                onFailure = { err ->
                    _deleteMessageState.value = DeleteMessageUiState.Error(
                        err.message ?: "Failed to delete message."
                    )
                }
            )
        }
    }

    fun clearDeleteState() {
        _deleteMessageState.value = DeleteMessageUiState.Idle
    }

    fun onConversationClosed() {
        realtimeJob?.cancel()
        realtimeJob = null
        activeTeamId = null
    }

    override fun onCleared() {
        super.onCleared()
        onConversationClosed()
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(ChatViewModel::class.java)) {
                return ChatViewModel(
                    authRepository = AuthRepositoryImpl.getInstance(context),
                    studentRepository = StudentRepositoryImpl.getInstance(context),
                    chatRepository = ChatRepositoryImpl.getInstance(context)
                ) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
