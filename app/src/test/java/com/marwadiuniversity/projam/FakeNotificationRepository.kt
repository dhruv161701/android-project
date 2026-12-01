package com.marwadiuniversity.projam

import com.marwadiuniversity.projam.data.NotificationRepository
import com.marwadiuniversity.projam.model.AnnouncementItem
import com.marwadiuniversity.projam.model.NotificationItem
import com.marwadiuniversity.projam.model.NotificationPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flow

class FakeNotificationRepository : NotificationRepository {

    var shouldFail: Boolean = false
    var failureMessage: String = "Simulated Notification Error"

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 64)

    val notifications = mutableListOf<NotificationItem>()
    val announcements = mutableListOf<AnnouncementItem>()
    var preferences = NotificationPreferences(userId = "test_user")

    init {
        seedDefaults()
    }

    private fun seedDefaults() {
        notifications.clear()
        notifications.addAll(
            listOf(
                NotificationItem(
                    id = "n_1",
                    userId = "test_user",
                    title = "Review Results Published",
                    message = "Official results for Review Round 1 are now available.",
                    category = "evaluation_update",
                    entityType = "result",
                    entityId = "snap_1",
                    senderName = "HOD Office",
                    isRead = false,
                    createdAt = "10m ago"
                ),
                NotificationItem(
                    id = "n_2",
                    userId = "test_user",
                    title = "Guide Request Accepted",
                    message = "Prof. Rajesh Varma accepted your team's guide request.",
                    category = "guide_update",
                    entityType = "team",
                    entityId = "team_1",
                    senderName = "Prof. Rajesh Varma",
                    isRead = false,
                    createdAt = "1h ago"
                ),
                NotificationItem(
                    id = "n_3",
                    userId = "test_user",
                    title = "Meeting Record Logged",
                    message = "Weekly progress meeting on 12 Feb 2026 logged.",
                    category = "meeting_update",
                    entityType = "meeting",
                    entityId = "meet_1",
                    senderName = "Prof. Rajesh Varma",
                    isRead = true,
                    createdAt = "Yesterday"
                )
            )
        )

        announcements.clear()
        announcements.addAll(
            listOf(
                AnnouncementItem(
                    id = "ann_1",
                    title = "Project SRS Submission Deadline",
                    message = "Submit hard copy SRS documents to department office by March 15.",
                    category = "submission",
                    targetAudience = "students",
                    departmentName = "Computer Engineering",
                    status = "published",
                    authorName = "Prof. Ramesh Joshi",
                    publishedAt = "15 Feb 2026",
                    isRead = false
                ),
                AnnouncementItem(
                    id = "ann_2",
                    title = "Review Round 2 Rubrics Released",
                    message = "System implementation and testing will account for 40% of marks.",
                    category = "review",
                    targetAudience = "all",
                    departmentName = "Computer Engineering",
                    status = "draft",
                    authorName = "HOD Office",
                    publishedAt = null,
                    isRead = false
                )
            )
        )
    }

    override fun observeNotifications(userId: String): Flow<List<NotificationItem>> = flow {
        emit(notifications.filter { it.userId == userId && !it.isArchived })
        _events.collect {
            emit(notifications.filter { it.userId == userId && !it.isArchived })
        }
    }

    override fun observeUnreadCount(userId: String): Flow<Int> = flow {
        emit(notifications.count { it.userId == userId && !it.isRead && !it.isArchived })
        _events.collect {
            emit(notifications.count { it.userId == userId && !it.isRead && !it.isArchived })
        }
    }

    override suspend fun getNotifications(category: String?, filter: String): Result<List<NotificationItem>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        var list = notifications.filter { !it.isArchived }
        if (!category.isNullOrBlank() && !category.equals("all", ignoreCase = true)) {
            list = list.filter { it.category.equals(category, ignoreCase = true) }
        }
        list = when (filter.lowercase()) {
            "unread" -> list.filter { !it.isRead }
            "read" -> list.filter { it.isRead }
            else -> list
        }
        return Result.success(list)
    }

    override suspend fun getUnreadCount(): Result<Int> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        return Result.success(notifications.count { !it.isRead && !it.isArchived })
    }

    override suspend fun markAsRead(notificationId: String): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val idx = notifications.indexOfFirst { it.id == notificationId }
        if (idx != -1) {
            notifications[idx] = notifications[idx].copy(isRead = true, readAt = "Just now")
            _events.emit("read")
        }
        return Result.success(Unit)
    }

    override suspend fun markAllAsRead(): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        for (i in notifications.indices) {
            notifications[i] = notifications[i].copy(isRead = true, readAt = "Just now")
        }
        _events.emit("all_read")
        return Result.success(Unit)
    }

    override suspend fun archiveNotification(notificationId: String): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val idx = notifications.indexOfFirst { it.id == notificationId }
        if (idx != -1) {
            notifications[idx] = notifications[idx].copy(isArchived = true)
            _events.emit("archived")
        }
        return Result.success(Unit)
    }

    override suspend fun getPreferences(): Result<NotificationPreferences> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        return Result.success(preferences)
    }

    override suspend fun updatePreferences(preferences: NotificationPreferences): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        this.preferences = preferences
        return Result.success(Unit)
    }

    override suspend fun getAnnouncementsFeed(category: String?): Result<List<AnnouncementItem>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        var list = announcements.filter { it.isPublished }
        if (!category.isNullOrBlank() && !category.equals("all", ignoreCase = true)) {
            list = list.filter { it.category.equals(category, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun markAnnouncementAsRead(announcementId: String): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val idx = announcements.indexOfFirst { it.id == announcementId }
        if (idx != -1) {
            announcements[idx] = announcements[idx].copy(isRead = true)
        }
        return Result.success(Unit)
    }

    override suspend fun getHodAnnouncements(status: String?, query: String?): Result<List<AnnouncementItem>> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        var list = announcements.toList()
        if (!status.isNullOrBlank() && !status.equals("all", ignoreCase = true)) {
            list = list.filter { it.status.equals(status, ignoreCase = true) }
        }
        if (!query.isNullOrBlank()) {
            list = list.filter { it.title.contains(query, ignoreCase = true) || it.message.contains(query, ignoreCase = true) }
        }
        return Result.success(list)
    }

    override suspend fun upsertAnnouncement(
        id: String?,
        title: String,
        message: String,
        category: String,
        targetAudience: String,
        departmentId: String?,
        academicPeriodId: String?,
        expiresAt: String?,
        attachmentUrl: String?,
        attachmentName: String?
    ): Result<AnnouncementItem> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val existingIdx = announcements.indexOfFirst { it.id == id }
        val item = if (existingIdx != -1) {
            announcements[existingIdx].copy(
                title = title,
                message = message,
                category = category,
                targetAudience = targetAudience,
                departmentId = departmentId,
                academicPeriodId = academicPeriodId,
                expiresAt = expiresAt,
                attachmentUrl = attachmentUrl,
                attachmentName = attachmentName
            ).also { announcements[existingIdx] = it }
        } else {
            AnnouncementItem(
                id = id ?: "ann_${System.currentTimeMillis()}",
                title = title,
                message = message,
                category = category,
                targetAudience = targetAudience,
                departmentId = departmentId,
                academicPeriodId = academicPeriodId,
                expiresAt = expiresAt,
                status = "draft",
                createdAt = "Just now",
                attachmentUrl = attachmentUrl,
                attachmentName = attachmentName
            ).also { announcements.add(0, it) }
        }
        _events.emit("ann_updated")
        return Result.success(item)
    }

    override suspend fun publishAnnouncement(announcementId: String): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val idx = announcements.indexOfFirst { it.id == announcementId }
        if (idx != -1) {
            announcements[idx] = announcements[idx].copy(status = "published", publishedAt = "Just now")
            _events.emit("ann_published")
        }
        return Result.success(Unit)
    }

    override suspend fun archiveAnnouncement(announcementId: String): Result<Unit> {
        if (shouldFail) return Result.failure(Exception(failureMessage))
        val idx = announcements.indexOfFirst { it.id == announcementId }
        if (idx != -1) {
            announcements[idx] = announcements[idx].copy(status = "archived")
            _events.emit("ann_archived")
        }
        return Result.success(Unit)
    }
}
