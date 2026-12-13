package com.example.sync

import java.net.URI
import java.net.URLDecoder

data class ParsedInviteTarget(
  val hostIp: String?,
  val wsPort: Int?,
  val roomCode: String?,
  val httpPort: Int? = null,
)

sealed class ParsedYouTubeLink {
  data class SingleVideo(
    val videoId: String,
    val isVideo: Boolean = true,
  ) : ParsedYouTubeLink()

  data class PlaylistOrAlbum(
    val listId: String?,
    val browseId: String?,
    val initialVideoId: String?,
    val isVideo: Boolean = false,
  ) : ParsedYouTubeLink()
}

data class SampleTrack(
  val title: String,
  val subtitle: String,
  val url: String,
)

object YouTubeUrlParser {

  private val videoIdRegex = Regex("^[a-zA-Z0-9_-]{11}$")
  private val httpUrlRegex = Regex("https?://\\S+")
  private val urlPatterns =
    listOf(
      Regex("(?:youtube\\.com/watch\\?.*?v=|music\\.youtube\\.com/watch\\?.*?v=|m\\.youtube\\.com/watch\\?.*?v=)([a-zA-Z0-9_-]{11})"),
      Regex("youtu\\.be/([a-zA-Z0-9_-]{11})"),
      Regex("youtube\\.com/shorts/([a-zA-Z0-9_-]{11})"),
      Regex("youtube\\.com/embed/([a-zA-Z0-9_-]{11})"),
      Regex("youtube\\.com/live/([a-zA-Z0-9_-]{11})"),
    )

  val quickSampleTracks: List<SampleTrack> =
    listOf(
      SampleTrack(
        title = "Lofi Beats Radio",
        subtitle = "Lofi Girl",
        url = "https://www.youtube.com/watch?v=jfKfPfyJRdk",
      ),
      SampleTrack(
        title = "Cartoon - On & On",
        subtitle = "NCS Electronic",
        url = "https://www.youtube.com/watch?v=K4DyBUG242c",
      ),
      SampleTrack(
        title = "Deep Focus Synth",
        subtitle = "Ambient Chill",
        url = "https://www.youtube.com/watch?v=n61ULEU7CO0",
      ),
    )

  fun extractFirstUrlFromSharedText(sharedText: String): String {
    val match = httpUrlRegex.find(sharedText)
    return match?.value?.trimEnd('.', ',', ')', ']', '"', '\'') ?: sharedText.trim()
  }

  fun parseYouTubeLink(rawInput: String): ParsedYouTubeLink? {
    val cleaned = extractFirstUrlFromSharedText(rawInput)
    if (cleaned.isEmpty()) return null
    if (videoIdRegex.matches(cleaned)) {
      return ParsedYouTubeLink.SingleVideo(videoId = cleaned, isVideo = true)
    }

    val uri =
      runCatching {
        val normalized =
          if (cleaned.startsWith("http://") || cleaned.startsWith("https://")) cleaned
          else "https://$cleaned"
        URI(normalized)
      }.getOrNull()

    if (uri != null) {
      val host = uri.host?.lowercase().orEmpty()
      val isYtMusicHost = host.contains("music.youtube.com")
      val path = uri.path.orEmpty()
      val segments = path.split("/").filter { it.isNotEmpty() }
      val params = parseQueryParams(uri.rawQuery)
      val listId = params["list"]?.takeIf { it.isNotBlank() }
      val videoId = extractVideoId(cleaned)

      // YouTube Music browse album URL: https://music.youtube.com/browse/MPREb_...
      if (host.contains("youtube") && segments.size >= 2 && segments[0] == "browse") {
        val browseId = segments[1]
        if (browseId.isNotBlank()) {
          return ParsedYouTubeLink.PlaylistOrAlbum(
            listId = listId,
            browseId = browseId,
            initialVideoId = videoId,
            isVideo = false,
          )
        }
      }

      // Explicit playlist/album URL or watch URL carrying a real playlist/album list ID
      val isPlaylistPath = path.contains("/playlist")
      val isAlbumOrUserPlaylist =
        listId != null &&
          (listId.startsWith("PL") ||
            listId.startsWith("VL") ||
            listId.startsWith("OLAK5uy_") ||
            listId.startsWith("RDCLAK5uy_") ||
            listId.startsWith("RDAMPL") ||
            listId.startsWith("UU") ||
            listId.startsWith("FL"))

      if (listId != null && (isPlaylistPath || isAlbumOrUserPlaylist)) {
        return ParsedYouTubeLink.PlaylistOrAlbum(
          listId = listId,
          browseId = null,
          initialVideoId = videoId,
          isVideo = !isYtMusicHost,
        )
      }

      if (videoId != null) {
        return ParsedYouTubeLink.SingleVideo(videoId = videoId, isVideo = !isYtMusicHost)
      }
    }

    val fallbackVideo = extractVideoId(cleaned) ?: return null
    return ParsedYouTubeLink.SingleVideo(videoId = fallbackVideo, isVideo = true)
  }

