package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GithubBranchItem(
    @SerialName("name")
    val name: String = "",
    @SerialName("is_default")
    val isDefault: Boolean = false,
    @SerialName("sha")
    val sha: String = ""
)
