package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.network.AppUpdateChecker
import com.example.network.AppUpdateInfo
import com.example.network.ClientConnectionState
import com.example.network.MusicSearchFilter
import com.example.network.NetworkUtils
import com.example.network.NsdRoomDiscovery
import com.example.network.ResolvedTrack
import com.example.network.SyncRoomServer
import com.example.network.SyncWebSocketClient
import com.example.network.UpdateCheckResult
import com.example.network.YouTubeJsSolver
import com.example.network.YouTubeMusicRepository
import com.example.network.YouTubeWebStreamExtractor
import com.example.player.PlayerProgress
import com.example.player.YouTubeSyncBridge
import com.example.sync.AppUpdateNotifier
import com.example.sync.DeviceReadiness
import com.example.sync.DeviceRole
import com.example.sync.DiscoveredRoom
import com.example.sync.MusicSearchResult
import com.example.sync.MusicSearchResultType
import com.example.sync.ParsedYouTubeLink
import com.example.sync.QrCodeGenerator
import com.example.sync.RoomSnapshot
import com.example.sync.ScheduledActionType
import com.example.sync.ScheduledCommand
import com.example.sync.SyncKeepAliveService
import com.example.sync.YouTubeUrlParser
import kotlin.math.abs
import kotlin.math.round
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield

data class ActiveCountdownUi(
  val command: ScheduledCommand,
  val remainingMs: Long,
  val totalLeadMs: Long,
  val effectiveTargetTimeMs: Long,
)

data class SyncWaveUiState(
  val inRoom: Boolean = false,
  val role: DeviceRole = DeviceRole.HOST,
  val displayName: String = "",
  val roomCode: String = "",
  val inviteUrl: String = "",
  val qrBitmap: ImageBitmap? = null,
  val hostIp: String = "",
  val wsPort: Int = 8766,
  val httpPort: Int = 8765,
  val connectionState: ClientConnectionState = ClientConnectionState.Disconnected,
  val isAudioUnlocked: Boolean = false,
  val isWakeLockActive: Boolean = false,
  val clockOffsetMs: Long = 0L,
  val rttMs: Long = 0L,
  val manualOffsetMs: Long = 0L,
  val syncedNowMs: Long = System.currentTimeMillis(),
  val roomSnapshot: RoomSnapshot? = null,
  val discoveredRooms: List<DiscoveredRoom> = emptyList(),
  val playerProgress: PlayerProgress = PlayerProgress(0.0, 0.0, 0.0, -1),
  val activeCountdown: ActiveCountdownUi? = null,
  val statusBanner: String? = null,
  val errorMessage: String? = null,
  val isPrimingLocal: Boolean = false,
  val isResolvingExternalLink: Boolean = false,
  val searchQuery: String = "",
  val searchFilter: MusicSearchFilter = MusicSearchFilter.ALL,
  val searchResults: List<MusicSearchResult> = emptyList(),
  val isSearchingMusic: Boolean = false,
  val addingResultId: String? = null,
  val screenSaverVisibilitySeconds: Int = 5,
  val isScreenSaverActive: Boolean = false,
  val screenSaverFeedbackLabel: String? = null,
  val currentAppVersion: String = AppUpdateChecker.normalizeVersionLabel(BuildConfig.VERSION_NAME),
  val isCheckingForUpdates: Boolean = false,
  val availableUpdate: AppUpdateInfo? = null,
  val updateStatusText: String? = null,
  val dismissedUpdateVersion: String? = null,
)

class SyncRoomViewModel(application: Application) : AndroidViewModel(application) {

  val youTubeBridge = YouTubeSyncBridge()

  private val nsdDiscovery = NsdRoomDiscovery(application)
  private val wsClient = SyncWebSocketClient()
  private val jsSolver = YouTubeJsSolver(application)
  private val webStreamExtractor = YouTubeWebStreamExtractor(application)
  private val ytMusicRepo =
    YouTubeMusicRepository(
      cipherSolver = jsSolver,
      webStreamExtractor = webStreamExtractor,
      cacheDir = application.cacheDir,
    )
  private val appUpdateChecker = AppUpdateChecker()
  private var localServer: SyncWebSocketServerHolder? = null

  private val _uiState =
    MutableStateFlow(
      SyncWaveUiState(
        displayName = Build.MODEL.take(18).ifBlank { "My Phone" }
      )
    )
  val uiState: StateFlow<SyncWaveUiState> = _uiState.asStateFlow()

  private var schedulerJob: Job? = null
  private var driftCorrectionJob: Job? = null
  private var syncedClockTickerJob: Job? = null
  private var hostSnapshotJob: Job? = null
  private var autoplayFetchJob: Job? = null
  private var updateCheckJob: Job? = null
  private var screenSaverFeedbackJob: Job? = null
  private var lastUpdateCheckElapsedMs: Long = 0L
  private var lastHostSyncSentElapsedMs: Long = 0L
  private var pendingPrimeVideoId: String? = null
  private var lastHandledLoadVideoId: String? = null
  private var lastHandledEndedVideoId: String? = null
  private var lastAutoplaySeedRequested: String? = null
  private val recentPlayedVideoIds = ArrayDeque<String>()

  private class SyncWebSocketServerHolder(val server: SyncRoomServer)

  init {
    nsdDiscovery.startDiscovery()
    observeFlows()
    startSyncedClockTicker()
    checkForAppUpdate(manual = false)
  }

