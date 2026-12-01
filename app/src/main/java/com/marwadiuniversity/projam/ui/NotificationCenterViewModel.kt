package com.marwadiuniversity.projam.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.marwadiuniversity.projam.data.DevRolePreferences
import com.marwadiuniversity.projam.data.NotificationRepository
import com.marwadiuniversity.projam.data.NotificationRepositoryImpl
import com.marwadiuniversity.projam.model.AnnouncementItem
import com.marwadiuniversity.projam.model.NotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NotificationCenterViewModel(
    private val repository: NotificationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(NotificationCenterUiState())
    val uiState: StateFlow<NotificationCenterUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    fun loadData(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            }

            val notifResult = repository.getNotifications(
                category = _uiState.value.selectedCategory,
                filter = _uiState.value.selectedFilter
            )
            val unreadResult = repository.getUnreadCount()
            val annResult = repository.getAnnouncementsFeed()

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    notifications = notifResult.getOrDefault(current.notifications),
                    unreadCount = unreadResult.getOrDefault(current.unreadCount),
                    announcements = annResult.getOrDefault(current.announcements),
                    errorMessage = if (notifResult.isFailure && !silent) {
                        notifResult.exceptionOrNull()?.message ?: "Failed to load notifications"
                    } else null
                )
            }
        }
    }

    fun selectTab(tab: NotificationTab) {
        _uiState.update { it.copy(selectedTab = tab) }
        loadData(silent = true)
    }

    fun selectFilter(filter: String) {
        _uiState.update { it.copy(selectedFilter = filter) }
        loadData(silent = true)
    }

    fun selectCategory(category: String) {
        _uiState.update { it.copy(selectedCategory = category) }
        loadData(silent = true)
    }

    fun markNotificationAsRead(notificationId: String) {
        viewModelScope.launch {
            val result = repository.markAsRead(notificationId)
            if (result.isSuccess) {
                _uiState.update { current ->
                    val updated = current.notifications.map {
                        if (it.id == notificationId) it.copy(isRead = true) else it
                    }
                    val newUnread = (current.unreadCount - 1).coerceAtLeast(0)
                    current.copy(
                        notifications = updated,
                        unreadCount = newUnread
                    )
                }
            }
        }
    }

    fun markAllAsRead() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            val result = repository.markAllAsRead()
            if (result.isSuccess) {
                _uiState.update { current ->
                    val updated = current.notifications.map { it.copy(isRead = true) }
                    current.copy(
                        isLoading = false,
                        notifications = updated,
                        unreadCount = 0,
                        actionSuccessMessage = "All notifications marked as read."
                    )
                }
            } else {
                _uiState.update { current ->
                    current.copy(
                        isLoading = false,
                        errorMessage = result.exceptionOrNull()?.message ?: "Failed to mark all as read."
                    )
                }
            }
        }
    }

    fun archiveNotification(notificationId: String) {
        viewModelScope.launch {
            val result = repository.archiveNotification(notificationId)
            if (result.isSuccess) {
                _uiState.update { current ->
                    val updated = current.notifications.filter { it.id != notificationId }
                    current.copy(
                        notifications = updated,
                        actionSuccessMessage = "Notification archived."
                    )
                }
                loadData(silent = true)
            }
        }
    }

    fun showNotificationDetail(item: NotificationItem) {
        markNotificationAsRead(item.id)
        _uiState.update { it.copy(selectedNotificationDetail = item) }
    }

    fun showAnnouncementDetail(item: AnnouncementItem) {
        viewModelScope.launch {
            repository.markAnnouncementAsRead(item.id)
            _uiState.update { current ->
                val updated = current.announcements.map {
                    if (it.id == item.id) it.copy(isRead = true) else it
                }
                current.copy(
                    announcements = updated,
                    selectedAnnouncementDetail = item.copy(isRead = true)
                )
            }
        }
    }

    fun dismissDetails() {
        _uiState.update { it.copy(selectedNotificationDetail = null, selectedAnnouncementDetail = null) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionSuccessMessage = null, errorMessage = null) }
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(NotificationCenterViewModel::class.java)) {
                val prefs = DevRolePreferences.getInstance(context)
                val repo = NotificationRepositoryImpl(devRolePreferences = prefs)
                return NotificationCenterViewModel(repo) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class")
        }
    }
}
