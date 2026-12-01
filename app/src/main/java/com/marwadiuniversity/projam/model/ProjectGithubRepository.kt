package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ProjectGithubRepository(
    @SerialName("id")
    val id: String = "",
    @SerialName("team_id")
    val teamId: String = "",
    @SerialName("project_id")
    val projectId: String? = null,
    @SerialName("repo_name")
    val repoName: String = "",
    @SerialName("repo_owner")
    val repoOwner: String = "",
    @SerialName("repo_full_name")
    val repoFullName: String = "",
    @SerialName("repo_url")
    val repoUrl: String = "",
    @SerialName("description")
    val description: String? = null,
    @SerialName("default_branch")
    val defaultBranch: String = "main",
    @SerialName("is_private")
    val isPrivate: Boolean = false,
    @SerialName("status")
    val status: String = "CONNECTED", // CONNECTED, DISCONNECTED, ERROR
    @SerialName("connected_by")
    val connectedBy: String? = null,
    @SerialName("connected_at")
    val connectedAt: String = "",
    @SerialName("updated_at")
    val updatedAt: String? = null
)
