package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ReleaseAssetInfo(
    val name: String,
    val sizeBytes: Long,
    val downloadUrl: String
)

data class GitHubReleaseInfo(
    val repoSlug: String,
    val tagName: String,
    val releaseName: String,
    val body: String,
    val htmlUrl: String,
    val publishedAt: String,
    val isPrerelease: Boolean,
    val assets: List<ReleaseAssetInfo>,
    val recommendedAsset: ReleaseAssetInfo?,
    val hasUpdate: Boolean
)

sealed interface UpdateCheckUiState {
    data object Idle : UpdateCheckUiState
    data object Checking : UpdateCheckUiState
    data class UpToDate(val release: GitHubReleaseInfo, val checkedAtMs: Long) : UpdateCheckUiState
    data class UpdateAvailable(val release: GitHubReleaseInfo, val checkedAtMs: Long) : UpdateCheckUiState
    data class Error(val message: String) : UpdateCheckUiState
}

/**
 * Lightweight, zero-permission GitHub Releases update checker powered by OkHttp.
 * Users open the official GitHub Release URL in the system browser (no REQUEST_INSTALL_PACKAGES).
 */
class GitHubReleaseChecker(
    private val client: OkHttpClient = SharedHttpClientPool.newClient(
        connectTimeoutSec = 10L,
        readTimeoutSec = 15L,
        writeTimeoutSec = 10L
    )
) {
    suspend fun fetchLatestRelease(
        repoInput: String,
        currentVersionName: String,
        supportedAbis: List<String>
    ): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        val slug = normalizeRepoSlug(repoInput)
            ?: return@withContext Result.failure(
                IllegalArgumentException("仓库格式无效，请填写 owner/repo 或完整 GitHub 仓库地址")
            )

        val apiUrl = "https://api.github.com/repos/$slug/releases/latest"
        val request = Request.Builder()
            .url(apiUrl)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .header("User-Agent", "NeonAuraPlay-Android/$currentVersionName")
            .get()
            .build()

        runCatching {
            client.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                when (response.code) {
                    in 200..299 -> parseReleaseJson(
                        repoSlug = slug,
                        json = JSONObject(rawBody),
                        currentVersionName = currentVersionName,
                        supportedAbis = supportedAbis
                    )
                    404 -> throw IllegalStateException("未找到公开的 Release（请确认仓库 $slug 为公开仓库且已发布至少一个正式 Release）")
                    403 -> throw IllegalStateException("GitHub API 请求频率受限（HTTP 403），请稍后再试")
                    else -> throw IllegalStateException("检查更新失败（HTTP ${response.code}）")
                }
            }
        }
    }

    companion object {
        private val SLUG_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")

        /**
         * Normalizes inputs such as:
         * - `owner/repo`
         * - `https://github.com/owner/repo`
         * - `https://github.com/owner/repo/releases/latest`
         * - `git@github.com:owner/repo.git`
         */
        fun normalizeRepoSlug(rawInput: String): String? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null

            var candidate = trimmed
                .removePrefix("https://")
                .removePrefix("http://")
                .removePrefix("github.com/")
                .removePrefix("www.github.com/")
                .removePrefix("git@github.com:")
                .trimStart('/')

            val parts = candidate.split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null

            val owner = parts[0].trim()
            val repo = parts[1].trim().removeSuffix(".git")
            candidate = "$owner/$repo"
            return candidate.takeIf { SLUG_REGEX.matches(it) }
        }

        /**
         * Semantic version comparator.
         * Returns > 0 if [candidate] is newer than [current], 0 if equal, < 0 if older.
         * Examples: `v9.0.1` > `9.0`, `v10.0` > `v9.9.9`, `v9.0.0` == `9.0`.
         */
        fun compareVersions(candidate: String, current: String): Int {
            val left = parseNumericParts(candidate)
            val right = parseNumericParts(current)
            val maxLen = maxOf(left.size, right.size)
            for (i in 0 until maxLen) {
                val a = left.getOrElse(i) { 0 }
                val b = right.getOrElse(i) { 0 }
                if (a != b) return a.compareTo(b)
            }
            return 0
        }

        private fun parseNumericParts(version: String): List<Int> {
            val core = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            if (core.isBlank()) return listOf(0)
            return core.split('.').map { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
            }
        }

        fun selectBestAssetForDevice(
            assets: List<ReleaseAssetInfo>,
            supportedAbis: List<String>
        ): ReleaseAssetInfo? {
            val apks = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
            if (apks.isEmpty()) return null

            for (abi in supportedAbis) {
                val matched = apks.firstOrNull { it.name.contains(abi, ignoreCase = true) }
                if (matched != null) return matched
            }
            return apks.firstOrNull { it.name.contains("universal", ignoreCase = true) }
                ?: apks.first()
        }

        internal fun parseReleaseJson(
            repoSlug: String,
            json: JSONObject,
            currentVersionName: String,
            supportedAbis: List<String>
        ): GitHubReleaseInfo {
            val tagName = json.optString("tag_name", "").trim()
            val releaseName = json.optString("name", "").trim().ifBlank { tagName }
            val body = json.optString("body", "").trim()
            val htmlUrl = json.optString("html_url", "https://github.com/$repoSlug/releases").trim()
            val publishedAtRaw = json.optString("published_at", "").trim()
            val publishedDate = publishedAtRaw.take(10).ifBlank { publishedAtRaw }
            val isPrerelease = json.optBoolean("prerelease", false)

            val assets = mutableListOf<ReleaseAssetInfo>()
            val assetsArr = json.optJSONArray("assets")
            if (assetsArr != null) {
                for (i in 0 until assetsArr.length()) {
                    val obj = assetsArr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val url = obj.optString("browser_download_url", "").trim()
                    if (name.isNotBlank() && url.isNotBlank()) {
                        assets += ReleaseAssetInfo(
                            name = name,
                            sizeBytes = obj.optLong("size", 0L),
                            downloadUrl = url
                        )
                    }
                }
            }

            val recommended = selectBestAssetForDevice(assets, supportedAbis)
            val hasUpdate = tagName.isNotBlank() && compareVersions(tagName, currentVersionName) > 0

            return GitHubReleaseInfo(
                repoSlug = repoSlug,
                tagName = tagName,
                releaseName = releaseName,
                body = body,
                htmlUrl = htmlUrl,
                publishedAt = publishedDate,
                isPrerelease = isPrerelease,
                assets = assets,
                recommendedAsset = recommended,
                hasUpdate = hasUpdate
            )
        }
    }
}
