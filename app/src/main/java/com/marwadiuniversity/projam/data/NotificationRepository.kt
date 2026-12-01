package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.AnnouncementItem
import com.marwadiuniversity.projam.model.NotificationItem
import com.marwadiuniversity.projam.model.NotificationPreferences
import kotlinx.coroutines.flow.Flow

interface NotificationRepository {
    fun observeNotifications(userId: String): Flow<List<NotificationItem>>
    fun observeUnreadCount(userId: String): Flow<Int>
    suspend fun getNotifications(category: String? = null, filter: String = "all"): Result<List<NotificationItem>>
    suspend fun getUnreadCount(): Result<Int>
    suspend fun markAsRead(notificationId: String): Result<Unit>
    suspend fun markAllAsRead(): Result<Unit>
    suspend fun archiveNotification(notificationId: String): Result<Unit>
    suspend fun getPreferences(): Result<NotificationPreferences>
    suspend fun updatePreferences(preferences: NotificationPreferences): Result<Unit>
    suspend fun getAnnouncementsFeed(category: String? = null): Result<List<AnnouncementItem>>
    suspend fun markAnnouncementAsRead(announcementId: String): Result<Unit>
    suspend fun getHodAnnouncements(status: String? = null, query: String? = null): Result<List<AnnouncementItem>>
    suspend fun upsertAnnouncement(
        id: String?,
        title: String,
        message: String,
        category: String,
        targetAudience: String,
        departmentId: String? = null,
        academicPeriodId: String? = null,
        expiresAt: String? = null,
        attachmentUrl: String? = null,
        attachmentName: String? = null
    ): Result<AnnouncementItem>
    suspend fun publishAnnouncement(announcementId: String): Result<Unit>
    suspend fun archiveAnnouncement(announcementId: String): Result<Unit>
}
