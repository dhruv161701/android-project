package com.marwadiuniversity.projam.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object GithubOAuthHelper {

    const val CLIENT_ID = "Ov23liqsl3ENvTNWdpoO"
    const val CLIENT_SECRET = "e1bf0fa0cdef967c0eb6e18e0287c6d3243c96b2"
    const val REDIRECT_URI = "projam://github-callback"

    private val jsonParser = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun launchOAuthAuthorization(context: Context) {
        val authUrl = Uri.parse("https://github.com/login/oauth/authorize")
            .buildUpon()
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("scope", "repo,read:user")
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .build()

        val intent = Intent(Intent.ACTION_VIEW, authUrl).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        context.startActivity(intent)
    }

    suspend fun exchangeCodeForToken(
        code: String,
        prefs: DevRolePreferences
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://github.com/login/oauth/access_token")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Content-Type", "application/json")
                doOutput = true
                connectTimeout = 15000
                readTimeout = 15000
            }

            val requestBody = "{\"client_id\":\"$CLIENT_ID\",\"client_secret\":\"$CLIENT_SECRET\",\"code\":\"$code\",\"redirect_uri\":\"$REDIRECT_URI\"}"
            OutputStreamWriter(connection.outputStream).use { writer ->
                writer.write(requestBody)
                writer.flush()
            }

            val responseCode = connection.responseCode
            val responseText = if (responseCode in 200..299) {
                BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            } else {
                BufferedReader(InputStreamReader(connection.errorStream ?: connection.inputStream)).use { it.readText() }
            }

            val json = jsonParser.parseToJsonElement(responseText).jsonObject
            val token = json["access_token"]?.jsonPrimitive?.content
            if (!token.isNullOrBlank()) {
                prefs.saveGithubAccessToken(token)
                Result.success(token)
            } else {
                val errorDesc = json["error_description"]?.jsonPrimitive?.content
                    ?: json["error"]?.jsonPrimitive?.content
                    ?: "Failed to obtain GitHub access token"
                Result.failure(IllegalStateException(errorDesc))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchUserRepositories(token: String): Result<List<com.marwadiuniversity.projam.model.GithubRepoOption>> = withContext(Dispatchers.IO) {
        try {
            val url = URL("https://api.github.com/user/repos?per_page=100&sort=updated&affiliation=owner,collaborator,organization_member")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("Authorization", "Bearer $token")
                setRequestProperty("User-Agent", "Projam-Android-App")
                connectTimeout = 15000
                readTimeout = 15000
            }

            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("GitHub API returned error code $responseCode"))
            }

            val responseText = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            val array = jsonParser.parseToJsonElement(responseText) as? kotlinx.serialization.json.JsonArray
                ?: return@withContext Result.success(emptyList())

            val repos = array.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val fullName = obj["full_name"]?.jsonPrimitive?.content ?: name
                val ownerObj = obj["owner"]?.jsonObject
                val owner = ownerObj?.get("login")?.jsonPrimitive?.content ?: ""
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content ?: "https://github.com/$fullName"
                val description = obj["description"]?.jsonPrimitive?.content
                val defaultBranch = obj["default_branch"]?.jsonPrimitive?.content ?: "main"
                val isPrivate = obj["private"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false

                com.marwadiuniversity.projam.model.GithubRepoOption(
                    id = id,
                    name = name,
                    fullName = fullName,
                    owner = owner,
                    htmlUrl = htmlUrl,
                    description = description,
                    defaultBranch = defaultBranch,
                    isPrivate = isPrivate
                )
            }
            Result.success(repos)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchRepoActivity(
        token: String?,
        owner: String,
        repo: String,
        repoUrl: String
    ): Result<com.marwadiuniversity.projam.model.GithubActivityData> = withContext(Dispatchers.IO) {
        try {
            val commits = fetchCommits(token, owner, repo, repoUrl)
            val prs = fetchPullRequests(token, owner, repo)
            val branches = fetchBranches(token, owner, repo)
            val nowIso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).format(java.util.Date())

            val activity = com.marwadiuniversity.projam.model.GithubActivityData(
                commits = commits,
                pullRequests = prs,
                branches = branches,
                lastFetchedAt = nowIso
            )
            Result.success(activity)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun fetchCommits(
        token: String?,
        owner: String,
        repo: String,
        repoUrl: String
    ): List<com.marwadiuniversity.projam.model.GithubCommitItem> {
        return try {
            val url = URL("https://api.github.com/repos/$owner/$repo/commits?per_page=15")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Projam-Android-App")
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
                connectTimeout = 10000
                readTimeout = 10000
            }
            if (connection.responseCode !in 200..299) return emptyList()
            val text = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            val array = jsonParser.parseToJsonElement(text) as? kotlinx.serialization.json.JsonArray ?: return emptyList()

            array.mapNotNull { elem ->
                val obj = elem.jsonObject
                val sha = obj["sha"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val commitObj = obj["commit"]?.jsonObject
                val message = commitObj?.get("message")?.jsonPrimitive?.content ?: ""
                val authorObj = commitObj?.get("author")?.jsonObject
                val authorName = authorObj?.get("name")?.jsonPrimitive?.content ?: "Contributor"
                val authorDate = authorObj?.get("date")?.jsonPrimitive?.content ?: ""
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content ?: "$repoUrl/commit/$sha"

                com.marwadiuniversity.projam.model.GithubCommitItem(
                    sha = sha,
                    message = message.lines().firstOrNull() ?: message,
                    authorName = authorName,
                    authorDate = authorDate,
                    url = htmlUrl
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchPullRequests(
        token: String?,
        owner: String,
        repo: String
    ): List<com.marwadiuniversity.projam.model.GithubPullRequestItem> {
        return try {
            val url = URL("https://api.github.com/repos/$owner/$repo/pulls?state=all&per_page=10")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Projam-Android-App")
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
                connectTimeout = 10000
                readTimeout = 10000
            }
            if (connection.responseCode !in 200..299) return emptyList()
            val text = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            val array = jsonParser.parseToJsonElement(text) as? kotlinx.serialization.json.JsonArray ?: return emptyList()

            array.mapNotNull { elem ->
                val obj = elem.jsonObject
                val id = obj["id"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L
                val number = obj["number"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
                val title = obj["title"]?.jsonPrimitive?.content ?: ""
                val rawState = obj["state"]?.jsonPrimitive?.content ?: "open"
                val mergedAt = obj["merged_at"]?.jsonPrimitive?.content
                val state = if (mergedAt != null && mergedAt != "null") "merged" else rawState
                val userObj = obj["user"]?.jsonObject
                val authorName = userObj?.get("login")?.jsonPrimitive?.content ?: "Unknown"
                val htmlUrl = obj["html_url"]?.jsonPrimitive?.content ?: ""
                val createdAt = obj["created_at"]?.jsonPrimitive?.content ?: ""

                com.marwadiuniversity.projam.model.GithubPullRequestItem(
                    number = number,
                    title = title,
                    state = state,
                    authorName = authorName,
                    createdAt = createdAt,
                    mergedAt = mergedAt,
                    url = htmlUrl
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun fetchBranches(
        token: String?,
        owner: String,
        repo: String
    ): List<com.marwadiuniversity.projam.model.GithubBranchItem> {
        return try {
            val url = URL("https://api.github.com/repos/$owner/$repo/branches?per_page=10")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Projam-Android-App")
                token?.let { setRequestProperty("Authorization", "Bearer $it") }
                connectTimeout = 10000
                readTimeout = 10000
            }
            if (connection.responseCode !in 200..299) return emptyList()
            val text = BufferedReader(InputStreamReader(connection.inputStream)).use { it.readText() }
            val array = jsonParser.parseToJsonElement(text) as? kotlinx.serialization.json.JsonArray ?: return emptyList()

            array.mapNotNull { elem ->
                val obj = elem.jsonObject
                val name = obj["name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val commitObj = obj["commit"]?.jsonObject
                val sha = commitObj?.get("sha")?.jsonPrimitive?.content ?: ""

                com.marwadiuniversity.projam.model.GithubBranchItem(
                    name = name,
                    isDefault = name == "main" || name == "master",
                    sha = sha
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
