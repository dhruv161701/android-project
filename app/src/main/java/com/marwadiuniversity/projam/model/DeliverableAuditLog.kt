package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class DeliverableAuditLog(
    @SerialName("id")
    val id: String = "",
    @SerialName("deliverable_id")
    val deliverableId: String = "",
    @SerialName("action")
    val action: String = "",
    @SerialName("changed_by")
    val changedBy: String? = null,
    @SerialName("changer_name")
    val changerName: String? = null,
    @SerialName("details")
    val details: String = "",
    @SerialName("created_at")
    val createdAt: String = ""
)
