package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.KanbanRepository
import com.marwadiuniversity.projam.model.KanbanBoardData
import com.marwadiuniversity.projam.model.KanbanTask
import com.marwadiuniversity.projam.model.Project
import com.marwadiuniversity.projam.model.StudentTeamDetails
import com.marwadiuniversity.projam.model.TaskPriority
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.Team
import com.marwadiuniversity.projam.model.TeamMember
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import com.marwadiuniversity.projam.ui.KanbanUiState
import com.marwadiuniversity.projam.ui.KanbanViewModel
import com.marwadiuniversity.projam.ui.TaskActionUiState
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class KanbanViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeAuthRepository: FakeAuthRepository
    private lateinit var fakeStudentRepository: FakeStudentRepository
    private lateinit var fakeKanbanRepository: FakeKanbanRepository
    private lateinit var viewModel: KanbanViewModel

    private val testStudent = UserProfile(
        id = "student_leader",
        name = "Dhruv Javiya",
        email = "dhruv@gmail.com",
        avatarUrl = null,
        role = UserRole.STUDENT,
        isProfileConfirmed = true
    )

    private val testMember = UserProfile(
        id = "student_member",
        name = "Alex Patel",
        email = "alex@gmail.com",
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
        fakeKanbanRepository = FakeKanbanRepository()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): KanbanViewModel {
        return KanbanViewModel(fakeKanbanRepository, fakeStudentRepository, fakeAuthRepository).also {
            viewModel = it
            testDispatcher.scheduler.advanceUntilIdle()
        }
    }

    private fun sampleTeamDetails(): StudentTeamDetails {
        return StudentTeamDetails(
            team = Team(
                id = "team_alpha",
                name = "Alpha Squad",
                leaderId = "student_leader",
                createdAt = "2026-11-16T00:00:00Z",
                updatedAt = "2026-11-16T00:00:00Z"
            ),
            project = Project(
                id = "proj_alpha",
                teamId = "team_alpha",
                title = "AI Vision System",
                description = "Campus safety monitoring",
                status = "proposed"
            ),
            members = listOf(
                TeamMember(
                    id = "tm_1",
                    teamId = "team_alpha",
                    userId = "student_leader",
                    role = "leader",
                    fullName = "Dhruv Javiya",
                    email = "dhruv@gmail.com",
                    avatarUrl = null,
                    isActive = true,
                    createdAt = "2026-11-16T00:00:00Z"
                ),
                TeamMember(
                    id = "tm_2",
                    teamId = "team_alpha",
                    userId = "student_member",
                    role = "member",
                    fullName = "Alex Patel",
                    email = "alex@gmail.com",
                    avatarUrl = null,
                    isActive = true,
                    createdAt = "2026-11-16T00:00:00Z"
                )
            ),
            isLeader = true,
            invitations = emptyList()
        )
    }

    @Test
    fun testLoadBoard_whenNoTeam_emitsNoTeamState() = runTest {
        fakeStudentRepository.teamDetailsResult = Result.success(null)
        val vm = createViewModel()

        assertTrue(vm.uiState.value is KanbanUiState.NoTeam)
    }

    @Test
    fun testLoadBoard_whenHasTeam_emitsSuccessWithBoard() = runTest {
        val teamDetails = sampleTeamDetails()
        fakeStudentRepository.teamDetailsResult = Result.success(teamDetails)
        fakeKanbanRepository.setBoardData(
            KanbanBoardData(
                boardId = "board_1",
                teamId = "team_alpha",
                boardTitle = "Alpha Squad Kanban Board",
                tasks = listOf(
                    KanbanTask(
                        id = "task_1",
                        boardId = "board_1",
                        teamId = "team_alpha",
                        title = "Implement Database RLS",
                        status = "todo",
                        priority = "high",
                        assignedTo = "student_member",
                        assigneeName = "Alex Patel"
                    )
                )
            )
        )

        val vm = createViewModel()
        val state = vm.uiState.value
        assertTrue(state is KanbanUiState.Success)
        val success = state as KanbanUiState.Success
        assertEquals(1, success.board.tasks.size)
        assertEquals("Implement Database RLS", success.board.tasks[0].title)
        assertEquals(1, success.board.todoTasks.size)
        assertEquals(0, success.board.inProgressTasks.size)
    }

    @Test
    fun testCreateTask_emptyTitle_failsWithError() = runTest {
        fakeStudentRepository.teamDetailsResult = Result.success(sampleTeamDetails())
        val vm = createViewModel()

        vm.createTask(
            title = "   ",
            description = null,
            assignedTo = null,
            priority = TaskPriority.MEDIUM,
            dueDate = null,
            status = TaskStatus.TODO
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.actionState.value is TaskActionUiState.Error)
        assertEquals("Task title cannot be empty.", (vm.actionState.value as TaskActionUiState.Error).message)
    }

    @Test
    fun testCreateTask_validData_succeedsAndAddsToBoard() = runTest {
        fakeStudentRepository.teamDetailsResult = Result.success(sampleTeamDetails())
        val vm = createViewModel()

        vm.createTask(
            title = "Wire Supabase Realtime",
            description = "Listen to postgres changes",
            assignedTo = "student_member",
            priority = TaskPriority.URGENT,
            dueDate = "2026-11-20T23:59:59Z",
            status = TaskStatus.TODO
        )
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.actionState.value is TaskActionUiState.Success)
        val state = vm.uiState.value as KanbanUiState.Success
        assertEquals(1, state.board.tasks.size)
        assertEquals("Wire Supabase Realtime", state.board.tasks[0].title)
        assertEquals(TaskPriority.URGENT, state.board.tasks[0].taskPriority)
    }

    @Test
    fun testUpdateTaskStatus_movesFromTodoToInProgressToCompleted() = runTest {
        fakeStudentRepository.teamDetailsResult = Result.success(sampleTeamDetails())
        fakeKanbanRepository.setBoardData(
            KanbanBoardData(
                boardId = "board_1",
                teamId = "team_alpha",
                boardTitle = "Alpha Board",
                tasks = listOf(
                    KanbanTask(
                        id = "t_100",
                        boardId = "board_1",
                        teamId = "team_alpha",
                        title = "Write Unit Tests",
                        status = "todo"
                    )
                )
            )
        )

        val vm = createViewModel()

        // Move to IN_PROGRESS
        vm.updateTaskStatus("t_100", TaskStatus.IN_PROGRESS)
        testDispatcher.scheduler.advanceUntilIdle()

        var state = vm.uiState.value as KanbanUiState.Success
        assertEquals(1, state.board.inProgressTasks.size)
        assertEquals(0, state.board.todoTasks.size)

        // Move to COMPLETED
        vm.updateTaskStatus("t_100", TaskStatus.COMPLETED)
        testDispatcher.scheduler.advanceUntilIdle()

        state = vm.uiState.value as KanbanUiState.Success
        assertEquals(1, state.board.completedTasks.size)
        assertEquals(0, state.board.inProgressTasks.size)
    }

    @Test
    fun testDeleteTask_removesTaskFromBoard() = runTest {
        fakeStudentRepository.teamDetailsResult = Result.success(sampleTeamDetails())
        fakeKanbanRepository.setBoardData(
            KanbanBoardData(
                boardId = "board_1",
                teamId = "team_alpha",
                boardTitle = "Alpha Board",
                tasks = listOf(
                    KanbanTask(
                        id = "t_delete_me",
                        boardId = "board_1",
                        teamId = "team_alpha",
                        title = "Temporary Task",
                        status = "todo"
                    )
                )
            )
        )

        val vm = createViewModel()
        assertEquals(1, (vm.uiState.value as KanbanUiState.Success).board.tasks.size)

        vm.deleteTask("t_delete_me")
        testDispatcher.scheduler.advanceUntilIdle()

        assertTrue(vm.actionState.value is TaskActionUiState.Success)
        val state = vm.uiState.value as KanbanUiState.Success
        assertEquals(0, state.board.tasks.size)
    }

    @Test
    fun testRealtimeTaskUpdate_reflectsOnBoard() = runTest {
        fakeStudentRepository.teamDetailsResult = Result.success(sampleTeamDetails())
        fakeKanbanRepository.setBoardData(
            KanbanBoardData(
                boardId = "board_1",
                teamId = "team_alpha",
                boardTitle = "Alpha Board",
                tasks = listOf(
                    KanbanTask(
                        id = "t_remote",
                        boardId = "board_1",
                        teamId = "team_alpha",
                        title = "Initial Title",
                        status = "todo"
                    )
                )
            )
        )

        val vm = createViewModel()

        // Remote peer updates title and status
        val updatedRemoteTask = KanbanTask(
            id = "t_remote",
            boardId = "board_1",
            teamId = "team_alpha",
            title = "Updated Remotely by Teammate",
            status = "in_progress"
        )
        fakeKanbanRepository.emitTaskChange(updatedRemoteTask)
        testDispatcher.scheduler.advanceUntilIdle()

        val state = vm.uiState.value as KanbanUiState.Success
        assertEquals("Updated Remotely by Teammate", state.board.tasks[0].title)
        assertEquals(TaskStatus.IN_PROGRESS, state.board.tasks[0].taskStatus)
    }
}

