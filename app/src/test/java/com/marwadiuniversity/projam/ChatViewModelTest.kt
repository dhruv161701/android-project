package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.ChatRepository
import com.marwadiuniversity.projam.model.ChatMessage
import com.marwadiuniversity.projam.model.Project
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.Team
import com.marwadiuniversity.projam.model.TeamConversation
import com.marwadiuniversity.projam.model.TeamMember
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.ChatViewModel
import com.marwadiuniversity.projam.ui.ConversationUiState
import com.marwadiuniversity.projam.ui.DeleteMessageUiState
import com.marwadiuniversity.projam.ui.TeamChatListUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeStudentRepository: FakeStudentRepository
    private lateinit var fakeChatRepository: FakeChatRepository
    private lateinit var viewModel: ChatViewModel

    private val testStudent = UserProfile(
        id = "student_101",
        name = "Dhruv Javiya",
        email = "dhruv@gmail.com",
        avatarUrl = null,
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        fakeAuthRepository = FakeAuthRepository()
        fakeAuthRepository.currentUser = testStudent
        fakeAuthRepository.activeRole = UserRole.STUDENT
        fakeAuthRepository.isConfirmed = true

        fakeStudentRepository = FakeStudentRepository()
        fakeChatRepository = FakeChatRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): ChatViewModel {
        return ChatViewModel(fakeAuthRepository, fakeStudentRepository, fakeChatRepository).also {
            viewModel = it
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    private fun createSampleTeamDetails(): StudentTeamDetails {
        return StudentTeamDetails(
            team = Team(
                id = "team_100",
                name = "Team Delta",
                leaderId = "student_101"
            ),
            project = Project(
                id = "proj_100",
                teamId = "team_100",
                title = "AI Agriculture Drone",
                description = "Automated crop scanning"
            ),
            members = listOf(
                TeamMember(
                    id = "m1",
                    teamId = "team_100",
                    userId = "student_101",
                    role = "leader",
                    fullName = "Dhruv Javiya"
                )
            ),
            isLeader = true
        )
    }

    // 1. Initial load when student has no team -> emits NoTeam
    @Test
    fun test1_initialLoad_noTeam_emitsNoTeam() = runTest(testDispatcher) {
        fakeStudentRepository.teamDetailsResult = Result.success(null)

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.chatListState.value
        assertTrue("Expected NoTeam state but was $state", state is TeamChatListUiState.NoTeam)
    }

    // 2. Initial load when student has team -> loads conversation
    @Test
    fun test2_initialLoad_hasTeam_emitsSuccessWithConversation() = runTest(testDispatcher) {
        fakeStudentRepository.teamDetailsResult = Result.success(createSampleTeamDetails())
        fakeChatRepository.conversationResult = Result.success(
            TeamConversation(
                id = "conv_100",
                teamId = "team_100",
                teamName = "Team Delta",
                memberCount = 3,
                lastMessageText = "Hello team!",
                lastMessageSenderName = "Dhruv",
                lastMessageAt = "2026-11-16T10:00:00Z",
                unreadCount = 2
            )
        )

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.chatListState.value
        assertTrue("Expected Success state but was $state", state is TeamChatListUiState.Success)
        val conv = (state as TeamChatListUiState.Success).conversation
        assertEquals("Team Delta", conv.teamName)
        assertEquals("Hello team!", conv.lastMessageText)
        assertEquals(2, conv.unreadCount)
    }

    // 3. Initial load error -> emits Error state
    @Test
    fun test3_initialLoad_networkError_emitsErrorState() = runTest(testDispatcher) {
        fakeStudentRepository.teamDetailsResult = Result.failure(Exception("Network timeout"))

        val vm = createViewModel()
        advanceUntilIdle()

        val state = vm.chatListState.value
        assertTrue("Expected Error state but was $state", state is TeamChatListUiState.Error)
        assertEquals("Network timeout", (state as TeamChatListUiState.Error).message)
    }

    // 4. Load conversation -> emits Success with messages and marks read
    @Test
    fun test4_loadConversation_success() = runTest(testDispatcher) {
        val conv = TeamConversation(
            id = "conv_100",
            teamId = "team_100",
            teamName = "Team Delta",
            memberCount = 2
        )
        fakeChatRepository.conversationResult = Result.success(conv)

        val msg1 = ChatMessage(
            id = "msg_1",
            conversationId = "conv_100",
            teamId = "team_100",
            senderId = "student_202",
            senderName = "Priya",
            messageText = "Hi Dhruv",
            createdAt = "2026-11-16T09:30:00Z",
            isMine = false
        )
        fakeChatRepository.messagesResult = Result.success(listOf(msg1))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        val state = vm.conversationState.value
        assertTrue(state is ConversationUiState.Success)
        val success = state as ConversationUiState.Success
        assertEquals("Team Delta", success.conversation.teamName)
        assertEquals(1, success.messages.size)
        assertEquals("Hi Dhruv", success.messages[0].messageText)
        assertTrue(fakeChatRepository.markReadCalled)
    }

    // 5. Send message -> updates messages list with new message
    @Test
    fun test5_sendMessage_success() = runTest(testDispatcher) {
        val conv = TeamConversation(id = "conv_100", teamId = "team_100", teamName = "Team Delta")
        fakeChatRepository.conversationResult = Result.success(conv)
        fakeChatRepository.messagesResult = Result.success(emptyList())

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        val sentMsg = ChatMessage(
            id = "msg_2",
            conversationId = "conv_100",
            teamId = "team_100",
            senderId = "student_101",
            senderName = "Dhruv Javiya",
            messageText = "Sounds good to me!",
            createdAt = "2026-11-16T10:05:00Z",
            isMine = true
        )
        fakeChatRepository.sendMessageResult = Result.success(sentMsg)

        vm.sendMessage("team_100", "Sounds good to me!")
        advanceUntilIdle()

        val state = vm.conversationState.value
        assertTrue(state is ConversationUiState.Success)
        val success = state as ConversationUiState.Success
        assertFalse(success.isSending)
        assertNull(success.sendError)
        assertEquals(1, success.messages.size)
        assertEquals("Sounds good to me!", success.messages[0].messageText)
        assertTrue(success.messages[0].isMine)
    }

    // 6. Send message with blank text -> does not send
    @Test
    fun test6_sendMessage_blank_doesNothing() = runTest(testDispatcher) {
        val conv = TeamConversation(id = "conv_100", teamId = "team_100", teamName = "Team Delta")
        fakeChatRepository.conversationResult = Result.success(conv)
        fakeChatRepository.messagesResult = Result.success(emptyList())

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        vm.sendMessage("team_100", "   ")
        advanceUntilIdle()

        assertNull(fakeChatRepository.lastSentMessageText)
    }

    // 7. Send message failure -> records sendError
    @Test
    fun test7_sendMessage_failure() = runTest(testDispatcher) {
        val conv = TeamConversation(id = "conv_100", teamId = "team_100", teamName = "Team Delta")
        fakeChatRepository.conversationResult = Result.success(conv)
        fakeChatRepository.messagesResult = Result.success(emptyList())
        fakeChatRepository.sendMessageResult = Result.failure(Exception("Connection dropped"))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        vm.sendMessage("team_100", "Hello world")
        advanceUntilIdle()

        val state = vm.conversationState.value
        assertTrue(state is ConversationUiState.Success)
        val success = state as ConversationUiState.Success
        assertFalse(success.isSending)
        assertEquals("Connection dropped", success.sendError)
    }

    // 8. Realtime incoming message -> updates messages and deduplicates
    @Test
    fun test8_realtimeMessage_appendsAndDeduplicates() = runTest(testDispatcher) {
        val conv = TeamConversation(id = "conv_100", teamId = "team_100", teamName = "Team Delta")
        fakeChatRepository.conversationResult = Result.success(conv)
        fakeChatRepository.messagesResult = Result.success(emptyList())

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        val incomingMsg = ChatMessage(
            id = "msg_live_1",
            conversationId = "conv_100",
            teamId = "team_100",
            senderId = "student_303",
            senderName = "Rohan",
            messageText = "Live update from teammate!",
            createdAt = "2026-11-16T10:10:00Z"
        )

        fakeChatRepository.realtimeMessagesFlow.emit(incomingMsg)
        advanceUntilIdle()

        var state = vm.conversationState.value as ConversationUiState.Success
        assertEquals(1, state.messages.size)
        assertEquals("Live update from teammate!", state.messages[0].messageText)

        // Duplicate event with same ID
        fakeChatRepository.realtimeMessagesFlow.emit(incomingMsg)
        advanceUntilIdle()

        state = vm.conversationState.value as ConversationUiState.Success
        assertEquals("Should deduplicate by message id", 1, state.messages.size)
    }

    // 9. Delete own message -> marks message as deleted
    @Test
    fun test9_deleteMessage_success() = runTest(testDispatcher) {
        val conv = TeamConversation(id = "conv_100", teamId = "team_100", teamName = "Team Delta")
        fakeChatRepository.conversationResult = Result.success(conv)

        val msg1 = ChatMessage(
            id = "msg_my_1",
            conversationId = "conv_100",
            teamId = "team_100",
            senderId = "student_101",
            senderName = "Dhruv",
            messageText = "Delete this soon",
            createdAt = "2026-11-16T10:00:00Z",
            isMine = true
        )
        fakeChatRepository.messagesResult = Result.success(listOf(msg1))
        fakeChatRepository.deleteMessageResult = Result.success(Unit)

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        vm.deleteMessage("msg_my_1", "team_100")
        advanceUntilIdle()

        val deleteState = vm.deleteMessageState.value
        assertTrue(deleteState is DeleteMessageUiState.Success)

        val convState = vm.conversationState.value as ConversationUiState.Success
        assertTrue(convState.messages[0].isDeleted)
        assertEquals("This message was deleted", convState.messages[0].messageText)
    }

    // 10. Delete message failure -> emits Error state
    @Test
    fun test10_deleteMessage_failure() = runTest(testDispatcher) {
        val conv = TeamConversation(id = "conv_100", teamId = "team_100", teamName = "Team Delta")
        fakeChatRepository.conversationResult = Result.success(conv)
        fakeChatRepository.messagesResult = Result.success(emptyList())
        fakeChatRepository.deleteMessageResult = Result.failure(Exception("Cannot delete message."))

        val vm = createViewModel()
        advanceUntilIdle()

        vm.loadConversation("team_100")
        advanceUntilIdle()

        vm.deleteMessage("msg_my_1", "team_100")
        advanceUntilIdle()

        val deleteState = vm.deleteMessageState.value
        assertTrue(deleteState is DeleteMessageUiState.Error)
        assertEquals("Cannot delete message.", (deleteState as DeleteMessageUiState.Error).message)
    }
}

class FakeChatRepository : ChatRepository {
    var conversationResult: Result<TeamConversation> = Result.failure(Exception("No conversation"))
    var messagesResult: Result<List<ChatMessage>> = Result.success(emptyList())
    var sendMessageResult: Result<ChatMessage>? = null
    var deleteMessageResult: Result<Unit> = Result.success(Unit)
    var markMessagesAsReadResult: Result<Unit> = Result.success(Unit)

    var markReadCalled = false
    var lastSentMessageText: String? = null

    val realtimeMessagesFlow = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 16)
    val realtimeUpdatesFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)

    override suspend fun getTeamConversation(teamId: String): Result<TeamConversation> {
        return conversationResult
    }

    override suspend fun getMessages(
        teamId: String,
        limit: Int,
        before: String?
    ): Result<List<ChatMessage>> {
        return messagesResult
    }

    override suspend fun sendMessage(
        teamId: String,
        messageText: String
    ): Result<ChatMessage> {
        lastSentMessageText = messageText
        return sendMessageResult ?: Result.success(
            ChatMessage(
                id = "msg_${System.currentTimeMillis()}",
                conversationId = "conv_$teamId",
                teamId = teamId,
                senderId = "student_101",
                senderName = "Dhruv",
                messageText = messageText,
                createdAt = "2026-11-16T10:00:00Z",
                isMine = true
            )
        )
    }

    override suspend fun deleteMessage(messageId: String, teamId: String): Result<Unit> {
        return deleteMessageResult
    }

    override suspend fun markMessagesAsRead(teamId: String): Result<Unit> {
        markReadCalled = true
        return markMessagesAsReadResult
    }

    override fun observeConversationMessages(teamId: String): Flow<ChatMessage> {
        return realtimeMessagesFlow.asSharedFlow()
    }

    override fun observeConversationUpdates(): Flow<String> {
        return realtimeUpdatesFlow.asSharedFlow()
    }
}
