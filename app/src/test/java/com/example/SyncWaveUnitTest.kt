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

  @Test
  fun hybridInviteAndWebClient_supportAppRedirectAndBrowserFallback() {
    val parsed = YouTubeUrlParser.parseInviteInput("http://192.168.1.45:8765/?code=7k4m&wsPort=8766")
    assertEquals("192.168.1.45", parsed.hostIp)
    assertEquals(8766, parsed.wsPort)
    assertEquals(8765, parsed.httpPort)
    assertEquals("7K4M", parsed.roomCode)

    val html = com.example.network.WebClientHtml.buildHtml(roomCode = "7K4M", wsPort = 8766, httpPort = 8765)
    assertTrue(html.contains("package=com.orrycode.syncwave"))
    assertTrue(html.contains("S.browser_fallback_url="))
    assertTrue(html.contains("https://github.com/orry-code/SyncWave/releases/latest"))
    assertTrue(html.contains("/api/search"))
    assertTrue(html.contains("/api/resolve"))
    assertTrue(html.contains("/api/stream"))
    assertTrue(html.contains("strict-origin-when-cross-origin"))
    assertTrue(html.contains("0 Devices"))
    assertTrue(html.contains("Connected Devices"))
    assertFalse(html.contains("0 Phones"))
    assertFalse(html.contains("Connected Phones"))
    assertTrue(html.contains("@media (min-width: 840px)"))
    assertTrue(html.contains("@media (min-width: 1200px)"))

    assertTrue(com.example.network.AppUpdateChecker.isNewerVersion("v2.0.1", "v2.0.0"))
    assertFalse(com.example.network.AppUpdateChecker.isNewerVersion("v2.0.0", "v2.0.0"))
  }

  @Test
  fun directStreamSelector_prefersMuxedMp4AndFallsBackToAdaptiveAudio() {
    val repo = YouTubeMusicRepository()
    val muxedSelected =
      repo.selectBestDirectStreamCandidate(
        videoId = "vid123",
        candidates =
          listOf(
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 140,
              url = "https://rr1.example.com/videoplayback?itag=140",
              mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
              bitrate = 128000,
              contentLength = 500000L,
              isMuxed = false,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 18,
              url = "https://rr1.example.com/videoplayback?itag=18",
              mimeType = "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
              bitrate = 500000,
              contentLength = 1234567L,
              isMuxed = true,
            ),
          ),
      )
    assertNotNull(muxedSelected)
    assertEquals("https://rr1.example.com/videoplayback?itag=18", muxedSelected?.url)
    assertEquals("video/mp4", muxedSelected?.mimeType)
    assertEquals(1234567L, muxedSelected?.contentLength)

    val audioFallback =
      repo.selectBestDirectStreamCandidate(
        videoId = "vid123",
        candidates =
          listOf(
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 251,
              url = "https://rr1.example.com/audio.webm",
              mimeType = "audio/webm; codecs=\"opus\"",
              bitrate = 160000,
              contentLength = 400000L,
              isMuxed = false,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 140,
              url = "https://rr1.example.com/audio.m4a",
              mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
              bitrate = 128000,
              contentLength = 350000L,
              isMuxed = false,
            ),
          ),
      )
    assertNotNull(audioFallback)
    assertEquals("https://rr1.example.com/audio.m4a", audioFallback?.url)
    assertEquals("audio/mp4", audioFallback?.mimeType)
  }

  @Test
  fun musicSearch_classifiesSongsProperlyAndEnforcesStrictFilters() {
    val repo = YouTubeMusicRepository()
    // Song row with ATV type must classify as SONG even if album metadata were present
    val songType =
      repo.classifySearchResultType(
        directVideoId = "songVid1111",
        primaryBrowseId = null,
        primaryBrowsePageType = "",
        musicVideoType = "MUSIC_VIDEO_TYPE_ATV",
        subtitleText = "Song • Artist • 3:45",
        thumbWidth = 120,
        thumbHeight = 120,
        activeFilter = com.example.network.MusicSearchFilter.SONGS,
      )
    assertEquals(com.example.sync.MusicSearchResultType.SONG, songType)

    val albumType =
      repo.classifySearchResultType(
        directVideoId = null,
        primaryBrowseId = "MPREb_album123",
        primaryBrowsePageType = "MUSIC_PAGE_TYPE_ALBUM",
        musicVideoType = "",
        subtitleText = "Album • Artist • 2024",
        thumbWidth = 120,
        thumbHeight = 120,
        activeFilter = com.example.network.MusicSearchFilter.ALBUMS,
      )
    assertEquals(com.example.sync.MusicSearchResultType.ALBUM, albumType)

    val playlistType =
      repo.classifySearchResultType(
        directVideoId = null,
        primaryBrowseId = "VLPLabc123",
        primaryBrowsePageType = "MUSIC_PAGE_TYPE_PLAYLIST",
        musicVideoType = "",
        subtitleText = "Playlist • Curator • 25 songs",
        thumbWidth = 120,
        thumbHeight = 120,
        activeFilter = com.example.network.MusicSearchFilter.PLAYLISTS,
      )
    assertEquals(com.example.sync.MusicSearchResultType.PLAYLIST, playlistType)

    val mixed =
      listOf(
        com.example.sync.MusicSearchResult(
          id = "s1",
          type = com.example.sync.MusicSearchResultType.SONG,
          title = "Single Song",
          subtitle = "Artist",
          videoId = "s1",
        ),
        com.example.sync.MusicSearchResult(
          id = "v1",
          type = com.example.sync.MusicSearchResultType.VIDEO,
          title = "Music Video",
          subtitle = "Artist",
          videoId = "v1",
        ),
        com.example.sync.MusicSearchResult(
          id = "a1",
          type = com.example.sync.MusicSearchResultType.ALBUM,
          title = "Full Album",
          subtitle = "Artist",
          browseId = "MPREb_1",
        ),
        com.example.sync.MusicSearchResult(
          id = "p1",
          type = com.example.sync.MusicSearchResultType.PLAYLIST,
          title = "Curated Playlist",
          subtitle = "User",
          browseId = "VL1",
        ),
      )

    assertEquals(4, repo.filterSearchResultsForFilter(mixed, com.example.network.MusicSearchFilter.ALL).size)
    val songsOnly = repo.filterSearchResultsForFilter(mixed, com.example.network.MusicSearchFilter.SONGS)
    assertEquals(1, songsOnly.size)
    assertEquals("s1", songsOnly.first().id)

    val albumsOnly = repo.filterSearchResultsForFilter(mixed, com.example.network.MusicSearchFilter.ALBUMS)
    assertEquals(1, albumsOnly.size)
    assertEquals("a1", albumsOnly.first().id)

    val playlistsOnly =
      repo.filterSearchResultsForFilter(mixed, com.example.network.MusicSearchFilter.PLAYLISTS)
    assertEquals(1, playlistsOnly.size)
    assertEquals("p1", playlistsOnly.first().id)
  }

  @Test
  fun webClientHtml_includesBlurColorsDeleteAllSwipeAndDesktopSplitScroll() {
    val html = com.example.network.WebClientHtml.buildHtml(roomCode = "7K4M", wsPort = 8766, httpPort = 8765)
    assertTrue(html.contains("/api/thumb"))
    assertTrue(html.contains("Delete all"))
    assertTrue(html.contains("attachSwipeRight"))
    assertTrue(html.contains("Release to remove"))
    assertTrue(html.contains("Release to queue"))
    assertTrue(html.contains("bgArtA"))
    assertTrue(html.contains("bgArtB"))
    assertTrue(html.contains("extractDominantAccent"))
    assertTrue(html.contains("body.in-room .page-shell"))
    assertTrue(html.contains(".secondary-scroll"))
    assertTrue(html.contains("primeAudioGestureOnly"))
    assertTrue(html.contains("SILENT_WAV_URI"))
    assertTrue(html.contains("REQUEST_CATCHUP"))
    assertTrue(html.contains("HOST_PLAYBACK_SYNC"))
    assertTrue(html.contains("cancelScheduledExecution"))
    assertTrue(html.contains("isDesktopHost"))
    assertTrue(html.contains("DEVICE_ERROR"))
    assertTrue(html.contains("playbackRate"))
    assertTrue(html.contains("preferVideo="))
    assertTrue(html.contains("Retrying Host Relay"))
    assertTrue(html.contains("X-Relay-Error"))
  }

  @Test
  fun signatureCipher_parsesAndDeciphersWithKotlinFallback() {
    val repo = YouTubeMusicRepository()
    val parsed =
      repo.parseSignatureCipher(
        "s=ABCD1234&sp=sig&url=https%3A%2F%2Frr1.googlevideo.com%2Fvideoplayback%3Fitag%3D140"
      )
    assertNotNull(parsed)
    assertEquals("ABCD1234", parsed?.sig)
    assertEquals("sig", parsed?.sp)
    assertEquals("https://rr1.googlevideo.com/videoplayback?itag=140", parsed?.url)

    val fakeBaseJs =
      """
      var a=1,H={r:function(a){a.reverse()},s:function(a,b){a.splice(0,b)},w:function(a,b){var c=a[0];a[0]=a[b%a.length];a[b%a.length]=c}};
      var S=function(a){a=a.split("");H.w(a,2);H.r(a);H.s(a,1);return a.join("")};
      """.trimIndent()
    // "abcdef": swap(2) -> "cbadef" -> reverse -> "fedabc" -> splice(1) -> "edabc"
    val solved = YouTubeMusicRepository.decipherSignatureFallback(fakeBaseJs, "abcdef")
    assertEquals("edabc", solved)

    val modernBaseJs =
      """
      (function(g){
      var k=function(x,s){return s};var nArr=[function(b){return b}];
      if(a.set("alr","yes");c&&(c=k(42,decodeURIComponent(c)),a.set(b,encodeURIComponent(c))));
      if(d.get("n"))&&(b=nArr[0](b));
      })(_yt_player);
      """.trimIndent()
    val meta = YouTubeMusicRepository.extractCipherMetadata(modernBaseJs)
    assertEquals("k", meta.sigFnName)
    assertEquals(42, meta.sigConstArg)
    assertEquals("nArr", meta.nFnVarName)
    assertEquals(0, meta.nArrayIndex)
    val hooked = YouTubeMusicRepository.injectClosureHooks(modernBaseJs, meta)
    assertTrue(hooked.contains("window.__swSig=function(s){return k(42,s);}"))
    assertTrue(hooked.contains("var __fn=nArr[0]"))

    val orderedForSong =
      repo.selectOrderedStreamCandidates(
        videoId = "song1",
        candidates =
          listOf(
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 18,
              url = "https://rr1.example.com/18.mp4",
              mimeType = "video/mp4",
              bitrate = 500000,
              contentLength = 5000000L,
              isMuxed = true,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 140,
              url = "https://rr1.example.com/140.m4a",
              mimeType = "audio/mp4",
              bitrate = 128000,
              contentLength = 1500000L,
              isMuxed = false,
            ),
          ),
        preferVideo = false,
      )
    assertEquals(140, orderedForSong.first().itag)

    val orderedForVideo =
      repo.selectOrderedStreamCandidates(
        videoId = "vid1",
        candidates = orderedForSong,
        preferVideo = true,
      )
    assertEquals(18, orderedForVideo.first().itag)
  }

  @Test
  fun streamCompatibility_filtersSurroundOpusMp4UmpAndValidatesMediaHeaders() {
    val repo = YouTubeMusicRepository()
    val filtered =
      repo.selectOrderedStreamCandidates(
        videoId = "songCompat",
        candidates =
          listOf(
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 258,
              url = "https://rr1.example.com/audio_ec3.m4a",
              mimeType = "audio/mp4; codecs=\"ec-3\"",
              bitrate = 384000,
              contentLength = 2000000L,
              isMuxed = false,
              audioChannels = 6,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 774,
              url = "https://rr1.example.com/audio_opus_mp4.m4a",
              mimeType = "audio/mp4; codecs=\"opus\"",
              bitrate = 256000,
              contentLength = 1800000L,
              isMuxed = false,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 140,
              url = "https://rr1.example.com/audio_ump.m4a?ump=1",
              mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
              bitrate = 128000,
              contentLength = 1200000L,
              isMuxed = false,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 140,
              url = "https://rr1.example.com/audio_dub.m4a",
              mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
              bitrate = 128000,
              contentLength = 1200000L,
              isMuxed = false,
              isDefaultAudioTrack = false,
            ),
            YouTubeMusicRepository.StreamFormatCandidate(
              itag = 140,
              url = "https://rr1.example.com/audio_main.m4a",
              mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
              bitrate = 128000,
              contentLength = 1200000L,
              isMuxed = false,
              isDefaultAudioTrack = true,
            ),
          ),
        preferVideo = false,
      )
    assertEquals(2, filtered.size)
    assertEquals("https://rr1.example.com/audio_main.m4a", filtered.first().url)

    assertTrue(
      repo.looksLikeValidMediaHeader(
        byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 0, 0, 0, 0),
        "audio/mp4",
      )
    )
    assertTrue(
      repo.looksLikeValidMediaHeader(
        byteArrayOf(0x1A.toByte(), 0x45.toByte(), 0xDF.toByte(), 0xA3.toByte(), 0, 0, 0, 0),
        "audio/webm",
      )
    )
    assertFalse(repo.looksLikeValidMediaHeader("<html>blocked</html>".toByteArray(), "audio/mp4"))
    assertFalse(repo.looksLikeValidMediaHeader("#EXTM3U\n#EXT-X-VERSION:3".toByteArray(), "video/mp4"))
    assertFalse(repo.looksLikeValidMediaHeader("{\"error\":\"denied\"}".toByteArray(), "audio/mp4"))

    val html = com.example.network.WebClientHtml.buildHtml(roomCode = "7K4M", wsPort = 8766, httpPort = 8765)
    assertTrue(html.contains("fallbackMuxed=1"))
    assertTrue(html.contains("Switching to MP4 fallback..."))
  }

  @Test
  fun hostStreamBufferAndWebAudioFallback_serveRangesAndPreferBrowserFormats() {
    val repo = YouTubeMusicRepository()
    val candidates =
      listOf(
        YouTubeMusicRepository.StreamFormatCandidate(
          itag = 140,
          url = "https://rr1.example.com/audio.m4a",
          mimeType = "audio/mp4; codecs=\"mp4a.40.2\"",
          bitrate = 128000,
          contentLength = 500000L,
          isMuxed = false,
        ),
        YouTubeMusicRepository.StreamFormatCandidate(
          itag = 251,
          url = "https://rr1.example.com/audio.webm",
          mimeType = "audio/webm; codecs=\"opus\"",
          bitrate = 160000,
          contentLength = 450000L,
          isMuxed = false,
        ),
      )

    val webmFirst =
      repo.selectOrderedStreamCandidates(
        videoId = "songWebm",
        candidates = candidates,
        preferVideo = false,
        preferWebm = true,
      )
    assertEquals(251, webmFirst.first().itag)

    val muxedOnlyEmpty =
      repo.selectOrderedStreamCandidates(
        videoId = "songWebm",
        candidates = candidates,
        preferVideo = true,
        requireMuxed = true,
      )
    assertTrue(muxedOnlyEmpty.isEmpty())

    val tmpDir = java.nio.file.Files.createTempDirectory("sw_buf_test").toFile()
    try {
      val payload = ByteArray(64) { i -> (i + 10).toByte() }
      val stream =
        com.example.network.DirectMediaStream(
          videoId = "buf1",
          url = "https://rr1.example.com/test.mp4",
          mimeType = "audio/mp4",
          contentLength = payload.size.toLong(),
          userAgent = "SyncWaveTest/1.0",
          isMuxed = false,
        )
      val buffer =
        com.example.network.HostStreamBuffer(
          cacheDir = tmpDir,
          opener = { _, _, _, _ ->
            okhttp3.Response.Builder()
              .request(okhttp3.Request.Builder().url(stream.url).build())
              .protocol(okhttp3.Protocol.HTTP_1_1)
              .code(200)
              .message("OK")
              .header("Content-Type", "audio/mp4")
              .header("Content-Length", payload.size.toString())
              .body(okhttp3.ResponseBody.create(null, payload))
              .build()
          },
        )
      assertNull(buffer.parseRangeHeader(null))
      val openRange = buffer.parseRangeHeader("bytes=0-")
      assertEquals(0L, openRange?.start)
      assertNull(openRange?.endInclusive)
      val boundedRange = buffer.parseRangeHeader("bytes=4-19")
      assertEquals(4L, boundedRange?.start)
      assertEquals(19L, boundedRange?.endInclusive)

      val session = buffer.startOrGetSession("buf1:test", stream)
      assertTrue(buffer.awaitInitialReady(session, timeoutMs = 3_000L))
      val out = java.io.ByteArrayOutputStream()
      assertTrue(buffer.tryServeFromBuffer(session, boundedRange, isHead = false, isServerRunning = { true }, out = out))
      val httpText = out.toString("ISO_8859_1")
      assertTrue(httpText.contains("HTTP/1.1 206 Partial Content"))
      assertTrue(httpText.contains("Content-Range: bytes 4-19/64"))
      val rawBytes = out.toByteArray()
      val headerEnd = httpText.indexOf("\r\n\r\n") + 4
      val bodySlice = rawBytes.copyOfRange(headerEnd, rawBytes.size)
      assertEquals(16, bodySlice.size)
      assertEquals(payload[4], bodySlice[0])
      assertEquals(payload[19], bodySlice[15])
      buffer.clearAll()
    } finally {
      tmpDir.deleteRecursively()
    }

    val html = com.example.network.WebClientHtml.buildHtml(roomCode = "7K4M", wsPort = 8766, httpPort = 8765)
    assertTrue(html.contains("&webm=1"))
    assertTrue(html.contains("activateWebAudioEngine"))
    assertTrue(html.contains("decodeAudioData"))
    assertTrue(html.contains("nativeUnlockPromise"))
    assertTrue(html.contains("AbortError"))
    assertTrue(html.contains("tryYouTubeEmbedFallback"))
    assertTrue(html.contains("ytFallbackTriedForVideo"))
  }

  @Test
  fun cipherMetadata_handlesStringTableObfuscatedBaseJs() {
    val padding = "tok_".repeat(120)
    val tableContent = "${padding}foo}alr}yes}n}}enhanced_except_xyz"
    val obfuscatedBaseJs =
      """
      (function(g){
      var P="$tableContent".split("}");
      var qz=function(x,s){s=s.split(P[4]);return s.join("")};
      var nFn=function(a){try{return a}catch(e){return P[5]+a}};
      a.set(P[1],P[2]);c&&(c=qz(19,decodeURIComponent(c)),a.set(b,encodeURIComponent(c)));
      if(d.get(P[3]))&&(b=nFn(b));
      })(_yt_player);
      """.trimIndent()

    val table = YouTubeMusicRepository.extractJsStringTable(obfuscatedBaseJs)
    assertNotNull(table)
    assertEquals("P", table?.varName)
    assertEquals("alr", table?.tokens?.getOrNull(1))
    assertEquals("n", table?.tokens?.getOrNull(3))
    assertEquals("", table?.tokens?.getOrNull(4))
    assertTrue(table?.tokens?.getOrNull(5)?.startsWith("enhanced_except_") == true)

    val meta = YouTubeMusicRepository.extractCipherMetadata(obfuscatedBaseJs)
    assertEquals("qz", meta.sigFnName)
    assertEquals(19, meta.sigConstArg)
    assertEquals("nFn", meta.nFnVarName)
    assertNull(meta.nArrayIndex)

    val hooked = YouTubeMusicRepository.injectClosureHooks(obfuscatedBaseJs, meta)
    assertTrue(hooked.contains("window.__swSig=function(s){return qz(19,s);}"))
    assertTrue(hooked.contains("var __fn=nFn;if(typeof __fn==='function'){window.__swN=__fn;}"))

    // Also verify enhanced_except_ fallback when .get(n) pattern isn't matched directly
    val enhancedOnlyBaseJs =
      """
      (function(g){
      var T="${padding}alpha}alr}".split("}");
      var decSig=function(x,s){return s};
      var myN=function(a){if(a.indexOf("test")>=0)return "enhanced_except_1234";return a};
      encodeURIComponent(decSig(7,decodeURIComponent(x)));
      })(_yt_player);
      """.trimIndent()
    val enhancedMeta = YouTubeMusicRepository.extractCipherMetadata(enhancedOnlyBaseJs)
    assertEquals("decSig", enhancedMeta.sigFnName)
    assertEquals(7, enhancedMeta.sigConstArg)
    assertEquals("myN", enhancedMeta.nFnVarName)
  }

  @Test
  fun hostStreamBuffer_recoversFromHttp463WithBoundedChunkFallback() {
    val tmpDir = java.nio.file.Files.createTempDirectory("sw_463_test").toFile()
    try {
      val payload = ByteArray(100) { i -> ((i * 7) and 0xFF).toByte() }
      val stream =
        com.example.network.DirectMediaStream(
          videoId = "vid463",
          url = "https://rr1.googlevideo.com/videoplayback?itag=140",
          mimeType = "audio/mp4",
          contentLength = payload.size.toLong(),
          userAgent = "SyncWaveTest/1.0",
          isMuxed = false,
        )

      // Case 1: unbounded bytes=0- returns HTTP 463, bounded Range header succeeds
      val bufferHeaderFallback =
        com.example.network.HostStreamBuffer(
          cacheDir = tmpDir,
          opener = { s, rangeHdr, _, _ ->
            if (rangeHdr == "bytes=0-") {
              okhttp3.Response.Builder()
                .request(okhttp3.Request.Builder().url(s.url).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(463)
                .message("Rejected unbounded range")
                .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                .build()
            } else {
              okhttp3.Response.Builder()
                .request(okhttp3.Request.Builder().url(s.url).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(206)
                .message("Partial Content")
                .header("Content-Type", "audio/mp4")
                .header("Content-Range", "bytes 0-${payload.size - 1}/${payload.size}")
                .header("Content-Length", payload.size.toString())
                .body(okhttp3.ResponseBody.create(null, payload))
                .build()
            }
          },
        )
      val s1 = bufferHeaderFallback.startOrGetSession("vid463:hdr", stream)
      assertTrue(bufferHeaderFallback.awaitInitialReady(s1, timeoutMs = 4_000L))
      assertEquals(payload.size.toLong(), s1.downloadedBytes)
      assertNull(s1.failedReason)
      bufferHeaderFallback.clearAll()

      // Case 2: Both bytes=0- AND Range header return HTTP 463, ?range= query parameter succeeds
      val bufferParamFallback =
        com.example.network.HostStreamBuffer(
          cacheDir = tmpDir,
          opener = { s, rangeHdr, _, _ ->
            val hasRangeQuery = s.url.contains("range=")
            if (rangeHdr != null || !hasRangeQuery) {
              okhttp3.Response.Builder()
                .request(okhttp3.Request.Builder().url(s.url).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(463)
                .message("Rejected Range header")
                .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                .build()
            } else {
              okhttp3.Response.Builder()
                .request(okhttp3.Request.Builder().url(s.url).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .header("Content-Type", "audio/mp4")
                .header("Content-Length", payload.size.toString())
                .body(okhttp3.ResponseBody.create(null, payload))
                .build()
            }
          },
        )
      val s2 = bufferParamFallback.startOrGetSession("vid463:qry", stream)
      assertTrue(bufferParamFallback.awaitInitialReady(s2, timeoutMs = 4_000L))
      assertEquals(payload.size.toLong(), s2.downloadedBytes)
      assertNull(s2.failedReason)
      bufferParamFallback.clearAll()
    } finally {
      tmpDir.deleteRecursively()
    }
  }

  @Test
  fun hostStreamBuffer_downloadsAllChunksBeyond256KbWithRangeQueryAndRetries() {
    val tmpDir = java.nio.file.Files.createTempDirectory("sw_multichunk_test").toFile()
    try {
      // 600 KB payload (> 2 * 262,144 chunkSize) with contentLength = null initially
      val totalSize = 600_000
      val payload = ByteArray(totalSize) { i -> ((i * 13 + 5) and 0xFF).toByte() }
      val stream =
        com.example.network.DirectMediaStream(
          videoId = "vidMulti",
          url = "https://rr1.googlevideo.com/videoplayback?itag=140&clen=$totalSize",
          mimeType = "audio/mp4",
          contentLength = null,
          userAgent = "SyncWaveTest/1.0",
          isMuxed = false,
        )

      val chunk2FailureOnce = java.util.concurrent.atomic.AtomicBoolean(false)
      val buffer =
        com.example.network.HostStreamBuffer(
          cacheDir = tmpDir,
          opener = { s, rangeHdr, _, _ ->
            val rangeMatch = Regex("[?&]range=(\\d+)-(\\d+)").find(s.url)
            if (rangeHdr != null || rangeMatch == null) {
              okhttp3.Response.Builder()
                .request(okhttp3.Request.Builder().url(s.url).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(463)
                .message("Rejected Range header")
                .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                .build()
            } else {
              val start = rangeMatch.groupValues[1].toInt()
              val end = minOf(rangeMatch.groupValues[2].toInt(), totalSize - 1)
              // Simulate a transient 503 failure on chunk 2 first attempt
              if (start >= 262_144 && chunk2FailureOnce.compareAndSet(false, true)) {
                okhttp3.Response.Builder()
                  .request(okhttp3.Request.Builder().url(s.url).build())
                  .protocol(okhttp3.Protocol.HTTP_1_1)
                  .code(503)
                  .message("Transient error")
                  .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                  .build()
              } else {
                val slice = payload.copyOfRange(start, end + 1)
                okhttp3.Response.Builder()
                  .request(okhttp3.Request.Builder().url(s.url).build())
                  .protocol(okhttp3.Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .header("Content-Type", "audio/mp4")
                  .header("Content-Length", slice.size.toString())
                  .body(okhttp3.ResponseBody.create(null, slice))
                  .build()
              }
            }
          },
        )

      val session = buffer.startOrGetSession("vidMulti:qry", stream)
      assertTrue(buffer.awaitInitialReady(session, timeoutMs = 4_000L))
      assertEquals(totalSize.toLong(), session.totalBytes)

      val midRange = buffer.parseRangeHeader("bytes=300000-499999")
      val out = java.io.ByteArrayOutputStream()
      assertTrue(buffer.tryServeFromBuffer(session, midRange, isHead = false, isServerRunning = { true }, out = out))

      val deadline = System.currentTimeMillis() + 5_000L
      while (!session.isComplete && System.currentTimeMillis() < deadline) {
        Thread.sleep(25)
      }
      assertTrue(session.isComplete)
      assertNull(session.failedReason)
      assertEquals(totalSize.toLong(), session.downloadedBytes)

      val raw = out.toByteArray()
      val httpText = out.toString("ISO_8859_1")
      assertTrue(httpText.contains("HTTP/1.1 206 Partial Content"))
      assertTrue(httpText.contains("Content-Range: bytes 300000-499999/$totalSize"))
      val headerEnd = httpText.indexOf("\r\n\r\n") + 4
      val bodySlice = raw.copyOfRange(headerEnd, raw.size)
      assertEquals(200_000, bodySlice.size)
      assertEquals(payload[300_000], bodySlice[0])
      assertEquals(payload[499_999], bodySlice[199_999])
      buffer.clearAll()

      // Also verify ?range= without clen in URL does not truncate after chunk 1 (262,144 bytes)
      val noClenStream =
        stream.copy(
          videoId = "vidMultiNoClen",
          url = "https://rr1.googlevideo.com/videoplayback?itag=140",
          contentLength = null,
        )
      val bufferNoClen =
        com.example.network.HostStreamBuffer(
          cacheDir = tmpDir,
          opener = { s, rangeHdr, _, _ ->
            val rangeMatch = Regex("[?&]range=(\\d+)-(\\d+)").find(s.url)
            if (rangeHdr != null || rangeMatch == null) {
              okhttp3.Response.Builder()
                .request(okhttp3.Request.Builder().url(s.url).build())
                .protocol(okhttp3.Protocol.HTTP_1_1)
                .code(463)
                .message("Rejected")
                .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                .build()
            } else {
              val start = rangeMatch.groupValues[1].toInt()
              if (start >= totalSize) {
                okhttp3.Response.Builder()
                  .request(okhttp3.Request.Builder().url(s.url).build())
                  .protocol(okhttp3.Protocol.HTTP_1_1)
                  .code(416)
                  .message("EOF")
                  .body(okhttp3.ResponseBody.create(null, ByteArray(0)))
                  .build()
              } else {
                val end = minOf(rangeMatch.groupValues[2].toInt(), totalSize - 1)
                val slice = payload.copyOfRange(start, end + 1)
                okhttp3.Response.Builder()
                  .request(okhttp3.Request.Builder().url(s.url).build())
                  .protocol(okhttp3.Protocol.HTTP_1_1)
                  .code(200)
                  .message("OK")
                  .header("Content-Type", "audio/mp4")
                  .header("Content-Length", slice.size.toString())
                  .body(okhttp3.ResponseBody.create(null, slice))
                  .build()
              }
            }
          },
        )
      val sNoClen = bufferNoClen.startOrGetSession("vidMultiNoClen:qry", noClenStream)
      assertTrue(bufferNoClen.awaitInitialReady(sNoClen, timeoutMs = 4_000L))
      val noClenDeadline = System.currentTimeMillis() + 5_000L
      while (!sNoClen.isComplete && System.currentTimeMillis() < noClenDeadline) {
        Thread.sleep(25)
      }
      assertTrue(sNoClen.isComplete)
      assertNull(sNoClen.failedReason)
      assertEquals(totalSize.toLong(), sNoClen.downloadedBytes)
      bufferNoClen.clearAll()
    } finally {
      tmpDir.deleteRecursively()
    }

    val html = com.example.network.WebClientHtml.buildHtml(roomCode = "7K4M", wsPort = 8766, httpPort = 8765)
    assertTrue(html.contains("recoverMidPlayback"))
    assertTrue(html.contains("nativeEl.onended"))
    assertTrue(html.contains("nativeEl.onstalled"))
  }
}
