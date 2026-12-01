package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AuditLogItem(
    @SerialName("id")
    val id: String = "",
    @SerialName("actor_id")
    val actorId: String = "",
    @SerialName("actor_name")
    val actorName: String = "Administrator",
    @SerialName("actor_role")
    val actorRole: String = "HOD",
    @SerialName("action")
    val action: String = "",
    @SerialName("target_type")
    val targetType: String = "",
    @SerialName("target_id")
    val targetId: String? = null,
    @SerialName("details")
    val details: String = "",
    @SerialName("created_at")
    val createdAt: String = ""
) {
    val actionBadgeText: String
        get() = action.uppercase()

    val targetDisplayLabel: String
        get() = targetType.replace("_", " ").replaceFirstChar { it.uppercase() }
}
