package com.marwadiuniversity.projam.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class GithubCommitItem(
    @SerialName("sha")
    val sha: String = "",
    @SerialName("message")
    val message: String = "",
    @SerialName("author_name")
    val authorName: String = "",
    @SerialName("author_date")
    val authorDate: String = "",
    @SerialName("url")
    val url: String = ""
) {
    val shortSha: String
        get() = if (sha.length > 7) sha.substring(0, 7) else sha
}
