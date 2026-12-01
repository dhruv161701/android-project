package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NotificationItem(
    val id: String,
    @SerialName("user_id")
    val userId: String = "",
    val title: String,
    val message: String,
    val category: String = "system",
    @SerialName("entity_type")
    val entityType: String? = null,
    @SerialName("entity_id")
    val entityId: String? = null,
    @SerialName("sender_id")
    val senderId: String? = null,
    @SerialName("sender_name")
    val senderName: String? = null,
    @SerialName("is_read")
    val isRead: Boolean = false,
    @SerialName("read_at")
    val readAt: String? = null,
    @SerialName("is_archived")
    val isArchived: Boolean = false,
    @SerialName("created_at")
    val createdAt: String = ""
) {
    val categoryEnum: NotificationCategory
        get() = NotificationCategory.fromTechnicalName(category)

    val hasNavigableEntity: Boolean
        get() = !entityType.isNullOrBlank() && !entityId.isNullOrBlank()
}