  private fun observeFlows() {
    viewModelScope.launch {
      nsdDiscovery.discoveredRooms.collect { rooms ->
        _uiState.update { it.copy(discoveredRooms = rooms) }
      }
    }

    viewModelScope.launch {
      wsClient.connectionState.collect { state ->
        _uiState.update { it.copy(connectionState = state) }
        if (state is ClientConnectionState.Error) {
          _uiState.update { it.copy(errorMessage = state.message) }
        }
      }
    }

    viewModelScope.launch {
      wsClient.roomSnapshot.collect { snapshot ->
        if (localServer == null) {
          _uiState.update { it.copy(roomSnapshot = snapshot) }
        } else if (snapshot != null) {
          // Prefer whichever snapshot has newer members/queue changes when localServer is active
          _uiState.update { current ->
            current.copy(roomSnapshot = localServer?.server?.snapshot?.value ?: snapshot)
          }
        }
      }
    }

    viewModelScope.launch {
      wsClient.clockOffsetMs.collect { offset ->
        _uiState.update { it.copy(clockOffsetMs = offset) }
      }
    }

    viewModelScope.launch {
      wsClient.lastRttMs.collect { rtt ->
        _uiState.update { it.copy(rttMs = rtt) }
      }
    }

    viewModelScope.launch {
      youTubeBridge.progress.collect { progress ->
        _uiState.update { it.copy(playerProgress = progress) }
        val state = _uiState.value
        val activeTrack = state.roomSnapshot?.currentTrack
        if (state.role == DeviceRole.HOST &&
            state.inRoom &&
            !state.isPrimingLocal &&
            activeTrack != null &&
            activeTrack.isPlaying &&
            progress.playerState == 1 &&
            progress.loadedFraction > 0.01
        ) {
          val elapsedNow = android.os.SystemClock.elapsedRealtime()
          if (elapsedNow - lastHostSyncSentElapsedMs >= 1200L) {
            lastHostSyncSentElapsedMs = elapsedNow
            val measuredAtServerMs = progress.timestampMs + wsClient.clockOffsetMs.value
            wsClient.sendHostPlaybackSync(
              videoId = activeTrack.videoId,
              positionSeconds = progress.currentTimeSeconds,
              measuredAtServerMs = measuredAtServerMs,
              playerState = progress.playerState,
            )
          }
        }
      }
    }

    viewModelScope.launch {
      wsClient.loadTrackEvents.collect { ev ->
        lastHandledLoadVideoId = ev.videoId
        handleIncomingLoadTrack(ev.videoId)
      }
    }

    viewModelScope.launch {
      youTubeBridge.primeCompleted.collect { result ->
        _uiState.update { it.copy(isPrimingLocal = false) }
        wsClient.sendDeviceReady(
          videoId = result.videoId,
          title = result.title,
          durationSeconds = result.durationSeconds,
        )
      }
    }

    viewModelScope.launch {
      youTubeBridge.videoEnded.collect { endedVideoId ->
        val state = _uiState.value
        val snap = state.roomSnapshot
        if (state.role == DeviceRole.HOST &&
            snap != null &&
            snap.currentTrack?.videoId == endedVideoId &&
            endedVideoId != lastHandledEndedVideoId
        ) {
          lastHandledEndedVideoId = endedVideoId
          advanceHostTrackOrAutoplay(snap, endedVideoId)
        }
      }
    }

    viewModelScope.launch {
      youTubeBridge.playerErrors.collect { err ->
        _uiState.update { it.copy(isPrimingLocal = false, errorMessage = err) }
      }
    }

    viewModelScope.launch(Dispatchers.IO) {
      youTubeBridge.interceptedStreams.collect { intercepted ->
        ytMusicRepo.registerInterceptedStream(
          videoId = intercepted.videoId,
          url = intercepted.url,
          mimeType = intercepted.mimeType,
          userAgent = intercepted.userAgent,
          origin = intercepted.origin,
          referer = intercepted.referer,
          cookie = intercepted.cookie,
        )
      }
    }

    viewModelScope.launch {
      wsClient.scheduledCommands.collect { cmd ->
        scheduleAlarmExecution(cmd)
      }
    }

    viewModelScope.launch {
      wsClient.serverErrors.collect { err ->
        _uiState.update { it.copy(errorMessage = err) }
      }
    }
  }

  private fun startSyncedClockTicker() {
    syncedClockTickerJob?.cancel()
    syncedClockTickerJob =
      viewModelScope.launch {
        while (isActive) {
          _uiState.update { it.copy(syncedNowMs = wsClient.syncedNow()) }
          delay(50L)
        }
      }
  }

  fun updateDisplayName(name: String) {
    _uiState.update { it.copy(displayName = name) }
  }

  fun dismissError() {
    _uiState.update { it.copy(errorMessage = null) }
  }

  fun dismissStatusBanner() {
    _uiState.update { it.copy(statusBanner = null) }
  }

  fun createRoom() {
    viewModelScope.launch {
      createRoomInternal()
    }
  }

