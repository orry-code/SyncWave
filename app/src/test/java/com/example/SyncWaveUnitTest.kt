package com.example

import com.example.network.NetworkUtils
import com.example.network.ResolvedTrack
import com.example.network.YouTubeMusicRepository
import com.example.sync.ParsedYouTubeLink
import com.example.sync.QueueItem
import com.example.sync.RoomSnapshot
import com.example.sync.TrackInfo
import com.example.sync.YouTubeUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncWaveUnitTest {

  @Test
  fun youtubeUrlParser_extractsVideoIdFromAllFormats() {
    assertEquals(
      "dQw4w9WgXcQ",
      YouTubeUrlParser.extractVideoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"),
    )
    assertEquals(
      "dQw4w9WgXcQ",
      YouTubeUrlParser.extractVideoId("https://youtu.be/dQw4w9WgXcQ?si=abc"),
    )
    assertEquals(
      "dQw4w9WgXcQ",
      YouTubeUrlParser.extractVideoId("https://www.youtube.com/shorts/dQw4w9WgXcQ"),
    )
    assertEquals(
      "dQw4w9WgXcQ",
      YouTubeUrlParser.extractVideoId("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD"),
    )
    assertEquals(
      "K4DyBUG242c",
      YouTubeUrlParser.extractVideoId("K4DyBUG242c"),
    )
    assertNull(YouTubeUrlParser.extractVideoId("not a youtube url"))
  }

  @Test
  fun youtubeUrlParser_detectsSharedTextPlaylistsAndAudioVsVideo() {
    val sharedSong =
      YouTubeUrlParser.parseYouTubeLink(
        "Check out this track https://music.youtube.com/watch?v=K4DyBUG242c&si=xyz"
      )
    assertTrue(sharedSong is ParsedYouTubeLink.SingleVideo)
    assertEquals("K4DyBUG242c", (sharedSong as ParsedYouTubeLink.SingleVideo).videoId)
    assertFalse(sharedSong.isVideo)

    val sharedVideo =
      YouTubeUrlParser.parseYouTubeLink(
        "Watch this https://youtu.be/dQw4w9WgXcQ?si=test"
      )
    assertTrue(sharedVideo is ParsedYouTubeLink.SingleVideo)
    assertEquals("dQw4w9WgXcQ", (sharedVideo as ParsedYouTubeLink.SingleVideo).videoId)
    assertTrue(sharedVideo.isVideo)

    val sharedAlbum =
      YouTubeUrlParser.parseYouTubeLink(
        "Album https://music.youtube.com/playlist?list=OLAK5uy_n9Xabc123"
      )
    assertTrue(sharedAlbum is ParsedYouTubeLink.PlaylistOrAlbum)
    assertEquals("OLAK5uy_n9Xabc123", (sharedAlbum as ParsedYouTubeLink.PlaylistOrAlbum).listId)
    assertFalse(sharedAlbum.isVideo)

    val sharedBrowseAlbum =
      YouTubeUrlParser.parseYouTubeLink(
        "https://music.youtube.com/browse/MPREb_123456789"
      )
    assertTrue(sharedBrowseAlbum is ParsedYouTubeLink.PlaylistOrAlbum)
    assertEquals(
      "MPREb_123456789",
      (sharedBrowseAlbum as ParsedYouTubeLink.PlaylistOrAlbum).browseId,
    )
  }

  @Test
  fun inviteParser_parsesCodeIpAndHttpLink() {
    val codeOnly = YouTubeUrlParser.parseInviteInput("7k4m")
    assertEquals("7K4M", codeOnly.roomCode)
    assertNull(codeOnly.hostIp)

    val fullLink = YouTubeUrlParser.parseInviteInput("http://192.168.1.45:8765/?code=7K4M&wsPort=8766")
    assertEquals("192.168.1.45", fullLink.hostIp)
    assertEquals(8766, fullLink.wsPort)
    assertEquals("7K4M", fullLink.roomCode)

    val ipPort = YouTubeUrlParser.parseInviteInput("192.168.1.45:8766")
    assertEquals("192.168.1.45", ipPort.hostIp)
    assertEquals(8766, ipPort.wsPort)

    val deepLink =
      YouTubeUrlParser.parseInviteInput(
        "syncwave://join?host=192.168.1.45&wsPort=8766&httpPort=8765&code=7K4M"
      )
    assertEquals("192.168.1.45", deepLink.hostIp)
    assertEquals(8766, deepLink.wsPort)
    assertEquals(8765, deepLink.httpPort)
    assertEquals("7K4M", deepLink.roomCode)
  }

  @Test
  fun youtubeUrlParser_parsesRdMixAndVideoFlagsAccurately() {
    val ytVideoWithList =
      YouTubeUrlParser.parseYouTubeLink(
        "https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk"
      )
    assertTrue(ytVideoWithList is ParsedYouTubeLink.SingleVideo)
    assertTrue((ytVideoWithList as ParsedYouTubeLink.SingleVideo).isVideo)

    val ytmPlaylist =
      YouTubeUrlParser.parseYouTubeLink(
        "https://music.youtube.com/playlist?list=RDAMPLOLAK5uy_abc123"
      )
    assertTrue(ytmPlaylist is ParsedYouTubeLink.PlaylistOrAlbum)
    assertEquals("RDAMPLOLAK5uy_abc123", (ytmPlaylist as ParsedYouTubeLink.PlaylistOrAlbum).listId)
    assertFalse(ytmPlaylist.isVideo)

    val resolvedAudio = ResolvedTrack(videoId = "K4DyBUG242c", title = "On & On", isVideo = false)
    val resolvedVideo = ResolvedTrack(videoId = "jfKfPfyJRdk", title = "Lofi Video", isVideo = true)
    assertFalse(resolvedAudio.isVideo)
    assertTrue(resolvedVideo.isVideo)
  }

  @Test
  fun roomCodeGenerator_createsFourCharAlphanumericCode() {
    val code = NetworkUtils.generateRoomCode()
    assertEquals(4, code.length)
    assertTrue(code.all { it.isLetterOrDigit() && it == it.uppercaseChar() })
  }

  @Test
  fun autoplaySuggestion_filtersPlayedTracksAndPreservesRoomSnapshotDefaults() {
    val repo = YouTubeMusicRepository()
    val seed = ResolvedTrack(videoId = "seed1111111", title = "Last Queued Song", isVideo = false)
    val alreadyPlayed = ResolvedTrack(videoId = "hist2222222", title = "Already Played", isVideo = false)
    val freshNext = ResolvedTrack(videoId = "next3333333", title = "Fresh Up Next", isVideo = false)

    val picked =
      repo.pickFirstFreshSuggestion(
        candidates = listOf(seed, alreadyPlayed, freshNext),
        seedVideoId = "seed1111111",
        blocked = setOf("seed1111111", "hist2222222"),
      )
    assertNotNull(picked)
    assertEquals("next3333333", picked?.videoId)

    // Falls back to non-seed candidate if all non-seed candidates were in blocked history
    val fallbackPicked =
      repo.pickFirstFreshSuggestion(
        candidates = listOf(seed, alreadyPlayed),
        seedVideoId = "seed1111111",
        blocked = setOf("seed1111111", "hist2222222"),
      )
    assertEquals("hist2222222", fallbackPicked?.videoId)

    // RoomSnapshot carries autoplayEnabled=true by default and stores host suggestion when queue is empty
    val snapshot =
      RoomSnapshot(
        roomCode = "SYNC",
        delaySeconds = 5.0,
        members = emptyList(),
        currentTrack = TrackInfo(videoId = "seed1111111", title = "Last Queued Song"),
        queue = emptyList(),
        activeSchedule = null,
        autoplaySuggestion =
          QueueItem(
            queueItemId = "autoplay-next3333333",
            videoId = "next3333333",
            title = "Fresh Up Next",
            addedBy = "Autoplay · Host",
          ),
      )
    assertTrue(snapshot.autoplayEnabled)
    assertEquals("next3333333", snapshot.autoplaySuggestion?.videoId)
  }

  @Test
  fun queueReorderController_handlesEmptyingQueueSafely() {
    val controller =
      com.example.ui.components.QueueReorderController(
        spacingPx = 4f,
        haptics = null,
        onCommitMove = { _, _ -> },
        onDragActiveChanged = {},
      )
    val q1 = QueueItem(queueItemId = "q1", videoId = "vid1", title = "Song 1")
    val q2 = QueueItem(queueItemId = "q2", videoId = "vid2", title = "Song 2")
    controller.syncExternalQueue(listOf(q1, q2))
    assertEquals(2, controller.localQueue.size)

    controller.beginDrag("q1")
    assertEquals("q1", controller.draggedItemId)

    // External queue cleared while dragging should cancel drag and empty localQueue safely
    controller.syncExternalQueue(emptyList())
    assertNull(controller.draggedItemId)
    assertTrue(controller.localQueue.isEmpty())
  }

  @Test
  fun appUpdateChecker_comparesSemanticVersionsAndNormalizesLabels() {
    assertEquals("1.0.1", com.example.network.AppUpdateChecker.normalizeVersionLabel("v1.0.1"))
    assertEquals("2.0", com.example.network.AppUpdateChecker.normalizeVersionLabel(" V2.0 "))

    assertTrue(com.example.network.AppUpdateChecker.isNewerVersion("v1.0.1", "1.0"))
    assertTrue(com.example.network.AppUpdateChecker.isNewerVersion("v1.10.0", "1.2.0"))
    assertTrue(com.example.network.AppUpdateChecker.isNewerVersion("2.0.0-beta", "1.9.9"))
    assertFalse(com.example.network.AppUpdateChecker.isNewerVersion("v1.0", "1.0"))
    assertFalse(com.example.network.AppUpdateChecker.isNewerVersion("v1.0.0", "1.0"))
    assertFalse(com.example.network.AppUpdateChecker.isNewerVersion("v0.9.9", "1.0"))
    assertFalse(com.example.network.AppUpdateChecker.isNewerVersion("", "1.0"))

    val withApk =
      com.example.network.AppUpdateInfo(
        currentVersion = "1.0",
        latestVersion = "1.1",
        releaseTitle = "SyncWave 1.1",
        releaseNotes = "Bug fixes",
        releaseUrl = "https://github.com/orry-code/SyncWave/releases/tag/v1.1",
        apkDownloadUrl = "https://github.com/orry-code/SyncWave/releases/download/v1.1/SyncWave-v1.1.apk",
      )
    assertEquals(
      "https://github.com/orry-code/SyncWave/releases/download/v1.1/SyncWave-v1.1.apk",
      withApk.preferredOpenUrl,
    )

    val withoutApk = withApk.copy(apkDownloadUrl = null)
    assertEquals(
      "https://github.com/orry-code/SyncWave/releases/tag/v1.1",
      withoutApk.preferredOpenUrl,
    )
  }
}