class FakeKanbanRepository : KanbanRepository {
    private var boardData = KanbanBoardData(boardId = "fake_board", teamId = "team_alpha")
    private val taskChangesFlow = MutableSharedFlow<KanbanTask>(extraBufferCapacity = 16)
    private val boardUpdatesFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)

    fun setBoardData(data: KanbanBoardData) {
        boardData = data
    }

    fun emitTaskChange(task: KanbanTask) {
        taskChangesFlow.tryEmit(task)
    }

    override suspend fun getKanbanBoard(teamId: String): Result<KanbanBoardData> {
        return Result.success(boardData)
    }

    override suspend fun createKanbanTask(
        teamId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ): Result<KanbanTask> {
        val newTask = KanbanTask(
            id = UUID.randomUUID().toString(),
            boardId = boardData.boardId,
            teamId = teamId,
            title = title,
            description = description,
            status = status.technicalName,
            priority = priority.technicalName,
            assignedTo = assignedTo,
            dueDate = dueDate,
            createdAt = "2026-11-16T00:00:00Z"
        )
        val updatedList = boardData.tasks.toMutableList().also { it.add(0, newTask) }
        boardData = boardData.copy(tasks = updatedList)
        return Result.success(newTask)
    }

    override suspend fun updateKanbanTask(
        taskId: String,
        teamId: String,
        title: String,
        description: String?,
        assignedTo: String?,
        priority: TaskPriority,
        dueDate: String?,
        status: TaskStatus
    ): Result<KanbanTask> {
        val current = boardData.tasks.firstOrNull { it.id == taskId }
            ?: return Result.failure(NoSuchElementException("Task not found"))
        val updated = current.copy(
            title = title,
            description = description,
            assignedTo = assignedTo,
            priority = priority.technicalName,
            dueDate = dueDate,
            status = status.technicalName
        )
        val updatedList = boardData.tasks.map { if (it.id == taskId) updated else it }
        boardData = boardData.copy(tasks = updatedList)
        return Result.success(updated)
    }

    override suspend fun updateTaskStatus(
        taskId: String,
        teamId: String,
        newStatus: TaskStatus
    ): Result<KanbanTask> {
        val current = boardData.tasks.firstOrNull { it.id == taskId }
            ?: return Result.failure(NoSuchElementException("Task not found"))
        val updated = current.copy(status = newStatus.technicalName)
        val updatedList = boardData.tasks.map { if (it.id == taskId) updated else it }
        boardData = boardData.copy(tasks = updatedList)
        return Result.success(updated)
    }

    override suspend fun deleteTask(taskId: String, teamId: String): Result<Unit> {
        val updatedList = boardData.tasks.filterNot { it.id == taskId }
        boardData = boardData.copy(tasks = updatedList)
        return Result.success(Unit)
    }

    override fun observeTaskChanges(teamId: String): Flow<KanbanTask> = taskChangesFlow.asSharedFlow()

    override fun observeBoardUpdates(): Flow<String> = boardUpdatesFlow.asSharedFlow()
}
