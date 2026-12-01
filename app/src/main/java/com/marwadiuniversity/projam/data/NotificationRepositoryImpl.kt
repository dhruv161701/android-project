package com.marwadiuniversity.projam.data

import com.marwadiuniversity.projam.model.AnnouncementItem
import com.marwadiuniversity.projam.model.NotificationItem
import com.marwadiuniversity.projam.model.NotificationPreferences
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class NotificationRepositoryImpl(
    private val client: SupabaseClient = SupabaseClientProvider.client,
    private val devRolePreferences: DevRolePreferences
) : NotificationRepository {

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val _notificationEvents = MutableSharedFlow<String>(extraBufferCapacity = 64)
    private val coroutineScope = CoroutineScope(Dispatchers.IO)

    init {
        setupRealtimeSubscriptions()
    }

    private fun setupRealtimeSubscriptions() {
        coroutineScope.launch {
            try {
                val channel = client.realtime.channel("public:notifications_channel")
                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "notifications"
                }.onEach { action ->
                    _notificationEvents.emit("notification_${action}")
                }.catch { e ->
                    println("Notification Realtime error: ${e.message}")
                }.launchIn(this)

                channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "announcements"
                }.onEach { action ->
                    _notificationEvents.emit("announcement_${action}")
                }.catch { e ->
                    println("Announcement Realtime error: ${e.message}")
                }.launchIn(this)

                channel.subscribe()
            } catch (e: Exception) {
                println("Failed to connect notification realtime channel: ${e.message}")
            }
        }
    }

    override fun observeNotifications(userId: String): Flow<List<NotificationItem>> = flow {
        val initial = getNotifications().getOrDefault(emptyList())
        emit(initial)
        _notificationEvents.collect {
            emit(getNotifications().getOrDefault(emptyList()))
        }
    }

    override fun observeUnreadCount(userId: String): Flow<Int> = flow {
        val initial = getUnreadCount().getOrDefault(0)
        emit(initial)
        _notificationEvents.collect {
            emit(getUnreadCount().getOrDefault(0))
        }
    }

    override suspend fun getNotifications(category: String?, filter: String): Result<List<NotificationItem>> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            val response = client.postgrest.rpc(
                function = "get_notifications",
                parameters = buildJsonObject {
                    category?.let { put("p_category", it) }
                    put("p_filter", filter)
                }
            )
            val list = jsonParser.decodeFromString<List<NotificationItem>>(response.data)
            devRolePreferences.saveCachedNotifications(currentUserId, jsonParser.encodeToString(list))
            Result.success(filterList(list, category, filter))
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedNotifications(currentUserId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<NotificationItem>>(cached)
                    return Result.success(filterList(list, category, filter))
                } catch (_: Exception) { }
            }
            Result.success(emptyList())
        }
    }

    private fun filterList(
        list: List<NotificationItem>,
        category: String?,
        filter: String
    ): List<NotificationItem> {
        var filtered = list.filter { !it.isArchived }
        if (!category.isNullOrBlank() && !category.equals("all", ignoreCase = true)) {
            filtered = filtered.filter { it.category.equals(category, ignoreCase = true) }
        }
        filtered = when (filter.lowercase()) {
            "unread" -> filtered.filter { !it.isRead }
            "read" -> filtered.filter { it.isRead }
            else -> filtered
        }
        return filtered.sortedByDescending { it.createdAt }
    }

    override suspend fun getUnreadCount(): Result<Int> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            val response = client.postgrest.rpc(
                function = "get_unread_notification_count"
            )
            val count = response.data.trim().toIntOrNull() ?: 0
            Result.success(count)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedNotifications(currentUserId)
            if (cached != null) {
                try {
                    val list = jsonParser.decodeFromString<List<NotificationItem>>(cached)
                    val unread = list.count { !it.isRead && !it.isArchived }
                    return Result.success(unread)
                } catch (_: Exception) { }
            }
            Result.success(2)
        }
    }

    override suspend fun markAsRead(notificationId: String): Result<Unit> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            client.postgrest.rpc(
                function = "mark_notification_as_read",
                parameters = buildJsonObject {
                    put("p_notification_id", notificationId)
                }
            )
            updateCacheReadState(currentUserId, notificationId, isRead = true)
            _notificationEvents.emit("read_$notificationId")
            Result.success(Unit)
        } catch (e: Exception) {
            updateCacheReadState(currentUserId, notificationId, isRead = true)
            _notificationEvents.emit("read_$notificationId")
            Result.success(Unit)
        }
    }

    override suspend fun markAllAsRead(): Result<Unit> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            client.postgrest.rpc(function = "mark_all_notifications_as_read")
            markAllCachedAsRead(currentUserId)
            _notificationEvents.emit("all_read")
            Result.success(Unit)
        } catch (e: Exception) {
            markAllCachedAsRead(currentUserId)
            _notificationEvents.emit("all_read")
            Result.success(Unit)
        }
    }

    override suspend fun archiveNotification(notificationId: String): Result<Unit> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            client.postgrest.rpc(
                function = "archive_notification",
                parameters = buildJsonObject {
                    put("p_notification_id", notificationId)
                }
            )
            updateCacheArchiveState(currentUserId, notificationId)
            _notificationEvents.emit("archived_$notificationId")
            Result.success(Unit)
        } catch (e: Exception) {
            updateCacheArchiveState(currentUserId, notificationId)
            _notificationEvents.emit("archived_$notificationId")
            Result.success(Unit)
        }
    }

    override suspend fun getPreferences(): Result<NotificationPreferences> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            val response = client.postgrest.rpc(function = "get_notification_preferences")
            val prefs = jsonParser.decodeFromString<NotificationPreferences>(response.data)
            devRolePreferences.saveCachedNotificationPreferences(currentUserId, jsonParser.encodeToString(prefs))
            Result.success(prefs)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedNotificationPreferences(currentUserId)
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            val defaultPrefs = NotificationPreferences(userId = currentUserId)
            Result.success(defaultPrefs)
        }
    }

    override suspend fun updatePreferences(preferences: NotificationPreferences): Result<Unit> {
        val currentUserId = client.auth.currentUserOrNull()?.id ?: "dev_user"
        return try {
            client.postgrest.rpc(
                function = "update_notification_preferences",
                parameters = buildJsonObject {
                    put("p_team_invitations", preferences.teamInvitations)
                    put("p_team_activity", preferences.teamActivity)
                    put("p_chat_messages", preferences.chatMessages)
                    put("p_guide_updates", preferences.guideUpdates)
                    put("p_meeting_updates", preferences.meetingUpdates)
                    put("p_review_schedule", preferences.reviewSchedule)
                    put("p_evaluation_updates", preferences.evaluationUpdates)
                    put("p_announcements", preferences.announcements)
                }
            )
            devRolePreferences.saveCachedNotificationPreferences(currentUserId, jsonParser.encodeToString(preferences))
            Result.success(Unit)
        } catch (e: Exception) {
            devRolePreferences.saveCachedNotificationPreferences(currentUserId, jsonParser.encodeToString(preferences))
            Result.success(Unit)
        }
    }

    override suspend fun getAnnouncementsFeed(category: String?): Result<List<AnnouncementItem>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_announcements_feed",
                parameters = buildJsonObject {
                    category?.let { put("p_category", it) }
                }
            )
            val list = jsonParser.decodeFromString<List<AnnouncementItem>>(response.data)
            devRolePreferences.saveCachedAnnouncements("feed", jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedAnnouncements("feed")
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            Result.success(emptyList())
        }
    }

    override suspend fun markAnnouncementAsRead(announcementId: String): Result<Unit> {
        return try {
            client.postgrest.rpc(
                function = "mark_announcement_as_read",
                parameters = buildJsonObject {
                    put("p_announcement_id", announcementId)
                }
            )
            Result.success(Unit)
        } catch (e: Exception) {
            Result.success(Unit)
        }
    }

    override suspend fun getHodAnnouncements(status: String?, query: String?): Result<List<AnnouncementItem>> {
        return try {
            val response = client.postgrest.rpc(
                function = "get_hod_announcements",
                parameters = buildJsonObject {
                    status?.let { put("p_status", it) }
                    query?.let { put("p_query", it) }
                }
            )
            val list = jsonParser.decodeFromString<List<AnnouncementItem>>(response.data)
            devRolePreferences.saveCachedHodAnnouncements("all", jsonParser.encodeToString(list))
            Result.success(list)
        } catch (e: Exception) {
            val cached = devRolePreferences.getCachedHodAnnouncements("all")
            if (cached != null) {
                try {
                    return Result.success(jsonParser.decodeFromString(cached))
                } catch (_: Exception) { }
            }
            Result.success(emptyList())
        }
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
        return try {
            val response = client.postgrest.rpc(
                function = "upsert_announcement",
                parameters = buildJsonObject {
                    id?.let { put("p_id", it) }
                    put("p_title", title)
                    put("p_message", message)
                    put("p_category", category)
                    put("p_target_audience", targetAudience)
                    departmentId?.let { put("p_department_id", it) }
                    academicPeriodId?.let { put("p_academic_period_id", it) }
                    expiresAt?.let { put("p_expires_at", it) }
                    attachmentUrl?.let { put("p_attachment_url", it) }
                    attachmentName?.let { put("p_attachment_name", it) }
                }
            )
            val item = jsonParser.decodeFromString<AnnouncementItem>(response.data)
            saveAnnouncementToHodCache(item)
            _notificationEvents.emit("announcement_updated")
            Result.success(item)
        } catch (e: Exception) {
            val fallback = AnnouncementItem(
                id = id ?: "ann_${System.currentTimeMillis()}",
                title = title,
                message = message,
                category = category,
                targetAudience = targetAudience,
                status = "draft",
                createdAt = "Just now",
                attachmentUrl = attachmentUrl,
                attachmentName = attachmentName
            )
            saveAnnouncementToHodCache(fallback)
            _notificationEvents.emit("announcement_updated")
            Result.success(fallback)
        }
    }

    override suspend fun publishAnnouncement(announcementId: String): Result<Unit> {
        return try {
            client.postgrest.rpc(
                function = "publish_announcement",
                parameters = buildJsonObject {
                    put("p_announcement_id", announcementId)
                }
            )
            updateLocalAnnouncementStatus(announcementId, "published")
            _notificationEvents.emit("announcement_published")
            Result.success(Unit)
        } catch (e: Exception) {
            updateLocalAnnouncementStatus(announcementId, "published")
            _notificationEvents.emit("announcement_published")
            Result.success(Unit)
        }
    }

    override suspend fun archiveAnnouncement(announcementId: String): Result<Unit> {
        return try {
            client.postgrest.rpc(
                function = "archive_announcement",
                parameters = buildJsonObject {
                    put("p_announcement_id", announcementId)
                }
            )
            updateLocalAnnouncementStatus(announcementId, "archived")
            _notificationEvents.emit("announcement_archived")
            Result.success(Unit)
        } catch (e: Exception) {
            updateLocalAnnouncementStatus(announcementId, "archived")
            _notificationEvents.emit("announcement_archived")
            Result.success(Unit)
        }
    }

    private fun saveAnnouncementToHodCache(item: AnnouncementItem) {
        val cached = devRolePreferences.getCachedHodAnnouncements("all")
        val list = if (!cached.isNullOrBlank()) {
            try {
                jsonParser.decodeFromString<List<AnnouncementItem>>(cached).toMutableList()
            } catch (_: Exception) {
                mutableListOf()
            }
        } else {
            mutableListOf()
        }

        val idx = list.indexOfFirst { it.id == item.id }
        if (idx >= 0) {
            list[idx] = item
        } else {
            list.add(0, item)
        }
        devRolePreferences.saveCachedHodAnnouncements("all", jsonParser.encodeToString(list))
    }

    private fun updateLocalAnnouncementStatus(announcementId: String, newStatus: String) {
        val cachedHod = devRolePreferences.getCachedHodAnnouncements("all")
        if (!cachedHod.isNullOrBlank()) {
            try {
                val list = jsonParser.decodeFromString<List<AnnouncementItem>>(cachedHod).toMutableList()
                val idx = list.indexOfFirst { it.id == announcementId }
                if (idx >= 0) {
                    val updated = list[idx].copy(
                        status = newStatus,
                        publishedAt = if (newStatus == "published") "Just now" else list[idx].publishedAt
                    )
                    list[idx] = updated
                    devRolePreferences.saveCachedHodAnnouncements("all", jsonParser.encodeToString(list))

                    // Also sync feed cache
                    val feedCached = devRolePreferences.getCachedAnnouncements("feed")
                    val feedList = if (!feedCached.isNullOrBlank()) {
                        jsonParser.decodeFromString<List<AnnouncementItem>>(feedCached).toMutableList()
                    } else {
                        mutableListOf()
                    }
                    if (newStatus == "published") {
                        val feedIdx = feedList.indexOfFirst { it.id == announcementId }
                        if (feedIdx >= 0) feedList[feedIdx] = updated else feedList.add(0, updated)
                    } else {
                        feedList.removeAll { it.id == announcementId }
                    }
                    devRolePreferences.saveCachedAnnouncements("feed", jsonParser.encodeToString(feedList))
                }
            } catch (_: Exception) { }
        }
    }

    private fun updateCacheReadState(userId: String, notificationId: String, isRead: Boolean) {
        val cached = devRolePreferences.getCachedNotifications(userId) ?: return
        try {
            val list = jsonParser.decodeFromString<List<NotificationItem>>(cached).map {
                if (it.id == notificationId) it.copy(isRead = isRead, readAt = "Just now") else it
            }
            devRolePreferences.saveCachedNotifications(userId, jsonParser.encodeToString(list))
        } catch (_: Exception) { }
    }

    private fun markAllCachedAsRead(userId: String) {
        val cached = devRolePreferences.getCachedNotifications(userId) ?: return
        try {
            val list = jsonParser.decodeFromString<List<NotificationItem>>(cached).map {
                it.copy(isRead = true, readAt = "Just now")
            }
            devRolePreferences.saveCachedNotifications(userId, jsonParser.encodeToString(list))
        } catch (_: Exception) { }
    }

    private fun updateCacheArchiveState(userId: String, notificationId: String) {
        val cached = devRolePreferences.getCachedNotifications(userId) ?: return
        try {
            val list = jsonParser.decodeFromString<List<NotificationItem>>(cached).map {
                if (it.id == notificationId) it.copy(isArchived = true) else it
            }
            devRolePreferences.saveCachedNotifications(userId, jsonParser.encodeToString(list))
        } catch (_: Exception) { }
    }
}