  private suspend fun createRoomInternal(): Boolean {
    val hostName = _uiState.value.displayName.trim().ifBlank { "Host Phone" }
    leaveRoomInternal()
    val roomCode = NetworkUtils.generateRoomCode()
    val ports =
      withContext(Dispatchers.IO) {
        val wsPort = NetworkUtils.findAvailablePort(8766)
        val httpPort =
          NetworkUtils.findAvailablePort(8765).let {
            if (it == wsPort) NetworkUtils.findAvailablePort(wsPort + 1) else it
          }
        val ip = NetworkUtils.getLocalIpv4Address()
        Triple(wsPort, httpPort, ip)
      }
    val wsPort = ports.first
    val httpPort = ports.second
    val hostIp = ports.third
    val inviteUrl = "http://$hostIp:$httpPort/?code=$roomCode&wsPort=$wsPort"
    val qr = withContext(Dispatchers.Default) { QrCodeGenerator.generateQrBitmap(inviteUrl) }

    val server =
      SyncRoomServer(
        roomCode = roomCode,
        wsPort = wsPort,
        httpPort = httpPort,
        ytMusicRepo = ytMusicRepo,
      )
    val started =
      runCatching {
        withContext(Dispatchers.IO) { server.startAndAwaitReady() }
      }
    if (started.isFailure) {
      _uiState.update {
        it.copy(errorMessage = "Failed to start local room server: ${started.exceptionOrNull()?.message}")
      }
      return false
    }

    localServer = SyncWebSocketServerHolder(server)
    hostSnapshotJob?.cancel()
    hostSnapshotJob =
      viewModelScope.launch {
        server.snapshot.collect { snap ->
          _uiState.update { it.copy(roomSnapshot = snap) }
          val trackId = snap.currentTrack?.videoId
          if (trackId != null) {
            recordPlayedHistory(trackId)
          }
          maybePrefetchHostAutoplaySuggestion(snap)
          if (trackId != null &&
              trackId != lastHandledLoadVideoId &&
              wsClient.connectionState.value !is ClientConnectionState.Connected
          ) {
            lastHandledLoadVideoId = trackId
            handleIncomingLoadTrack(trackId)
          }
        }
      }
    SyncKeepAliveService.start(getApplication(), roomCode = roomCode, isHost = true)
    nsdDiscovery.registerRoom(
      roomCode = roomCode,
      wsPort = wsPort,
      httpPort = httpPort,
      hostName = hostName,
    )

    _uiState.update {
      it.copy(
        inRoom = true,
        role = DeviceRole.HOST,
        displayName = hostName,
        roomCode = roomCode,
        inviteUrl = inviteUrl,
        qrBitmap = qr,
        hostIp = hostIp,
        wsPort = wsPort,
        httpPort = httpPort,
        isWakeLockActive = true,
        isAudioUnlocked = false,
        errorMessage = null,
      )
    }

    val joinDeferred =
      wsClient.connect(
        hostIp = "127.0.0.1",
        wsPort = wsPort,
        roomCode = roomCode,
        displayName = hostName,
        role = DeviceRole.HOST,
        isAudioUnlocked = false,
      )

    return runCatching {
      withTimeout(5_000L) { joinDeferred.await() }
      true
    }.getOrElse { err ->
      _uiState.update { it.copy(errorMessage = "Could not connect to local room: ${err.message}") }
      false
    }
  }

  fun onAppForegrounded() {
    val state = _uiState.value
    if (state.inRoom) {
      wsClient.ensureConnected()
      SyncKeepAliveService.start(
        getApplication(),
        roomCode = state.roomCode,
        isHost = state.role == DeviceRole.HOST,
      )
    }
    val now = android.os.SystemClock.elapsedRealtime()
    if (now - lastUpdateCheckElapsedMs > 15 * 60_000L) {
      checkForAppUpdate(manual = false)
    }
  }

  fun checkForAppUpdate(manual: Boolean = true) {
    if (updateCheckJob?.isActive == true) return
    updateCheckJob =
      viewModelScope.launch {
        lastUpdateCheckElapsedMs = android.os.SystemClock.elapsedRealtime()
        _uiState.update {
          it.copy(
            isCheckingForUpdates = true,
            updateStatusText = if (manual) "Checking GitHub Releases..." else it.updateStatusText,
          )
        }
        when (val result = appUpdateChecker.checkLatestRelease(BuildConfig.VERSION_NAME)) {
          is UpdateCheckResult.UpdateAvailable -> {
            _uiState.update {
              it.copy(
                isCheckingForUpdates = false,
                availableUpdate = result.info,
                updateStatusText = "New release v${result.info.latestVersion} available",
                dismissedUpdateVersion =
                  if (manual) null else it.dismissedUpdateVersion,
              )
            }
            AppUpdateNotifier.notifyIfNeeded(
              context = getApplication(),
              info = result.info,
              forceNotify = manual,
            )
          }
          is UpdateCheckResult.UpToDate -> {
            _uiState.update {
              it.copy(
                isCheckingForUpdates = false,
                availableUpdate = null,
                updateStatusText = "Up to date (v${result.currentVersion})",
              )
            }
          }
          is UpdateCheckResult.Error -> {
            _uiState.update {
              it.copy(
                isCheckingForUpdates = false,
                updateStatusText =
                  if (manual) result.message else it.updateStatusText,
              )
            }
          }
        }
      }
  }

  fun onNotificationPermissionResult(granted: Boolean) {
    if (!granted) return
    val update = _uiState.value.availableUpdate ?: return
    AppUpdateNotifier.notifyIfNeeded(
      context = getApplication(),
      info = update,
      forceNotify = false,
    )
  }

  fun dismissUpdateBanner() {
    val latest = _uiState.value.availableUpdate?.latestVersion ?: return
    _uiState.update { it.copy(dismissedUpdateVersion = latest) }
  }

  fun handleSharedContent(sharedText: String) {
    if (sharedText.isBlank()) return
    val parsed = YouTubeUrlParser.parseYouTubeLink(sharedText)
    if (parsed == null) {
      _uiState.update {
        it.copy(errorMessage = "Shared link wasn't recognized as a YouTube song, video, album, or playlist.")
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(statusBanner = "Adding shared link to SyncWave...") }
      if (!_uiState.value.inRoom) {
        val created = createRoomInternal()
        if (!created) return@launch
      } else {
        wsClient.ensureConnected()
      }
      enqueueParsedLink(parsed)
    }
  }

