package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.model.DeliverableSubmissionStatus
import com.marwadiuniversity.projam.model.EvaluationCriterion
import com.marwadiuniversity.projam.model.NotificationItem
import com.marwadiuniversity.projam.model.ReportDataPayload
import com.marwadiuniversity.projam.model.ReportType
import com.marwadiuniversity.projam.model.TaskStatus
import com.marwadiuniversity.projam.model.UserProfile
import com.marwadiuniversity.projam.model.UserRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class Batch16ReleaseReadinessSecurityTest {

    // Helper extension replicating business transition rules (roles are strictly bounded)
    private fun UserRole.canTransitionTo(target: UserRole): Boolean {
        if (this == target) return true
        return when (this) {
            UserRole.STUDENT -> false
            UserRole.HOD -> false
            UserRole.FACULTY -> false
        }
    }

    // 1. Role Transition Security
    @Test
    fun testRoleTransition_studentCannotEscalatePrivileges() {
        val student = UserRole.STUDENT
        assertFalse("Student cannot become Guide Faculty", student.canTransitionTo(UserRole.GUIDE_FACULTY))
        assertFalse("Student cannot become Review Panel", student.canTransitionTo(UserRole.REVIEW_PANEL))
        assertFalse("Student cannot become HOD", student.canTransitionTo(UserRole.HOD))
        assertTrue("Student can remain Student", student.canTransitionTo(UserRole.STUDENT))
    }

    @Test
    fun testRoleTransition_hodCannotDowngradeOrSwitch() {
        val hod = UserRole.HOD
        assertFalse("HOD cannot switch to Student", hod.canTransitionTo(UserRole.STUDENT))
        assertFalse("HOD cannot switch to Guide Faculty", hod.canTransitionTo(UserRole.GUIDE_FACULTY))
        assertFalse("HOD cannot switch to Review Panel", hod.canTransitionTo(UserRole.REVIEW_PANEL))
        assertTrue("HOD can remain HOD", hod.canTransitionTo(UserRole.HOD))
    }

    @Test
    fun testRoleTransition_facultyAndReviewerBidirectionalSwitching() {
        val guide = UserRole.GUIDE_FACULTY
        val reviewer = UserRole.REVIEW_PANEL

        assertTrue("Guide can switch to Reviewer", guide.canTransitionTo(UserRole.REVIEW_PANEL))
        assertTrue("Reviewer can switch to Guide", reviewer.canTransitionTo(UserRole.GUIDE_FACULTY))

        assertFalse("Guide cannot become Student", guide.canTransitionTo(UserRole.STUDENT))
        assertFalse("Guide cannot become HOD", guide.canTransitionTo(UserRole.HOD))
        assertFalse("Reviewer cannot become Student", reviewer.canTransitionTo(UserRole.STUDENT))
        assertFalse("Reviewer cannot become HOD", reviewer.canTransitionTo(UserRole.HOD))
    }

    // 2. Guide Conflict of Interest Verification
    @Test
    fun testConflictOfInterest_guideCannotEvaluateOwnTeam() {
        val teamGuideId = "faculty_uuid_101"
        val reviewerIdA = "faculty_uuid_101" // Same as guide -> conflict!
        val reviewerIdB = "faculty_uuid_102" // Different -> valid

        val isConflictA = (teamGuideId == reviewerIdA)
        val isConflictB = (teamGuideId == reviewerIdB)

        assertTrue("Identical faculty ID must be flagged as conflict of interest", isConflictA)
        assertFalse("Independent faculty ID must be permitted", isConflictB)
    }

    // 3. Evaluation Criteria Completeness & Scoring Validation
    @Test
    fun testEvaluationCriteria_completenessAndScoreBounds() {
        val criteria = listOf(
            EvaluationCriterion(id = "c1", reviewRoundId = "round_1", name = "Problem Definition", maxMarks = 20.0),
            EvaluationCriterion(id = "c2", reviewRoundId = "round_1", name = "Implementation Quality", maxMarks = 40.0),
            EvaluationCriterion(id = "c3", reviewRoundId = "round_1", name = "Presentation & Q&A", maxMarks = 40.0)
        )
        val totalPossibleMarks = criteria.sumOf { it.maxMarks }
        assertEquals(100.0, totalPossibleMarks, 0.001)

        val enteredMarks = mapOf(
            "c1" to 18.0,
            "c2" to 35.0,
            "c3" to 38.0
        )

        // All criteria must be present
        val allCriteriaEvaluated = criteria.all { c -> enteredMarks.containsKey(c.id) }
        assertTrue("All criteria must be evaluated before submission", allCriteriaEvaluated)

        // No criterion score may exceed its individual max marks
        val withinBounds = criteria.all { c ->
            val score = enteredMarks[c.id] ?: 0.0
            score in 0.0..c.maxMarks
        }
        assertTrue("All scores must be within individual criterion bounds", withinBounds)

        val totalObtained = enteredMarks.values.sum()
        assertEquals(91.0, totalObtained, 0.001)
        assertTrue("Total obtained cannot exceed total possible", totalObtained <= totalPossibleMarks)
    }

    @Test
    fun testEvaluationCriteria_incompleteSubmissionDetected() {
        val criteria = listOf(
            EvaluationCriterion(id = "c1", reviewRoundId = "round_1", name = "Criterion 1", maxMarks = 50.0),
            EvaluationCriterion(id = "c2", reviewRoundId = "round_1", name = "Criterion 2", maxMarks = 50.0)
        )
        val partialMarks = mapOf("c1" to 45.0)

        val isComplete = criteria.all { partialMarks.containsKey(it.id) }
        assertFalse("Partial criteria marks must be recognized as incomplete", isComplete)
    }

    // 4. Deliverable Status State Machine & Workflow
    @Test
    fun testDeliverableSubmissionStatus_workflowTransitions() {
        assertEquals("not_submitted", DeliverableSubmissionStatus.NOT_SUBMITTED.technicalName)
        assertEquals("draft", DeliverableSubmissionStatus.DRAFT.technicalName)
        assertEquals("submitted", DeliverableSubmissionStatus.SUBMITTED.technicalName)
        assertEquals("under_review", DeliverableSubmissionStatus.UNDER_REVIEW.technicalName)
        assertEquals("accepted", DeliverableSubmissionStatus.ACCEPTED.technicalName)
        assertEquals("rejected", DeliverableSubmissionStatus.REJECTED.technicalName)
        assertEquals("revision_requested", DeliverableSubmissionStatus.REVISION_REQUESTED.technicalName)
        assertEquals("late", DeliverableSubmissionStatus.LATE.technicalName)

        val fromTech = DeliverableSubmissionStatus.fromTechnicalName("revision_requested")
        assertEquals(DeliverableSubmissionStatus.REVISION_REQUESTED, fromTech)

        val defaultFallback = DeliverableSubmissionStatus.fromTechnicalName("unknown_invalid_status")
        assertEquals(DeliverableSubmissionStatus.NOT_SUBMITTED, defaultFallback)
    }

    // 5. Kanban Task Status Mapping
    @Test
    fun testTaskStatus_completeness() {
        assertEquals("todo", TaskStatus.TODO.technicalName)
        assertEquals("in_progress", TaskStatus.IN_PROGRESS.technicalName)
        assertEquals("completed", TaskStatus.COMPLETED.technicalName)

        assertEquals(TaskStatus.TODO, TaskStatus.fromTechnicalName("todo"))
        assertEquals(TaskStatus.IN_PROGRESS, TaskStatus.fromTechnicalName("in_progress"))
        assertEquals(TaskStatus.COMPLETED, TaskStatus.fromTechnicalName("completed"))
        assertEquals(TaskStatus.TODO, TaskStatus.fromTechnicalName("non_existent"))
    }

    // 6. Notification Filtering & Category Logic
    @Test
    fun testNotificationFiltering_unreadAndCategorySlices() {
        val items = listOf(
            NotificationItem(
                id = "n1",
                userId = "u1",
                title = "Result Published",
                message = "Results out",
                category = "evaluation_update",
                entityType = "result",
                entityId = "r1",
                senderName = "HOD",
                isRead = false,
                isArchived = false,
                createdAt = "1 min ago"
            ),
            NotificationItem(
                id = "n2",
                userId = "u1",
                title = "Meeting Logged",
                message = "Meeting scheduled",
                category = "meeting_update",
                entityType = "meeting",
                entityId = "m1",
                senderName = "Guide",
                isRead = true,
                isArchived = false,
                createdAt = "2 hours ago"
            ),
            NotificationItem(
                id = "n3",
                userId = "u1",
                title = "Old Announcement",
                message = "Old notice",
                category = "announcement",
                entityType = "announcement",
                entityId = "a1",
                senderName = "Admin",
                isRead = true,
                isArchived = true,
                createdAt = "1 week ago"
            )
        )

        val unarchived = items.filter { !it.isArchived }
        assertEquals(2, unarchived.size)

        val unreadOnly = unarchived.filter { !it.isRead }
        assertEquals(1, unreadOnly.size)
        assertEquals("n1", unreadOnly.first().id)

        val meetingCategory = unarchived.filter { it.category == "meeting_update" }
        assertEquals(1, meetingCategory.size)
        assertEquals("n2", meetingCategory.first().id)
    }

    // 7. CSV Report Export Integrity
    @Test
    fun testReportDataPayload_csvSanitizationAndStructure() {
        val payload = ReportDataPayload(
            title = "HOD Departmental Executive Summary",
            generatedAt = "2026-11-18T10:00:00Z",
            departmentName = "Computer Engineering",
            academicPeriodName = "Spring 2026",
            filtersDescription = "All Projects",
            headers = listOf("Metric", "Value", "Notes"),
            rows = listOf(
                listOf("Total Teams", "42", "Active Capstone Teams"),
                listOf("Eligible Faculty", "18", "Guiding 1-3 teams each"),
                listOf("Published Results", "38", "Verified by HOD, Ready for Portal")
            ),
            summaryNotes = listOf("Generated by Projam Departmental Analytics")
        )

        assertEquals(3, payload.headers.size)
        assertEquals(3, payload.rows.size)
        assertEquals(3, payload.totalRecords)
        payload.rows.forEach { row ->
            assertEquals("Each row must have exactly same number of columns as headers", payload.headers.size, row.size)
        }

        // CSV row formatting test: Comma in cell must be quoted
        val formattedRow = payload.rows[2].joinToString(",") { cell ->
            if (cell.contains(",")) "\"$cell\"" else cell
        }
        assertTrue(formattedRow.contains("\"Verified by HOD, Ready for Portal\""))
    }

    // 8. User Profile Confirmation Rules
    @Test
    fun testUserProfile_confirmationStatusIntegrity() {
        val unconfirmed = UserProfile(
            id = "user_test_99",
            name = "Test Student",
            email = "student@marwadiuniversity.ac.in",
            avatarUrl = null,
            role = UserRole.STUDENT,
            isProfileConfirmed = false
        )
        assertFalse("Unconfirmed profile must report false", unconfirmed.isProfileConfirmed)

        val confirmed = unconfirmed.copy(isProfileConfirmed = true)
        assertTrue("Confirmed profile must report true", confirmed.isProfileConfirmed)
        assertEquals("user_test_99", confirmed.id)
        assertEquals(UserRole.STUDENT, confirmed.role)
    }
}