  fun extractVideoId(input: String): String? {
    val trimmed = extractFirstUrlFromSharedText(input)
    if (trimmed.isEmpty()) return null
    if (videoIdRegex.matches(trimmed)) return trimmed

    for (pattern in urlPatterns) {
      val match = pattern.find(trimmed)
      if (match != null && match.groupValues.size > 1) {
        return match.groupValues[1]
      }
    }

    return runCatching {
        val normalized =
          if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
          } else {
            "https://$trimmed"
          }
        val uri = URI(normalized)
        val host = uri.host?.lowercase().orEmpty()
        val queryParams = parseQueryParams(uri.rawQuery)
        val vParam = queryParams["v"]
        if (vParam != null && videoIdRegex.matches(vParam)) {
          return@runCatching vParam
        }
        val segments = uri.path?.split("/")?.filter { it.isNotEmpty() }.orEmpty()
        if (host.contains("youtu.be") && segments.isNotEmpty()) {
          val candidate = segments.first()
          if (videoIdRegex.matches(candidate)) return@runCatching candidate
        }
        if (segments.size >= 2 && (segments[0] == "shorts" || segments[0] == "embed" || segments[0] == "live")) {
          val candidate = segments[1]
          if (videoIdRegex.matches(candidate)) return@runCatching candidate
        }
        null
      }
      .getOrNull()
  }

  fun parseInviteInput(input: String): ParsedInviteTarget {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return ParsedInviteTarget(null, null, null, null)

    if (trimmed.length == 4 && trimmed.all { it.isLetterOrDigit() }) {
      return ParsedInviteTarget(null, null, trimmed.uppercase(), null)
    }

    if (trimmed.contains("://")) {
      return runCatching {
          val uri = URI(trimmed)
          val params = parseQueryParams(uri.rawQuery)
          val hostFromQuery = params["host"]?.trim()?.takeIf { it.isNotBlank() }
          val uriHost = uri.host?.takeUnless { it.equals("join", ignoreCase = true) }
          val host = hostFromQuery ?: uriHost
          val code = params["code"]?.uppercase()
          val wsPort = params["wsPort"]?.toIntOrNull()
          val httpPort = params["httpPort"]?.toIntOrNull() ?: uri.port.takeIf { it > 0 }
          ParsedInviteTarget(host, wsPort, code, httpPort)
        }
        .getOrDefault(ParsedInviteTarget(null, null, null, null))
    }

    val parts = trimmed.split(":")
    if (parts.size == 2 && parts[1].toIntOrNull() != null) {
      return ParsedInviteTarget(parts[0], parts[1].toIntOrNull(), null, null)
    }

    return ParsedInviteTarget(trimmed, null, null, null)
  }

  private fun parseQueryParams(rawQuery: String?): Map<String, String> {
    if (rawQuery.isNullOrBlank()) return emptyMap()
    return rawQuery.split("&").mapNotNull { pair ->
      val idx = pair.indexOf('=')
      if (idx <= 0) return@mapNotNull null
      val k = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
      val v = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
      k to v
    }.toMap()
  }
}