  fun joinDiscoveredRoom(room: DiscoveredRoom) {
    joinRoomByEndpoint(
      hostIp = room.hostIp,
      wsPort = room.wsPort,
      roomCode = room.roomCode,
      httpPort = room.httpPort,
    )
  }

  fun joinRoomWithInput(rawInput: String) {
    val parsed = YouTubeUrlParser.parseInviteInput(rawInput)
    val code = parsed.roomCode?.uppercase()
    if (parsed.hostIp != null) {
      joinRoomByEndpoint(
        hostIp = parsed.hostIp,
        wsPort = parsed.wsPort ?: 8766,
        roomCode = code ?: "",
        httpPort = parsed.httpPort ?: 8765,
      )
      return
    }
    if (code != null) {
      val match =
        _uiState.value.discoveredRooms.firstOrNull { it.roomCode.equals(code, ignoreCase = true) }
      if (match != null) {
        joinDiscoveredRoom(match)
      } else {
        _uiState.update {
          it.copy(
            errorMessage =
              "Room $code not found via Wi-Fi discovery yet. Ensure both phones share the same Wi-Fi/hotspot or paste the full invite link."
          )
        }
      }
      return
    }
    _uiState.update {
      it.copy(errorMessage = "Enter a 4-character room code or paste the invite link from the Host.")
    }
  }

  private fun joinRoomByEndpoint(
    hostIp: String,
    wsPort: Int,
    roomCode: String,
    httpPort: Int,
  ) {
    val guestName = _uiState.value.displayName.trim().ifBlank { "Buddy Phone" }
    viewModelScope.launch {
      leaveRoomInternal()
      val inviteUrl = "http://$hostIp:$httpPort/?code=$roomCode&wsPort=$wsPort"
      val qr = withContext(Dispatchers.Default) { QrCodeGenerator.generateQrBitmap(inviteUrl) }
      _uiState.update {
        it.copy(
          inRoom = true,
          role = DeviceRole.GUEST,
          displayName = guestName,
          roomCode = roomCode,
          inviteUrl = inviteUrl,
          qrBitmap = qr,
          hostIp = hostIp,
          wsPort = wsPort,
          httpPort = httpPort,
          isWakeLockActive = true,
          isAudioUnlocked = false,
          errorMessage = null,
        )
      }
      SyncKeepAliveService.start(getApplication(), roomCode = roomCode, isHost = false)
      wsClient.connect(
        hostIp = hostIp,
        wsPort = wsPort,
        roomCode = roomCode,
        displayName = guestName,
        role = DeviceRole.GUEST,
        isAudioUnlocked = false,
      )
    }
  }

  fun leaveRoom() {
    viewModelScope.launch { leaveRoomInternal() }
  }

  private suspend fun leaveRoomInternal() {
    schedulerJob?.cancel()
    schedulerJob = null
    driftCorrectionJob?.cancel()
    driftCorrectionJob = null
    hostSnapshotJob?.cancel()
    hostSnapshotJob = null
    autoplayFetchJob?.cancel()
    autoplayFetchJob = null
    pendingPrimeVideoId = null
    lastHandledLoadVideoId = null
    lastHandledEndedVideoId = null
    lastAutoplaySeedRequested = null
    recentPlayedVideoIds.clear()
    SyncKeepAliveService.stop(getApplication())
    wsClient.disconnect()
    nsdDiscovery.unregisterRoom()
    withContext(Dispatchers.IO) {
      localServer?.server?.stop()
      localServer = null
      ytMusicRepo.clearStreamBuffers()
    }
    _uiState.update {
      it.copy(
        inRoom = false,
        roomCode = "",
        inviteUrl = "",
        qrBitmap = null,
        roomSnapshot = null,
        isWakeLockActive = false,
        isAudioUnlocked = false,
        isScreenSaverActive = false,
        screenSaverFeedbackLabel = null,
        activeCountdown = null,
        isPrimingLocal = false,
        statusBanner = null,
      )
    }
  }

  fun unlockSpeakers() {
    val ctx = getApplication<Application>()
    runCatching {
      val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val req =
          AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
              AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            )
            .build()
        audioManager?.requestAudioFocus(req)
      } else {
        @Suppress("DEPRECATION")
        audioManager?.requestAudioFocus(
          null,
          AudioManager.STREAM_MUSIC,
          AudioManager.AUDIOFOCUS_GAIN,
        )
      }

