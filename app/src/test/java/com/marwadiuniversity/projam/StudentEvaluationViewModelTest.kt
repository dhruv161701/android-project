package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.EvaluationStatus
import com.marwadiuniversity.projam.ui.StudentEvaluationViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
class StudentEvaluationViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var fakeRepo: FakeEvaluationRepository
    private lateinit var viewModel: StudentEvaluationViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fakeRepo = FakeEvaluationRepository()
        viewModel = StudentEvaluationViewModel(
            repository = fakeRepo,
            devRolePreferences = null,
            scheduleId = "sched_1",
            initialStudentId = "stu_2", // Bob Smith (Draft status in seed)
            currentFacultyId = "fac_reviewer_1"
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun testInitialLoad_loadsInitialStudentAndCriteria() = runTest {
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals("Alpha Developers", state.teamName)
        assertEquals(3, state.students.size)
        assertEquals("stu_2", state.currentStudent?.studentId)
        assertEquals("Bob Smith", state.currentStudent?.studentName)
        assertEquals(3, state.criteriaMarks.size)
        assertEquals(100.0, state.totalMaxMarks, 0.001)
    }

    @Test
    fun testLiveScoreCalculation_updatesDynamically() = runTest {
        advanceUntilIdle()

        // crit_1: max 25, crit_2: max 45, crit_3: max 30
        viewModel.updateMark("crit_1", "20.0")
        viewModel.updateMark("crit_2", "40.0")
        viewModel.updateMark("crit_3", "25.0")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(85.0, state.totalObtainedMarks, 0.001)
        assertEquals(85.0, state.percentage, 0.001)
        assertTrue(state.hasUnsavedChanges)
        assertTrue(state.isReadyToSubmit)
    }

    @Test
    fun testNumericValidation_negativeMarks_setsValidationError() = runTest {
        advanceUntilIdle()

        viewModel.updateMark("crit_1", "-5.0")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val crit1 = state.criteriaMarks.first { it.criterionId == "crit_1" }
        assertNotNull(crit1.validationError)
        assertEquals("Marks cannot be negative", crit1.validationError)
        assertFalse(state.isReadyToSubmit)
    }

    @Test
    fun testNumericValidation_exceedsMaxMarks_setsValidationError() = runTest {
        advanceUntilIdle()

        // crit_1 max is 25.0
        viewModel.updateMark("crit_1", "30.0")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        val crit1 = state.criteriaMarks.first { it.criterionId == "crit_1" }
        assertNotNull(crit1.validationError)
        assertEquals("Cannot exceed max marks (25.0)", crit1.validationError)
        assertFalse(state.isReadyToSubmit)
    }

    @Test
    fun testSaveDraft_savesPartialMarks() = runTest {
        advanceUntilIdle()

        viewModel.updateMark("crit_1", "18.0")
        viewModel.updateComments("Good architecture diagram.")
        viewModel.saveDraft()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.hasUnsavedChanges)
        assertEquals("Draft saved successfully.", state.userSuccessMessage)

        // Verify in repo
        val saved = fakeRepo.evaluations["sched_1_stu_2_reviewer"]
        assertNotNull(saved)
        assertEquals("draft", saved?.status)
        assertEquals(18.0, saved?.totalObtainedMarks ?: 0.0, 0.001)
        assertEquals("Good architecture diagram.", saved?.comments)
    }

    @Test
    fun testSubmitEvaluation_incompleteCriteria_blocksSubmission() = runTest {
        advanceUntilIdle()

        // Only fill 1 of 3 criteria
        viewModel.updateMark("crit_1", "20.0")
        viewModel.submitEvaluation()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertNotNull(state.validationError)
        assertTrue(state.validationError?.contains("All 3 criteria must have valid marks") == true)
        assertFalse(state.isSubmitted)
    }

    @Test
    fun testSubmitEvaluation_completeValidCriteria_locksAndFinalizes() = runTest {
        advanceUntilIdle()

        viewModel.updateMark("crit_1", "22.0")
        viewModel.updateMark("crit_2", "42.0")
        viewModel.updateMark("crit_3", "26.0")
        viewModel.updateComments("Excellent overall defense.")

        viewModel.submitEvaluation()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isSubmitted)
        assertNotNull(state.submittedAt)
        assertFalse(state.hasUnsavedChanges)
        assertEquals("Evaluation successfully submitted! It is now locked.", state.userSuccessMessage)

        val updatedStudent = state.students.first { it.studentId == "stu_2" }
        assertEquals(EvaluationStatus.SUBMITTED, updatedStudent.status)
        assertEquals(90.0, updatedStudent.totalObtainedMarks, 0.001)

        // Verify immutability: attempting to update marks after submission does nothing
        viewModel.updateMark("crit_1", "10.0")
        advanceUntilIdle()
        val stateAfter = viewModel.uiState.value
        assertEquals(90.0, stateAfter.totalObtainedMarks, 0.001)
    }

    @Test
    fun testIndependentStudentEvaluation_switchingPreservesIndependentMarks() = runTest {
        advanceUntilIdle()

        // Current is stu_2 (Bob Smith). Enter marks
        viewModel.updateMark("crit_1", "24.0")
        viewModel.updateMark("crit_2", "40.0")
        viewModel.updateMark("crit_3", "26.0")

        // Switch to Charlie Brown (stu_3 at index 2)
        viewModel.selectStudentByIndex(2)
        advanceUntilIdle()

        val stateCharlie = viewModel.uiState.value
        assertEquals("stu_3", stateCharlie.currentStudent?.studentId)
        assertEquals("Charlie Brown", stateCharlie.currentStudent?.studentName)
        // Charlie Brown's marks should be independent (NOT cloned from Bob)
        assertEquals(0.0, stateCharlie.totalObtainedMarks, 0.001)

        // Enter marks for Charlie Brown
        viewModel.updateMark("crit_1", "15.0")
        viewModel.updateMark("crit_2", "30.0")
        viewModel.updateMark("crit_3", "20.0")
        assertEquals(65.0, viewModel.uiState.value.totalObtainedMarks, 0.001)

        // Switch back to Bob Smith (index 1)
        viewModel.selectStudentByIndex(1)
        advanceUntilIdle()

        val stateBob = viewModel.uiState.value
        assertEquals("stu_2", stateBob.currentStudent?.studentId)
        assertEquals(90.0, stateBob.totalObtainedMarks, 0.001)
    }
}
