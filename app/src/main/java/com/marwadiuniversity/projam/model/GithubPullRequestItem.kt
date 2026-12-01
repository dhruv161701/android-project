package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GithubPullRequestItem(
    @SerialName("number")
    val number: Int = 0,
    @SerialName("title")
    val title: String = "",
    @SerialName("author_name")
    val authorName: String = "",
    @SerialName("state")
    val state: String = "open", // open, closed, merged
    @SerialName("created_at")
    val createdAt: String = "",
    @SerialName("merged_at")
    val mergedAt: String? = null,
    @SerialName("url")
    val url: String = ""
)
