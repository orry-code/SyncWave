package com.example.network

import com.example.sync.MusicSearchResult
import com.example.sync.MusicSearchResultType
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

data class ResolvedTrack(
  val videoId: String,
  val title: String,
  val artist: String = "",
  val durationSeconds: Double = 0.0,
  val thumbnailUrl: String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
  val isVideo: Boolean = false,
)

enum class MusicSearchFilter(val label: String, val innertubeParams: String) {
  ALL("All", ""),
  SONGS("Songs", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"),
  ALBUMS("Albums", "EgWKAQIYAWoKEAMQBBAJEAoQBQ%3D%3D"),
  PLAYLISTS("Playlists", "EgWKAQIoAWoKEAMQBBAJEAoQBQ%3D%3D"),
}

class YouTubeMusicRepository {

  private val client =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .build()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
  private val userAgent =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

  @Volatile private var cachedApiKey: String? = null
  @Volatile private var cachedClientVersion: String = "1.20250201.01.00"

  private suspend fun ensureInnertubeConfig(): Pair<String, String> {
    val existingKey = cachedApiKey
    if (!existingKey.isNullOrBlank()) {
      return existingKey to cachedClientVersion
    }
    return withContext(Dispatchers.IO) {
      val req =
        Request.Builder()
          .url("https://music.youtube.com/")
          .header("User-Agent", userAgent)
          .header("Accept-Language", "en-US,en;q=0.9")
          .build()
      val html =
        runCatching {
            client.newCall(req).execute().use { resp -> resp.body?.string().orEmpty() }
          }
          .getOrDefault("")
      val keyMatch = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(html)
      val verMatch = Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(html)
      val apiKey = keyMatch?.groupValues?.getOrNull(1).orEmpty()
      val ver = verMatch?.groupValues?.getOrNull(1).orEmpty().ifBlank { cachedClientVersion }
      if (apiKey.isNotBlank()) {
        cachedApiKey = apiKey
        cachedClientVersion = ver
      }
      apiKey to ver
    }
  }

  private fun buildContextJson(clientName: String, clientVersion: String): JSONObject {
    return JSONObject().apply {
      put(
        "client",
        JSONObject().apply {
          put("clientName", clientName)
          put("clientVersion", clientVersion)
          put("hl", "en")
          put("gl", "US")
        },
      )
    }
  }

  suspend fun fetchSingleTrackMetadata(videoId: String, isVideo: Boolean = false): ResolvedTrack =
    withContext(Dispatchers.IO) {
      val encoded = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
      val req =
        Request.Builder()
          .url("https://www.youtube.com/oembed?url=$encoded&format=json")
          .header("User-Agent", userAgent)
          .build()
      val parsed =
        runCatching {
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string() ?: return@use null
            val json = JSONObject(body)
            val title = json.optString("title").ifBlank { videoId }
            val author = json.optString("author_name")
            val thumb =
              json.optString("thumbnail_url")
                .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
            val thumbW = json.optInt("thumbnail_width", 0)
            val thumbH = json.optInt("thumbnail_height", 0)
            val detectedVideo =
              if (thumbW > 0 && thumbH > 0) thumbW > (thumbH * 1.15) else isVideo
            ResolvedTrack(
              videoId = videoId,
              title = title,
              artist = author,
              thumbnailUrl = thumb,
              isVideo = isVideo || detectedVideo,
            )
          }
        }.getOrNull()
      parsed ?: ResolvedTrack(videoId = videoId, title = videoId, isVideo = isVideo)
    }

  /**
   * Fetches YouTube / YouTube Music's Up Next suggestion seeded from [seedVideoId],
   * skipping [seedVideoId] and any IDs in [excludeVideoIds].
   */
  suspend fun fetchUpNextSuggestion(
    seedVideoId: String,
    excludeVideoIds: Set<String> = emptySet(),
  ): Result<ResolvedTrack?> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (seedVideoId.isBlank()) return@runCatching null
        val (apiKey, clientVersion) = ensureInnertubeConfig()
        val blocked = excludeVideoIds + seedVideoId