      val sampleRate = 22050
      val bufferSamples = sampleRate / 50
      val track =
        AudioTrack.Builder()
          .setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
              .build()
          )
          .setAudioFormat(
            AudioFormat.Builder()
              .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
              .setSampleRate(sampleRate)
              .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
              .build()
          )
          .setBufferSizeInBytes(bufferSamples * 2)
          .setTransferMode(AudioTrack.MODE_STATIC)
          .build()
      track.write(ShortArray(bufferSamples), 0, bufferSamples)
      track.play()
      viewModelScope.launch {
        delay(60L)
        runCatching {
          track.stop()
          track.release()
        }
      }
    }

    youTubeBridge.unlockAudioInWebView()
    _uiState.update { it.copy(isAudioUnlocked = true) }
    wsClient.sendAudioUnlocked(true)

    val videoToPrime = pendingPrimeVideoId ?: _uiState.value.roomSnapshot?.currentTrack?.videoId
    if (!videoToPrime.isNullOrBlank()) {
      pendingPrimeVideoId = null
      startLocalPrime(videoToPrime)
    }
  }

  fun submitYouTubeUrl(rawUrl: String, playNow: Boolean = false) {
    val parsed = YouTubeUrlParser.parseYouTubeLink(rawUrl)
    if (parsed == null) {
      _uiState.update {
        it.copy(
          errorMessage =
            "Could not parse a YouTube track, playlist, or album URL. Try pasting a watch, youtu.be, shorts, playlist, or YouTube Music link."
        )
      }
      return
    }
    viewModelScope.launch {
      enqueueParsedLink(parsed = parsed, forcePlayFirstNow = playNow)
    }
  }

  private fun dispatchTracksToRoom(
    tracks: List<ResolvedTrack>,
    addedBy: String,
    playIfIdle: Boolean,
    forcePlayFirstNow: Boolean,
  ) {
    if (tracks.isEmpty()) return
    val hostServer = localServer?.server
    if (hostServer != null) {
      if (forcePlayFirstNow) {
        val first = tracks.first()
        hostServer.loadTrackDirectly(
          videoId = first.videoId,
          title = first.title,
          artist = first.artist,
          durationSeconds = first.durationSeconds,
          thumbnailUrl = first.thumbnailUrl,
          submittedBy = addedBy,
          isVideo = first.isVideo,
        )
        if (tracks.size > 1) {
          hostServer.enqueueTracksDirectly(
            tracks = tracks.drop(1),
            addedBy = addedBy,
            playIfIdle = false,
          )
        }
      } else {
        hostServer.enqueueTracksDirectly(
          tracks = tracks,
          addedBy = addedBy,
          playIfIdle = playIfIdle,
        )
      }
      return
    }

    if (forcePlayFirstNow) {
      val first = tracks.first()
      wsClient.sendLoadTrack(
        videoId = first.videoId,
        submittedBy = addedBy,
        title = first.title,
        artist = first.artist,
        durationSeconds = first.durationSeconds,
        thumbnailUrl = first.thumbnailUrl,
        isVideo = first.isVideo,
      )
      if (tracks.size > 1) {
        wsClient.sendEnqueueTracks(
          tracks = tracks.drop(1),
          addedBy = addedBy,
          playIfIdle = false,
        )
      }
    } else {
      wsClient.sendEnqueueTracks(
        tracks = tracks,
        addedBy = addedBy,
        playIfIdle = playIfIdle,
      )
    }
  }

  private suspend fun enqueueParsedLink(
    parsed: ParsedYouTubeLink,
    forcePlayFirstNow: Boolean = false,
  ) {
    val addedBy = _uiState.value.displayName.ifBlank { "Member" }
    _uiState.update { it.copy(isResolvingExternalLink = true) }

    when (parsed) {
      is ParsedYouTubeLink.SingleVideo -> {
        val meta = ytMusicRepo.fetchSingleTrackMetadata(parsed.videoId, isVideo = parsed.isVideo)
        _uiState.update { it.copy(isResolvingExternalLink = false) }
        val wasIdle = _uiState.value.roomSnapshot?.currentTrack == null
        dispatchTracksToRoom(
          tracks = listOf(meta),
          addedBy = addedBy,
          playIfIdle = true,
          forcePlayFirstNow = forcePlayFirstNow,
        )
        if (!forcePlayFirstNow) {
          _uiState.update {
            it.copy(
              statusBanner =
                if (wasIdle) "Loading \"${meta.title}\"..."
                else "Added \"${meta.title}\" to queue",
            )
          }
        }
      }
      is ParsedYouTubeLink.PlaylistOrAlbum -> {
        val result =
          ytMusicRepo.fetchPlaylistOrAlbumTracks(
            listId = parsed.listId,
            browseId = parsed.browseId,
            isVideo = parsed.isVideo,
          )
        _uiState.update { it.copy(isResolvingExternalLink = false) }

        result
          .onSuccess { tracks ->
            val ordered =
              if (parsed.initialVideoId != null && tracks.any { it.videoId == parsed.initialVideoId }) {
                val target = tracks.first { it.videoId == parsed.initialVideoId }
                listOf(target) + tracks.filterNot { it.videoId == parsed.initialVideoId }
              } else {
                tracks
              }
            dispatchTracksToRoom(
              tracks = ordered,
              addedBy = addedBy,
              playIfIdle = true,
              forcePlayFirstNow = forcePlayFirstNow,
            )
            _uiState.update {
              it.copy(statusBanner = "Added ${ordered.size} tracks to the queue")
            }
          }
          .onFailure { err ->
            val fallbackId = parsed.initialVideoId
            if (fallbackId != null) {
              val meta = ytMusicRepo.fetchSingleTrackMetadata(fallbackId, isVideo = parsed.isVideo)
              dispatchTracksToRoom(
                tracks = listOf(meta),
                addedBy = addedBy,
                playIfIdle = true,
                forcePlayFirstNow = forcePlayFirstNow,
              )
              _uiState.update {
                it.copy(statusBanner = "Playlist fetch failed; queued main track \"${meta.title}\"")
              }
            } else {
              _uiState.update {
                it.copy(errorMessage = err.message ?: "Could not load tracks from playlist/album.")
              }
            }
          }
      }
    }
  }

  fun updateSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
  }

  fun updateSearchFilter(filter: MusicSearchFilter) {
    _uiState.update { it.copy(searchFilter = filter) }
    val q = _uiState.value.searchQuery.trim()
    if (q.isNotEmpty()) {
      searchYouTubeMusic(q, filter)
    }
  }

  fun searchYouTubeMusic(
    query: String = _uiState.value.searchQuery,
    filter: MusicSearchFilter = _uiState.value.searchFilter,
  ) {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return
    // Also support directly pasting a YouTube / YT Music link into the search bar
    val parsedLink =
      if (trimmed.contains("youtube.com", ignoreCase = true) ||
          trimmed.contains("youtu.be", ignoreCase = true)
      ) {
        YouTubeUrlParser.parseYouTubeLink(trimmed)
      } else null
    if (parsedLink != null) {
      viewModelScope.launch {
        _uiState.update { it.copy(searchQuery = "") }
        enqueueParsedLink(parsedLink)
      }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isSearchingMusic = true, errorMessage = null) }
      ytMusicRepo
        .searchYouTubeMusic(trimmed, filter)
        .onSuccess { results ->
          _uiState.update { it.copy(searchResults = results, isSearchingMusic = false) }
        }
        .onFailure { err ->
          _uiState.update {
            it.copy(
              isSearchingMusic = false,
              errorMessage = err.message ?: "YouTube Music search failed.",
            )
          }
        }
    }
  }

  fun addSearchResultToQueue(item: MusicSearchResult, playImmediately: Boolean = false) {
    val addedBy = _uiState.value.displayName.ifBlank { "Member" }
    viewModelScope.launch {
      _uiState.update { it.copy(addingResultId = item.id) }
      when (item.type) {
        MusicSearchResultType.SONG,
        MusicSearchResultType.VIDEO -> {
          val vid = item.videoId
          if (vid != null) {
            val resolved =
              ResolvedTrack(
                videoId = vid,
                title = item.title,
                artist = item.subtitle,
                durationSeconds = item.durationSeconds,
                thumbnailUrl = item.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                isVideo = item.type == MusicSearchResultType.VIDEO,
              )
            dispatchTracksToRoom(
              tracks = listOf(resolved),
              addedBy = addedBy,
              playIfIdle = true,
              forcePlayFirstNow = playImmediately,
            )
            if (!playImmediately) {
              _uiState.update { it.copy(statusBanner = "Queued \"${item.title}\"") }
            }
          }
          _uiState.update { it.copy(addingResultId = null) }
        }
        MusicSearchResultType.ALBUM,
        MusicSearchResultType.PLAYLIST -> {
          val res =
            ytMusicRepo.fetchPlaylistOrAlbumTracks(
              listId = item.playlistId,
              browseId = item.browseId,
              isVideo = false,
            )
          _uiState.update { it.copy(addingResultId = null) }
          res
            .onSuccess { tracks ->
              dispatchTracksToRoom(
                tracks = tracks,
                addedBy = addedBy,
                playIfIdle = true,
                forcePlayFirstNow = playImmediately,
              )
              _uiState.update {
                it.copy(statusBanner = "Added ${tracks.size} tracks from \"${item.title}\"")
              }
            }
            .onFailure { err ->
              _uiState.update {
                it.copy(errorMessage = err.message ?: "Could not load tracks from ${item.title}")
              }
            }
        }
      }
    }
  }

  fun playQueueItem(queueItemId: String) {
    wsClient.sendPlayQueueItem(queueItemId)
  }

  fun moveQueueItemUp(queueItemId: String) {
    val queue = _uiState.value.roomSnapshot?.queue.orEmpty()
    val idx = queue.indexOfFirst { it.queueItemId == queueItemId }
    if (idx > 0) {
      wsClient.sendMoveQueueItem(queueItemId, idx - 1)
    }
  }

  fun moveQueueItemDown(queueItemId: String) {
    val queue = _uiState.value.roomSnapshot?.queue.orEmpty()
    val idx = queue.indexOfFirst { it.queueItemId == queueItemId }
    if (idx >= 0 && idx < queue.lastIndex) {
      wsClient.sendMoveQueueItem(queueItemId, idx + 1)
    }
  }

  fun moveQueueItemTo(queueItemId: String, toIndex: Int) {
    wsClient.sendMoveQueueItem(queueItemId, toIndex)
  }

  fun removeQueueItem(queueItemId: String) {
    wsClient.sendRemoveQueueItem(queueItemId)
  }

  fun playNextInQueue() {
    val state = _uiState.value
    val snap = state.roomSnapshot
    if (state.role == DeviceRole.HOST &&
        snap != null &&
        snap.queue.isEmpty() &&
        snap.autoplayEnabled &&
        snap.autoplaySuggestion == null &&
        snap.currentTrack != null
    ) {
      advanceHostTrackOrAutoplay(snap, snap.currentTrack.videoId)
      return
    }
    wsClient.sendNextTrack()
  }

  fun setAutoplayEnabled(enabled: Boolean) {
    if (_uiState.value.role != DeviceRole.HOST) return
    val hostServer = localServer?.server
    if (hostServer != null) {
      hostServer.setAutoplayEnabledDirectly(enabled)
    } else {
      wsClient.sendSetAutoplay(enabled)
    }
    if (!enabled) {
      autoplayFetchJob?.cancel()
      lastAutoplaySeedRequested = null
    }
  }

  private fun recordPlayedHistory(videoId: String) {
    if (recentPlayedVideoIds.lastOrNull() != videoId) {
      recentPlayedVideoIds.remove(videoId)
      recentPlayedVideoIds.addLast(videoId)
      while (recentPlayedVideoIds.size > 25) {
        recentPlayedVideoIds.removeFirst()
      }
    }
  }

  private fun maybePrefetchHostAutoplaySuggestion(snap: RoomSnapshot) {
    val hostServer = localServer?.server ?: return
    if (_uiState.value.role != DeviceRole.HOST) return
    val activeTrack = snap.currentTrack
    if (activeTrack == null || !snap.autoplayEnabled || snap.queue.isNotEmpty()) {
      autoplayFetchJob?.cancel()
      lastAutoplaySeedRequested = null
      return
    }
    if (snap.autoplaySuggestion != null) return
    if (lastAutoplaySeedRequested == activeTrack.videoId && autoplayFetchJob?.isActive == true) {
      return
    }

    val seedId = activeTrack.videoId
    lastAutoplaySeedRequested = seedId
    autoplayFetchJob?.cancel()
    autoplayFetchJob =
      viewModelScope.launch {
        val excluded = recentPlayedVideoIds.toSet()
        val suggestion = ytMusicRepo.fetchUpNextSuggestion(seedId, excluded).getOrNull()
        val hostName = _uiState.value.displayName.ifBlank { "Host" }
        hostServer.setAutoplaySuggestionDirectly(
          seedVideoId = seedId,
          suggestion = suggestion,
          hostName = hostName,
        )
      }
  }

  private fun advanceHostTrackOrAutoplay(snap: RoomSnapshot, seedVideoId: String) {
    // Queue always takes strict priority over Autoplay suggestions
    if (snap.queue.isNotEmpty()) {
      wsClient.sendNextTrack()
      return
    }
    if (!snap.autoplayEnabled) return
    if (snap.autoplaySuggestion != null) {
      wsClient.sendNextTrack()
      return
    }

    val hostServer = localServer?.server ?: return
    val hostName = _uiState.value.displayName.ifBlank { "Host" }
    viewModelScope.launch {
      _uiState.update { it.copy(statusBanner = "Finding YouTube Autoplay track...") }
      val suggestion =
        ytMusicRepo.fetchUpNextSuggestion(seedVideoId, recentPlayedVideoIds.toSet()).getOrNull()
      val latestSnap = hostServer.snapshot.value
      // Re-check invariants: queue still wins if someone added tracks while we fetched
      if (latestSnap.queue.isNotEmpty()) {
        wsClient.sendNextTrack()
        return@launch
      }
      if (latestSnap.currentTrack?.videoId == seedVideoId && suggestion != null && latestSnap.autoplayEnabled) {
        hostServer.loadTrackDirectly(
          videoId = suggestion.videoId,
          title = suggestion.title,
          artist = suggestion.artist,
          durationSeconds = suggestion.durationSeconds,
          thumbnailUrl = suggestion.thumbnailUrl,
          submittedBy = "Autoplay · $hostName",
          isVideo = suggestion.isVideo,
        )
      } else {
        _uiState.update { it.copy(statusBanner = null) }
      }
    }
  }

  fun requestPreviousTrack() {
    if (_uiState.value.playerProgress.currentTimeSeconds > 4.0) {
      requestScheduledSeek(0.0)
    } else {
      wsClient.sendPrevTrack()
    }
  }

  fun clearQueue() {
    wsClient.sendClearQueue()
  }

  private fun handleIncomingLoadTrack(videoId: String) {
    lastHandledEndedVideoId = null
    lastHostSyncSentElapsedMs = 0L
    schedulerJob?.cancel()
    driftCorrectionJob?.cancel()
    _uiState.update { it.copy(activeCountdown = null) }
    if (!_uiState.value.isAudioUnlocked) {
      pendingPrimeVideoId = videoId
      youTubeBridge.cuePreview(videoId)
      return
    }
    startLocalPrime(videoId)
  }

  private fun startLocalPrime(videoId: String) {
    _uiState.update { it.copy(isPrimingLocal = true) }
    youTubeBridge.primeVideo(videoId)
  }

  fun requestScheduledPlay(positionSeconds: Double? = null) {
    val targetPos = positionSeconds ?: _uiState.value.playerProgress.currentTimeSeconds
    issueScheduleRequest(ScheduledActionType.PLAY, targetPos)
  }

  fun requestScheduledPause() {
    val targetPos = _uiState.value.playerProgress.currentTimeSeconds
    issueScheduleRequest(ScheduledActionType.PAUSE, targetPos)
  }

  fun requestScheduledSeek(targetSeconds: Double) {
    val wasPlaying = _uiState.value.roomSnapshot?.currentTrack?.isPlaying == true
    val action = if (wasPlaying) ScheduledActionType.PLAY else ScheduledActionType.PAUSE
    issueScheduleRequest(action, targetSeconds.coerceAtLeast(0.0))
  }

  fun forceScheduleAnyway() {
    val track = _uiState.value.roomSnapshot?.currentTrack ?: return
    val pos = _uiState.value.playerProgress.currentTimeSeconds
    issueScheduleRequest(
      action = ScheduledActionType.PLAY,
      targetPositionSeconds = if (track.isPlaying) pos else 0.0,
    )
  }

  private fun issueScheduleRequest(
    action: ScheduledActionType,
    targetPositionSeconds: Double,
  ) {
    val snapshot = _uiState.value.roomSnapshot
    if (snapshot?.currentTrack == null) {
      _uiState.update { it.copy(errorMessage = "Load or search a track first before scheduling playback.") }
      return
    }
    val explicitTargetTime =
      if (_uiState.value.role == DeviceRole.HOST) {
        wsClient.syncedNow() + (snapshot.delaySeconds * 1000.0).toLong()
      } else {
        null
      }
    wsClient.sendRequestSchedule(
      action = action,
      targetPositionSeconds = targetPositionSeconds,
      explicitTargetExecutionTime = explicitTargetTime,
    )
  }

  fun setLeadDelaySeconds(delaySeconds: Double) {
    if (_uiState.value.role != DeviceRole.HOST) return
    val stepped = (round(delaySeconds * 2.0) / 2.0).coerceIn(1.0, 15.0)
    wsClient.sendUpdateDelay(stepped)
  }

  fun adjustManualOffsetMs(deltaMs: Long) {
    _uiState.update { state ->
      state.copy(manualOffsetMs = (state.manualOffsetMs + deltaMs).coerceIn(-500L, 500L))
    }
  }

  fun resetManualOffsetMs() {
    _uiState.update { it.copy(manualOffsetMs = 0L) }
  }

  fun setScreenSaverVisibilitySeconds(seconds: Int) {
    _uiState.update { it.copy(screenSaverVisibilitySeconds = seconds.coerceIn(2, 30)) }
  }

  fun setScreenSaverActive(active: Boolean) {
    if (!active) screenSaverFeedbackJob?.cancel()
    _uiState.update {
      it.copy(
        isScreenSaverActive = active,
        screenSaverFeedbackLabel = if (active) it.screenSaverFeedbackLabel else null,
      )
    }
  }

  fun triggerScreenSaverVolumeAction(isNext: Boolean) {
    val label =
      if (isNext) {
        playNextInQueue()
        "Next Track"
      } else {
        val restarting = _uiState.value.playerProgress.currentTimeSeconds > 4.0
        requestPreviousTrack()
        if (restarting) "Restart Track" else "Previous Track"
      }
    screenSaverFeedbackJob?.cancel()
    _uiState.update { it.copy(screenSaverFeedbackLabel = label) }
    screenSaverFeedbackJob =
      viewModelScope.launch {
        delay(1600L)
        _uiState.update { it.copy(screenSaverFeedbackLabel = null) }
      }
  }

  fun triggerNtpResync() {
    wsClient.triggerManualNtpSync()
    _uiState.update { it.copy(statusBanner = "Running 5-ping NTP clock sync...") }
  }

  private fun scheduleAlarmExecution(cmd: ScheduledCommand) {
    schedulerJob?.cancel()
    driftCorrectionJob?.cancel()
    schedulerJob =
      viewModelScope.launch(Dispatchers.Main.immediate) {
        val initialLead =
          ((cmd.targetExecutionTime + _uiState.value.manualOffsetMs) - wsClient.syncedNow())
            .coerceAtLeast(1L)
        var preSeekDone = false

        while (isActive) {
          val effectiveTarget = cmd.targetExecutionTime + _uiState.value.manualOffsetMs
          val remaining = effectiveTarget - wsClient.syncedNow()

          _uiState.update {
            it.copy(
              activeCountdown =
                ActiveCountdownUi(
                  command = cmd,
                  remainingMs = remaining.coerceAtLeast(0L),
                  totalLeadMs = initialLead,
                  effectiveTargetTimeMs = effectiveTarget,
                )
            )
          }

          if (remaining <= 1200L && !preSeekDone && cmd.action == ScheduledActionType.PLAY) {
            preSeekDone = true
            youTubeBridge.preSeek(cmd.targetPositionSeconds)
          }

          if (remaining <= 16L) {
            if (remaining > 0L) {
              val fireNano = System.nanoTime() + (remaining * 1_000_000L)
              while (System.nanoTime() < fireNano && isActive) {
                // High-precision spin window (<= 16ms) for sub-millisecond aligned fire
              }
            }
            if (cmd.action == ScheduledActionType.PLAY) {
              lastHostSyncSentElapsedMs = 0L
              youTubeBridge.executePlay(cmd.targetPositionSeconds)
              startDriftCorrectionLoop(cmd, effectiveTarget)
            } else {
              youTubeBridge.executePause(cmd.targetPositionSeconds)
            }
            delay(850L)
            _uiState.update { it.copy(activeCountdown = null) }
            break
          }

          if (remaining > 30L) {
            delay((remaining - 20L).coerceAtMost(40L))
          } else {
            yield()
          }
        }
      }
  }

  private fun startDriftCorrectionLoop(cmd: ScheduledCommand, effectiveTargetMs: Long) {
    driftCorrectionJob?.cancel()
    driftCorrectionJob =
      viewModelScope.launch(Dispatchers.Main) {
        // Wait for initial decoder warmup, then check gently so buffered playback is never interrupted
        var firstCheck = true
        while (isActive) {
          delay(if (firstCheck) 2400L else 10_000L)
          val track = _uiState.value.roomSnapshot?.currentTrack
          if (track == null || track.videoId != cmd.videoId || !track.isPlaying) break
          val progress = youTubeBridge.progress.value
          // Skip correction if not actively playing or still buffering initial chunks
          if (progress.playerState != 1 || progress.loadedFraction < 0.04) {
            firstCheck = false
            continue
          }
          val sampleAgeSec =
            ((System.currentTimeMillis() - progress.timestampMs).coerceIn(0L, 400L)) / 1000.0
          val measuredPos = progress.currentTimeSeconds + sampleAgeSec
          val nowSynced = wsClient.syncedNow() - _uiState.value.manualOffsetMs
          val expectedPos =
            cmd.targetPositionSeconds + ((nowSynced - cmd.targetExecutionTime) / 1000.0)
          val driftMs = abs(measuredPos - expectedPos) * 1000.0
          val thresholdMs = if (firstCheck) 650.0 else 950.0
          if (driftMs > thresholdMs && expectedPos >= 0.0) {
            youTubeBridge.microReseek((expectedPos + 0.12).coerceAtLeast(0.0))
          }
          firstCheck = false
        }
      }
  }

  override fun onCleared() {
    super.onCleared()
    driftCorrectionJob?.cancel()
    hostSnapshotJob?.cancel()
    autoplayFetchJob?.cancel()
    SyncKeepAliveService.stop(getApplication())
    nsdDiscovery.stopDiscovery()
    nsdDiscovery.unregisterRoom()
    wsClient.disconnect()
    localServer?.server?.stop()
    jsSolver.destroy()
    webStreamExtractor.destroy()
  }
}
