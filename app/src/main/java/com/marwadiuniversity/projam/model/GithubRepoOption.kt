package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GithubRepoOption(
    @SerialName("id")
    val id: Long = 0,
    @SerialName("name")
    val name: String = "",
    @SerialName("full_name")
    val fullName: String = "",
    @SerialName("owner")
    val owner: String = "",
    @SerialName("html_url")
    val htmlUrl: String = "",
    @SerialName("description")
    val description: String? = null,
    @SerialName("default_branch")
    val defaultBranch: String = "main",
    @SerialName("is_private")
    val isPrivate: Boolean = false
)
