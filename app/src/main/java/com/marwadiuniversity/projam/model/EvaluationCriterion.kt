package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class EvaluationCriterion(
    val id: String = "",
    @SerialName("review_round_id")
    val reviewRoundId: String = "",
    val name: String = "",
    val description: String? = null,
    @SerialName("max_marks")
    val maxMarks: Double = 10.0,
    @SerialName("display_order")
    val displayOrder: Int = 1,
    @SerialName("created_at")
    val createdAt: String? = null,
    @SerialName("updated_at")
    val updatedAt: String? = null
)
