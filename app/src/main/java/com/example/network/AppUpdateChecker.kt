package com.example.network

import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject

data class AppUpdateInfo(
  val currentVersion: String,
  val latestVersion: String,
  val releaseTitle: String,
  val releaseNotes: String,
  val releaseUrl: String,
  val apkDownloadUrl: String?,
) {
  val preferredOpenUrl: String
    get() = apkDownloadUrl ?: releaseUrl
}

sealed class UpdateCheckResult {
  data class UpToDate(val currentVersion: String) : UpdateCheckResult()
  data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
  data class Error(val message: String) : UpdateCheckResult()
}

class AppUpdateChecker(
  private val client: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .build(),
) {

  suspend fun checkLatestRelease(currentVersionName: String): UpdateCheckResult =
    withContext(Dispatchers.IO) {
      runCatching {
        val latestReq =
          Request.Builder()
            .url(LATEST_RELEASE_API_URL)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SyncWave-Android")
            .build()

        val releaseJson =
          client.newCall(latestReq).execute().use { response ->
            when {
              response.isSuccessful -> {
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) null else JSONObject(body)
              }
              response.code == 404 -> {
                // Fall back to /releases?per_page=1 in case only pre-releases or tags exist
                fetchFallbackReleaseJson()
              }
              else -> {
                return@runCatching UpdateCheckResult.Error(
                  "GitHub returned HTTP ${response.code} while checking updates."
                )
              }
            }
          }

        if (releaseJson == null) {
          return@runCatching UpdateCheckResult.UpToDate(normalizeVersionLabel(currentVersionName))
        }

        parseReleaseJson(releaseJson, currentVersionName)
      }.getOrElse { err ->
        UpdateCheckResult.Error(err.message ?: "Could not reach GitHub to check for updates.")
      }
    }

  private fun fetchFallbackReleaseJson(): JSONObject? {
    val req =
      Request.Builder()
        .url(RELEASES_LIST_API_URL)
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "SyncWave-Android")
        .build()
    client.newCall(req).execute().use { resp ->
      if (!resp.isSuccessful) return null
      val body = resp.body?.string().orEmpty()
      if (body.isBlank()) return null
      val arr = JSONArray(body)
      return if (arr.length() > 0) arr.optJSONObject(0) else null
    }
  }

  internal fun parseReleaseJson(
    releaseJson: JSONObject,
    currentVersionName: String,
  ): UpdateCheckResult {
    val rawTag = releaseJson.optString("tag_name").trim()
    if (rawTag.isBlank()) {
      return UpdateCheckResult.UpToDate(normalizeVersionLabel(currentVersionName))
    }

    val latestClean = normalizeVersionLabel(rawTag)
    val currentClean = normalizeVersionLabel(currentVersionName)

    if (!isNewerVersion(remoteVersion = rawTag, currentVersion = currentVersionName)) {
      return UpdateCheckResult.UpToDate(currentClean)
    }

    val htmlUrl =
      releaseJson.optString("html_url").trim().ifBlank { DEFAULT_RELEASES_PAGE_URL }
    val releaseTitle =
      releaseJson.optString("name").trim().ifBlank { "SyncWave $latestClean" }
    val releaseNotes = releaseJson.optString("body").trim()

    val assets = releaseJson.optJSONArray("assets")
    var apkUrl: String? = null
    if (assets != null) {
      for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val name = asset.optString("name")
        val downloadUrl = asset.optString("browser_download_url").trim()
        if (downloadUrl.isNotBlank() &&
            (name.endsWith(".apk", ignoreCase = true) ||
              downloadUrl.endsWith(".apk", ignoreCase = true))
        ) {
          apkUrl = downloadUrl
          break
        }
      }
    }

    return UpdateCheckResult.UpdateAvailable(
      AppUpdateInfo(
        currentVersion = currentClean,
        latestVersion = latestClean,
        releaseTitle = releaseTitle,
        releaseNotes = releaseNotes,
        releaseUrl = htmlUrl,
        apkDownloadUrl = apkUrl,
      )
    )
  }

  companion object {
    const val REPO_URL = "https://github.com/orry-code/SyncWave"
    const val DEFAULT_RELEASES_PAGE_URL = "$REPO_URL/releases/latest"
    private const val LATEST_RELEASE_API_URL =
      "https://api.github.com/repos/orry-code/SyncWave/releases/latest"
    private const val RELEASES_LIST_API_URL =
      "https://api.github.com/repos/orry-code/SyncWave/releases?per_page=1"

    fun normalizeVersionLabel(raw: String): String {
      return raw.trim().removePrefix("v").removePrefix("V")
    }

    fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
      val remoteParts = parseNumericParts(remoteVersion)
      val currentParts = parseNumericParts(currentVersion)
      if (remoteParts.isEmpty() || currentParts.isEmpty()) {
        return false
      }
      val maxLen = maxOf(remoteParts.size, currentParts.size)
      for (i in 0 until maxLen) {
        val r = remoteParts.getOrElse(i) { 0 }
        val c = currentParts.getOrElse(i) { 0 }
        if (r > c) return true
        if (r < c) return false
      }
      return false
    }

    private fun parseNumericParts(raw: String): List<Int> {
      val core =
        raw.trim()
          .removePrefix("v")
          .removePrefix("V")
          .substringBefore('-')
          .substringBefore('+')
      if (core.isBlank()) return emptyList()
      return core.split('.').mapNotNull { segment ->
        val digits = segment.takeWhile { it.isDigit() }
        digits.toIntOrNull()
      }
    }
  }
}
