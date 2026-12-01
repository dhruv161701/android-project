package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.AnnouncementItem
import com.marwadiuniversity.projam.model.NotificationItem

data class NotificationCenterUiState(
    val isLoading: Boolean = false,
    val selectedTab: NotificationTab = NotificationTab.NOTIFICATIONS,
    val selectedFilter: String = "all", // "all", "unread", "read"
    val selectedCategory: String = "all",
    val notifications: List<NotificationItem> = emptyList(),
    val announcements: List<AnnouncementItem> = emptyList(),
    val unreadCount: Int = 0,
    val selectedNotificationDetail: NotificationItem? = null,
    val selectedAnnouncementDetail: AnnouncementItem? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)

enum class NotificationTab {
    NOTIFICATIONS,
    ANNOUNCEMENTS
}