        // 1. Primary: YouTube Music "RDAMVM<videoId>" radio mix via WEB_REMIX next endpoint
        val ytmCandidates =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://music.youtube.com/youtubei/v1/next?key=$apiKey"
              } else {
                "https://music.youtube.com/youtubei/v1/next"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB_REMIX", clientVersion))
                put("videoId", seedVideoId)
                put("playlistId", "RDAMVM$seedVideoId")
                put("isAudioOnly", false)
                put("enablePersistentPlaylistPanel", true)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("X-Origin", "https://music.youtube.com")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractTracksFromInnertubeJson(json, isVideo = false)
            }
          }.getOrDefault(emptyList())

        pickFirstFreshSuggestion(ytmCandidates, seedVideoId, blocked)?.let {
          return@runCatching it
        }

        // 2. Fallback: standard YouTube Watch Next suggestions (works well for non-music videos too)
        val ytWebCandidates =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://www.youtube.com/youtubei/v1/next?key=$apiKey"
              } else {
                "https://www.youtube.com/youtubei/v1/next"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB", "2.20250201.00.00"))
                put("videoId", seedVideoId)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/watch?v=$seedVideoId")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractWatchNextRecommendations(json)
            }
          }.getOrDefault(emptyList())

        pickFirstFreshSuggestion(ytWebCandidates, seedVideoId, blocked)?.let {
          return@runCatching it
        }

        // 3. Fallback: parse YouTube watch page ytInitialData
        val htmlReq =
          Request.Builder()
            .url("https://www.youtube.com/watch?v=$seedVideoId")
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val html =
          runCatching {
            client.newCall(htmlReq).execute().use { resp -> resp.body?.string().orEmpty() }
          }.getOrDefault("")
        val initialData = extractYtInitialData(html)
        if (initialData != null) {
          val htmlCandidates =
            extractWatchNextRecommendations(initialData)
              .ifEmpty { extractTracksFromInnertubeJson(initialData, isVideo = true) }
          pickFirstFreshSuggestion(htmlCandidates, seedVideoId, blocked)?.let {
            return@runCatching it
          }
        }

        null
      }
    }

  internal fun pickFirstFreshSuggestion(
    candidates: List<ResolvedTrack>,
    seedVideoId: String,
    blocked: Set<String>,
  ): ResolvedTrack? {
    val fresh = candidates.firstOrNull { it.videoId.isNotBlank() && it.videoId !in blocked }
    if (fresh != null) return fresh
    return candidates.firstOrNull { it.videoId.isNotBlank() && it.videoId != seedVideoId }
  }

  suspend fun searchYouTubeMusic(
    query: String,
    filter: MusicSearchFilter = MusicSearchFilter.ALL,
  ): Result<List<MusicSearchResult>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val (apiKey, clientVersion) = ensureInnertubeConfig()
        val url =
          if (apiKey.isNotBlank()) {
            "https://music.youtube.com/youtubei/v1/search?key=$apiKey"
          } else {
            "https://music.youtube.com/youtubei/v1/search"
          }
        val payload =
          JSONObject().apply {
            put("context", buildContextJson("WEB_REMIX", clientVersion))
            put("query", query.trim())
            if (filter.innertubeParams.isNotEmpty()) {
              put("params", java.net.URLDecoder.decode(filter.innertubeParams, "UTF-8"))
            }
          }
        val req =
          Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/json")
            .header("X-Origin", "https://music.youtube.com")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val responseJson =
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
              error("YouTube Music search failed (HTTP ${resp.code})")
            }
            JSONObject(resp.body?.string().orEmpty())
          }

        parseSearchResults(responseJson)
      }
    }

  suspend fun fetchPlaylistOrAlbumTracks(
    listId: String?,
    browseId: String?,
    isVideo: Boolean = false,
  ): Result<List<ResolvedTrack>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val targetBrowseId =
          when {
            !browseId.isNullOrBlank() -> browseId
            !listId.isNullOrBlank() ->
              if (listId.startsWith("VL")) listId else "VL$listId"
            else -> error("Missing playlist or album ID")
          }

        val (apiKey, clientVersion) = ensureInnertubeConfig()
        val tracksFromBrowse =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://music.youtube.com/youtubei/v1/browse?key=$apiKey"
              } else {
                "https://music.youtube.com/youtubei/v1/browse"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB_REMIX", clientVersion))
                put("browseId", targetBrowseId)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("X-Origin", "https://music.youtube.com")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractTracksFromInnertubeJson(json, isVideo)
            }
          }.getOrDefault(emptyList())

        if (tracksFromBrowse.isNotEmpty()) {
          return@runCatching tracksFromBrowse
        }

        val cleanListId = listId?.removePrefix("VL") ?: targetBrowseId.removePrefix("VL")

        // Fallback 1: youtubei/v1/next with playlistId (handles RD* mixes, radios, & albums)
        val tracksFromNext =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://music.youtube.com/youtubei/v1/next?key=$apiKey"
              } else {
                "https://music.youtube.com/youtubei/v1/next"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB_REMIX", clientVersion))
                put("playlistId", cleanListId)
                put("enablePersistentPlaylistPanel", true)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("X-Origin", "https://music.youtube.com")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractTracksFromInnertubeJson(json, isVideo)
            }
          }.getOrDefault(emptyList())

        if (tracksFromNext.isNotEmpty()) {
          return@runCatching tracksFromNext
        }

        // Fallback 2: standard YouTube playlist HTML ytInitialData extraction
        val htmlReq =
          Request.Builder()
            .url("https://www.youtube.com/playlist?list=$cleanListId")
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val html =
          client.newCall(htmlReq).execute().use { resp -> resp.body?.string().orEmpty() }
        val initialDataJson = extractYtInitialData(html)
        if (initialDataJson != null) {
          val fallbackTracks = extractTracksFromInnertubeJson(initialDataJson, isVideo)
          if (fallbackTracks.isNotEmpty()) {
            return@runCatching fallbackTracks
          }
        }

        error("Could not load tracks from this playlist or album.")
      }
    }

  private fun extractYtInitialData(html: String): JSONObject? {
    val marker = "var ytInitialData = "
    val startIdx = html.indexOf(marker)
    val altMarker = "ytInitialData = "
    val actualStart =
      if (startIdx >= 0) startIdx + marker.length
      else {
        val alt = html.indexOf(altMarker)
        if (alt >= 0) alt + altMarker.length else -1
      }
    if (actualStart < 0) return null
    val endIdx = html.indexOf(";</script>", actualStart)
    if (endIdx <= actualStart) return null
    return runCatching { JSONObject(html.substring(actualStart, endIdx)) }.getOrNull()
  }

  private fun parseSearchResults(root: JSONObject): List<MusicSearchResult> {
    val renderers = mutableListOf<JSONObject>()
    findObjectsWithKey(root, "musicResponsiveListItemRenderer", renderers)

    val results = mutableListOf<MusicSearchResult>()
    val seenKeys = hashSetOf<String>()

    for (item in renderers) {
      val parsed = parseResponsiveListItem(item) ?: continue
      val dedupKey = "${parsed.type}:${parsed.videoId ?: parsed.playlistId ?: parsed.browseId}"
      if (seenKeys.add(dedupKey)) {
        results.add(parsed)
      }
    }
    return results
  }

  private fun parseResponsiveListItem(item: JSONObject): MusicSearchResult? {
    val flexCols = item.optJSONArray("flexColumns") ?: return null
    val titleText = extractRunsText(flexCols.optJSONObject(0))
    if (titleText.isBlank()) return null

    val subtitleText = extractRunsText(flexCols.optJSONObject(1))
    val thumbUrl = extractBestThumbnail(item)

    val navEndpoint = item.optJSONObject("navigationEndpoint")
    val watchEndpoint =
      navEndpoint?.optJSONObject("watchEndpoint")
        ?: findFirstObjectWithKey(item, "watchEndpoint")
    val browseEndpoint =
      navEndpoint?.optJSONObject("browseEndpoint")
        ?: findFirstObjectWithKey(item, "browseEndpoint")

    val directVideoId =
      watchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }
        ?: item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }

    val browseId = browseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
    val pageType =
      browseEndpoint
        ?.optJSONObject("browseEndpointContextSupportedConfigs")
        ?.optJSONObject("browseEndpointContextMusicConfig")
        ?.optString("pageType")
        .orEmpty()

    val durationRegex = Regex("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b")
    val durationMatch = durationRegex.find(subtitleText)
    val durationLabel = durationMatch?.groupValues?.getOrNull(1).orEmpty()
    val durationSeconds = parseDurationLabel(durationLabel)

    if (pageType == "MUSIC_PAGE_TYPE_ALBUM" || (browseId != null && browseId.startsWith("MPREb_"))) {
      val playEndpoint = findFirstObjectWithKey(item, "watchPlaylistEndpoint")
      val playlistId = playEndpoint?.optString("playlistId")?.takeIf { it.isNotBlank() }
      return MusicSearchResult(
        id = browseId ?: playlistId ?: titleText,
        type = MusicSearchResultType.ALBUM,
        title = titleText,
        subtitle = subtitleText.ifBlank { "Album" },
        thumbnailUrl = thumbUrl,
        playlistId = playlistId,
        browseId = browseId,
      )
    }

    if (pageType == "MUSIC_PAGE_TYPE_PLAYLIST" || (browseId != null && browseId.startsWith("VL"))) {
      val playlistId = browseId?.removePrefix("VL")
      return MusicSearchResult(
        id = browseId ?: titleText,
        type = MusicSearchResultType.PLAYLIST,
        title = titleText,
        subtitle = subtitleText.ifBlank { "Playlist" },
        thumbnailUrl = thumbUrl,
        playlistId = playlistId,
        browseId = browseId,
      )
    }

    if (directVideoId != null) {
      val (thumbW, thumbH) = extractBestThumbnailDimensions(item)
      val videoType = extractMusicVideoType(item)
      val isVideo =
        when (videoType) {
          "MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_UGC", "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC" -> true
          "MUSIC_VIDEO_TYPE_ATV" -> false
          else ->
            subtitleText.contains("Video", ignoreCase = true) ||
              (thumbW > 0 && thumbH > 0 && thumbW > thumbH * 1.15)
        }
      return MusicSearchResult(
        id = directVideoId,
        type = if (isVideo) MusicSearchResultType.VIDEO else MusicSearchResultType.SONG,
        title = titleText,
        subtitle = subtitleText,
        durationSeconds = durationSeconds,
        durationLabel = durationLabel,
        thumbnailUrl = thumbUrl.ifBlank { "https://i.ytimg.com/vi/$directVideoId/hqdefault.jpg" },
        videoId = directVideoId,
      )
    }

    return null
  }

  private fun extractTracksFromInnertubeJson(
    root: JSONObject,
    isVideo: Boolean = false,
  ): List<ResolvedTrack> {
    val tracks = mutableListOf<ResolvedTrack>()
    val seenIds = hashSetOf<String>()

    // 1. YouTube Music responsive list items (playlists & albums)
    val ytmItems = mutableListOf<JSONObject>()
    findObjectsWithKey(root, "musicResponsiveListItemRenderer", ytmItems)
    val albumArtistFallback = extractAlbumArtistHeader(root)

    for (item in ytmItems) {
      val flexCols = item.optJSONArray("flexColumns") ?: continue
      val title = extractRunsText(flexCols.optJSONObject(0))
      val subtitle = extractRunsText(flexCols.optJSONObject(1))
      val videoId =
        item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
          ?: findFirstObjectWithKey(item, "watchEndpoint")?.optString("videoId")?.takeIf {
            it.isNotBlank()
          }
          ?: continue
      if (title.isBlank() || !seenIds.add(videoId)) continue

      val durationFromFixed =
        extractRunsText(item.optJSONArray("fixedColumns")?.optJSONObject(0))
      val durationStr =
        durationFromFixed.ifBlank {
          Regex("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b").find(subtitle)?.value.orEmpty()
        }
      val artist =
        subtitle
          .split("•")
          .firstOrNull()
          ?.trim()
          ?.takeIf { it.isNotBlank() && !it.matches(Regex("\\d+:\\d+")) }
          ?: albumArtistFallback
      val thumb =
        extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
      val (thumbW, thumbH) = extractBestThumbnailDimensions(item)
      val itemIsVideo = detectTrackIsVideo(item, thumbW, thumbH, subtitle, isVideo)

      tracks.add(
        ResolvedTrack(
          videoId = videoId,
          title = title,
          artist = artist,
          durationSeconds = parseDurationLabel(durationStr),
          thumbnailUrl = thumb,
          isVideo = itemIsVideo,
        )
      )
    }

    // 2. YouTube Music playlistPanelVideoRenderer (from youtubei/v1/next)
    if (tracks.isEmpty()) {
      val panelItems = mutableListOf<JSONObject>()
      findObjectsWithKey(root, "playlistPanelVideoRenderer", panelItems)
      for (item in panelItems) {
        val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
        if (!seenIds.add(videoId)) continue
        val title = extractRunsText(item.optJSONObject("title"))
        if (title.isBlank()) continue
        val artist = extractRunsText(item.optJSONObject("shortBylineText"))
        val durationStr = extractRunsText(item.optJSONObject("lengthText"))
        val thumb =
          extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        val (thumbW, thumbH) = extractBestThumbnailDimensions(item)
        val itemIsVideo = detectTrackIsVideo(item, thumbW, thumbH, "", isVideo)
        tracks.add(
          ResolvedTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            durationSeconds = parseDurationLabel(durationStr),
            thumbnailUrl = thumb,
            isVideo = itemIsVideo,
          )
        )
      }
    }

    // 3. Standard YouTube playlistVideoRenderer items
    if (tracks.isEmpty()) {
      val ytItems = mutableListOf<JSONObject>()
      findObjectsWithKey(root, "playlistVideoRenderer", ytItems)
      for (item in ytItems) {
        val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
        if (!seenIds.add(videoId)) continue
        val title = extractRunsText(item.optJSONObject("title"))
        if (title.isBlank()) continue
        val artist = extractRunsText(item.optJSONObject("shortBylineText"))
        val durationSec = item.optString("lengthSeconds").toDoubleOrNull() ?: 0.0
        val thumb =
          extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        tracks.add(
          ResolvedTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            durationSeconds = durationSec,
            thumbnailUrl = thumb,
            isVideo = true,
          )
        )
      }
    }

    return tracks
  }

  private fun extractWatchNextRecommendations(root: JSONObject): List<ResolvedTrack> {
    val tracks = mutableListOf<ResolvedTrack>()
    val seenIds = hashSetOf<String>()

    val compactVideos = mutableListOf<JSONObject>()
    findObjectsWithKey(root, "compactVideoRenderer", compactVideos)
    for (item in compactVideos) {
      val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
      if (!seenIds.add(videoId)) continue
      val title = extractRunsText(item.optJSONObject("title"))
      if (title.isBlank()) continue
      val artist =
        extractRunsText(item.optJSONObject("shortBylineText"))
          .ifBlank { extractRunsText(item.optJSONObject("longBylineText")) }
      val durationStr = extractRunsText(item.optJSONObject("lengthText"))
      val thumb =
        extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
      tracks.add(
        ResolvedTrack(
          videoId = videoId,
          title = title,
          artist = artist,
          durationSeconds = parseDurationLabel(durationStr),
          thumbnailUrl = thumb,
          isVideo = true,
        )
      )
    }

    if (tracks.isEmpty()) {
      tracks.addAll(extractTracksFromInnertubeJson(root, isVideo = false))
    }

    return tracks
  }

  private fun detectTrackIsVideo(
    item: JSONObject,
    thumbW: Int,
    thumbH: Int,
    subtitle: String,
    defaultIsVideo: Boolean,
  ): Boolean {
    return when (extractMusicVideoType(item)) {
      "MUSIC_VIDEO_TYPE_OMV",
      "MUSIC_VIDEO_TYPE_UGC",
      "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC" -> true
      "MUSIC_VIDEO_TYPE_ATV" -> false
      else ->
        defaultIsVideo ||
          subtitle.contains("Video", ignoreCase = true) ||
          (thumbW > 0 && thumbH > 0 && thumbW > thumbH * 1.15)
    }
  }

  private fun extractMusicVideoType(item: JSONObject): String {
    val musicConfig = findFirstObjectWithKey(item, "watchEndpointMusicConfig")
    return musicConfig?.optString("musicVideoType").orEmpty()
  }

  private fun extractAlbumArtistHeader(root: JSONObject): String {
    val header =
      findFirstObjectWithKey(root, "musicResponsiveHeaderRenderer")
        ?: findFirstObjectWithKey(root, "musicDetailHeaderRenderer")
        ?: return ""
    return extractRunsText(header.optJSONObject("straplineTextOne"))
      .ifBlank { extractRunsText(header.optJSONObject("subtitle")) }
  }

  private fun extractRunsText(container: JSONObject?): String {
    if (container == null) return ""
    val textObj =
      container.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
        ?: container.optJSONObject("musicResponsiveListItemFixedColumnRenderer")?.optJSONObject("text")
        ?: container
    val simple = textObj.optString("simpleText")
    if (simple.isNotBlank()) return simple
    val runs = textObj.optJSONArray("runs") ?: return ""
    return buildString {
      for (i in 0 until runs.length()) {
        append(runs.optJSONObject(i)?.optString("text").orEmpty())
      }
    }.trim()
  }

  private fun extractBestThumbnail(item: JSONObject): String {
    val thumbRenderer = findFirstObjectWithKey(item, "musicThumbnailRenderer")
    val thumbs =
      thumbRenderer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: return ""
    if (thumbs.length() == 0) return ""
    return thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
  }

  private fun extractBestThumbnailDimensions(item: JSONObject): Pair<Int, Int> {
    val thumbRenderer = findFirstObjectWithKey(item, "musicThumbnailRenderer")
    val thumbs =
      thumbRenderer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: return 0 to 0
    if (thumbs.length() == 0) return 0 to 0
    val last = thumbs.optJSONObject(thumbs.length() - 1) ?: return 0 to 0
    return last.optInt("width", 0) to last.optInt("height", 0)
  }

  private fun parseDurationLabel(label: String): Double {
    if (label.isBlank()) return 0.0
    val parts = label.split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
      2 -> (parts[0] * 60 + parts[1]).toDouble()
      3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).toDouble()
      else -> 0.0
    }
  }

  private fun findObjectsWithKey(
    node: Any?,
    targetKey: String,
    out: MutableList<JSONObject>,
  ) {
    when (node) {
      is JSONObject -> {
        val keys = node.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = node.opt(k)
          if (k == targetKey && v is JSONObject) {
            out.add(v)
          } else {
            findObjectsWithKey(v, targetKey, out)
          }
        }
      }
      is JSONArray -> {
        for (i in 0 until node.length()) {
          findObjectsWithKey(node.opt(i), targetKey, out)
        }
      }
    }
  }

  private fun findFirstObjectWithKey(node: Any?, targetKey: String): JSONObject? {
    when (node) {
      is JSONObject -> {
        val keys = node.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = node.opt(k)
          if (k == targetKey && v is JSONObject) return v
          val nested = findFirstObjectWithKey(v, targetKey)
          if (nested != null) return nested
        }
      }
      is JSONArray -> {
        for (i in 0 until node.length()) {
          val nested = findFirstObjectWithKey(node.opt(i), targetKey)
          if (nested != null) return nested
        }
      }
    }
    return null
  }
}
