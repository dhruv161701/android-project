package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GithubActivityData(
    @SerialName("commits")
    val commits: List<GithubCommitItem> = emptyList(),
    @SerialName("pull_requests")
    val pullRequests: List<GithubPullRequestItem> = emptyList(),
    @SerialName("branches")
    val branches: List<GithubBranchItem> = emptyList(),
    @SerialName("last_fetched_at")
    val lastFetchedAt: String = ""
)
