package com.example.network

import com.example.sync.DeviceReadiness
import com.example.sync.DeviceRole
import com.example.sync.NtpSample
import com.example.sync.QueueItem
import com.example.sync.RoomMember
import com.example.sync.RoomSnapshot
import com.example.sync.ScheduledActionType
import com.example.sync.ScheduledCommand
import com.example.sync.TrackInfo
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject

sealed class ClientConnectionState {
  data object Disconnected : ClientConnectionState()
  data object Connecting : ClientConnectionState()
  data object Connected : ClientConnectionState()
  data class Error(val message: String) : ClientConnectionState()
}

data class LoadTrackEvent(
  val videoId: String,
  val submittedBy: String,
)

private data class ConnectionTarget(
  val hostIp: String,
  val wsPort: Int,
  val roomCode: String,
  val displayName: String,
  val role: DeviceRole,
  var isAudioUnlocked: Boolean,
)

class SyncWebSocketClient {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val okHttp =
    OkHttpClient.Builder()
      .pingInterval(15, TimeUnit.SECONDS)
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(0, TimeUnit.MILLISECONDS)
      .build()

  private var webSocket: WebSocket? = null
  private var ntpLoopJob: Job? = null
  private var reconnectJob: Job? = null
  private var joinReadyDeferred: CompletableDeferred<Unit>? = null

  @Volatile private var desiredTarget: ConnectionTarget? = null
  @Volatile private var intentionalDisconnect = true
  @Volatile private var reconnectAttempt = 0
  private val pendingOutbox = mutableListOf<String>()

  private val currentBurstSamples = mutableListOf<NtpSample>()
  private val pingSendNanoMap = ConcurrentHashMap<String, Long>()
  private val recentBestBursts = mutableListOf<Pair<Long, NtpSample>>() // (wallTimeMs, sample)
  private var currentBurstId: String = ""

  private val _connectionState =
    MutableStateFlow<ClientConnectionState>(ClientConnectionState.Disconnected)
  val connectionState: StateFlow<ClientConnectionState> = _connectionState.asStateFlow()

  private val _roomSnapshot = MutableStateFlow<RoomSnapshot?>(null)
  val roomSnapshot: StateFlow<RoomSnapshot?> = _roomSnapshot.asStateFlow()

  private val _clockOffsetMs = MutableStateFlow(0L)
  val clockOffsetMs: StateFlow<Long> = _clockOffsetMs.asStateFlow()

  private val _lastRttMs = MutableStateFlow(0L)
  val lastRttMs: StateFlow<Long> = _lastRttMs.asStateFlow()

  private val _lastSyncTimestampMs = MutableStateFlow(0L)
  val lastSyncTimestampMs: StateFlow<Long> = _lastSyncTimestampMs.asStateFlow()

  private val _loadTrackEvents = MutableSharedFlow<LoadTrackEvent>(extraBufferCapacity = 8)
  val loadTrackEvents: SharedFlow<LoadTrackEvent> = _loadTrackEvents.asSharedFlow()

  private val _scheduledCommands = MutableSharedFlow<ScheduledCommand>(extraBufferCapacity = 8)
  val scheduledCommands: SharedFlow<ScheduledCommand> = _scheduledCommands.asSharedFlow()

  private val _serverErrors = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val serverErrors: SharedFlow<String> = _serverErrors.asSharedFlow()

  val clientId: String = "ph-${UUID.randomUUID().toString().take(8)}"

  fun syncedNow(): Long = System.currentTimeMillis() + _clockOffsetMs.value

  fun connect(
    hostIp: String,
    wsPort: Int,
    roomCode: String,
    displayName: String,
    role: DeviceRole,
    isAudioUnlocked: Boolean,
  ): CompletableDeferred<Unit> {
    disconnect()
    intentionalDisconnect = false
    reconnectAttempt = 0
    val target =
      ConnectionTarget(
        hostIp = hostIp,
        wsPort = wsPort,
        roomCode = roomCode,
        displayName = displayName,
        role = role,
        isAudioUnlocked = isAudioUnlocked,
      )
    desiredTarget = target
    val deferred = CompletableDeferred<Unit>()
    joinReadyDeferred = deferred
    openSocket(target, deferred)
    return deferred
  }

  private fun openSocket(target: ConnectionTarget, deferred: CompletableDeferred<Unit>?) {
    if (intentionalDisconnect) return
    _connectionState.value = ClientConnectionState.Connecting
    val request = Request.Builder().url("ws://${target.hostIp}:${target.wsPort}").build()

    webSocket =
      okHttp.newWebSocket(
        request,
        object : WebSocketListener() {
          override fun onOpen(webSocket: WebSocket, response: Response) {
            reconnectAttempt = 0
            _connectionState.value = ClientConnectionState.Connected
            val joinPayload =
              JSONObject().apply {
                put("type", "JOIN_ROOM")
                put("clientId", clientId)
                put("displayName", target.displayName)
                put("role", target.role.name)
                put("roomCode", target.roomCode)
                put("isAudioUnlocked", target.isAudioUnlocked)
              }
            webSocket.send(joinPayload.toString())
            startNtpLoop()
          }

          override fun onMessage(webSocket: WebSocket, text: String) {
            handleServerMessage(text)
          }

          override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
            ntpLoopJob?.cancel()
            if (intentionalDisconnect) return
            if (deferred != null && !deferred.isCompleted) {
              val msg = t.message ?: "WebSocket connection failed"
              _connectionState.value = ClientConnectionState.Error(msg)
              deferred.completeExceptionally(t)
            } else {
              _connectionState.value = ClientConnectionState.Connecting
              scheduleReconnect()
            }
          }

          override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
            ntpLoopJob?.cancel()
            if (intentionalDisconnect) {
              _connectionState.value = ClientConnectionState.Disconnected
            } else {
              _connectionState.value = ClientConnectionState.Connecting
              scheduleReconnect()
            }
          }
        },
      )
  }

  private fun scheduleReconnect() {
    val target = desiredTarget ?: return
    if (intentionalDisconnect) return
    if (reconnectJob?.isActive == true) return
    reconnectJob =
      scope.launch {
        val delayMs = (700L * (1 shl reconnectAttempt.coerceAtMost(3))).coerceAtMost(4000L)
        reconnectAttempt++
        delay(delayMs)
        if (!intentionalDisconnect && desiredTarget == target) {
          runCatching { webSocket?.cancel() }
          webSocket = null
          openSocket(target, null)
        }
      }
  }

  fun disconnect() {
    intentionalDisconnect = true
    desiredTarget = null
    reconnectJob?.cancel()
    reconnectJob = null
    ntpLoopJob?.cancel()
    ntpLoopJob = null
    joinReadyDeferred?.cancel()
    joinReadyDeferred = null
    synchronized(pendingOutbox) { pendingOutbox.clear() }
    synchronized(recentBestBursts) { recentBestBursts.clear() }
    pingSendNanoMap.clear()
    runCatching { webSocket?.close(1000, "Leaving room") }
    webSocket = null
    _roomSnapshot.value = null
    _clockOffsetMs.value = 0L
    _lastRttMs.value = 0L
    _connectionState.value = ClientConnectionState.Disconnected
  }

  fun ensureConnected() {
    val target = desiredTarget ?: return
    if (intentionalDisconnect) return
    val state = _connectionState.value
    if (webSocket == null || state !is ClientConnectionState.Connected) {
      reconnectJob?.cancel()
      reconnectAttempt = 0
      runCatching { webSocket?.cancel() }
      webSocket = null
      openSocket(target, null)
    } else {
      triggerManualNtpSync()
    }
  }

  fun triggerManualNtpSync() {
    scope.launch { performNtpBurst() }
  }

  fun sendAudioUnlocked(unlocked: Boolean) {
    desiredTarget?.isAudioUnlocked = unlocked
    sendJson(
      JSONObject().apply {
        put("type", "AUDIO_UNLOCKED")
        put("unlocked", unlocked)
      }
    )
  }

  fun sendLoadTrack(
    videoId: String,
    submittedBy: String,
    title: String = "",
    artist: String = "",
    durationSeconds: Double = 0.0,
    thumbnailUrl: String = "",
    isVideo: Boolean = false,
  ) {
    sendJson(
      JSONObject().apply {
        put("type", "LOAD_TRACK")
        put("videoId", videoId)
        put("submittedBy", submittedBy)
        put("title", title)
        put("artist", artist)
        put("durationSeconds", durationSeconds)
        put("thumbnailUrl", thumbnailUrl)
        put("isVideo", isVideo)
      }
    )
  }

  fun sendEnqueueTracks(
    tracks: List<ResolvedTrack>,
    addedBy: String,
    playIfIdle: Boolean = true,
  ) {
    if (tracks.isEmpty()) return
    val arr =
      JSONArray().apply {
        tracks.forEach { t ->
          put(
            JSONObject().apply {
              put("queueItemId", UUID.randomUUID().toString())
              put("videoId", t.videoId)
              put("title", t.title)
              put("artist", t.artist)
              put("durationSeconds", t.durationSeconds)
              put("thumbnailUrl", t.thumbnailUrl)
              put("addedBy", addedBy)
              put("isVideo", t.isVideo)
            }
          )
        }
      }
    sendJson(
      JSONObject().apply {
        put("type", "ENQUEUE_TRACKS")
        put("items", arr)
        put("playIfIdle", playIfIdle)
      }
    )
  }

  fun sendPlayQueueItem(queueItemId: String) {
    sendJson(
      JSONObject().apply {
        put("type", "PLAY_QUEUE_ITEM")
        put("queueItemId", queueItemId)
      }
    )
  }

  fun sendMoveQueueItem(queueItemId: String, toIndex: Int) {
    sendJson(
      JSONObject().apply {
        put("type", "MOVE_QUEUE_ITEM")
        put("queueItemId", queueItemId)
        put("toIndex", toIndex)
      }
    )
  }

  fun sendRemoveQueueItem(queueItemId: String) {
    sendJson(
      JSONObject().apply {
        put("type", "REMOVE_QUEUE_ITEM")
        put("queueItemId", queueItemId)
      }
    )
  }

  fun sendNextTrack() {
    sendJson(JSONObject().apply { put("type", "NEXT_TRACK") })
  }

  fun sendPrevTrack() {
    sendJson(JSONObject().apply { put("type", "PREV_TRACK") })
  }

  fun sendClearQueue() {
    sendJson(JSONObject().apply { put("type", "CLEAR_QUEUE") })
  }

  fun sendDeviceReady(videoId: String, title: String, durationSeconds: Double) {
    sendJson(
      JSONObject().apply {
        put("type", "DEVICE_READY")
        put("videoId", videoId)
        put("title", title)
        put("durationSeconds", durationSeconds)
      }
    )
  }

  fun sendTrackMetadata(
    videoId: String,
    title: String,
    artist: String = "",
    durationSeconds: Double = 0.0,
    thumbnailUrl: String = "",
  ) {
    sendJson(
      JSONObject().apply {
        put("type", "TRACK_METADATA")
        put("videoId", videoId)
        put("title", title)
        put("artist", artist)
        put("durationSeconds", durationSeconds)
        put("thumbnailUrl", thumbnailUrl)
      }
    )
  }

  fun sendUpdateDelay(delaySeconds: Double) {
    sendJson(
      JSONObject().apply {
        put("type", "UPDATE_DELAY")
        put("delaySeconds", delaySeconds)
      }
    )
  }

  fun sendSetAutoplay(enabled: Boolean) {
    sendJson(
      JSONObject().apply {
        put("type", "SET_AUTOPLAY")
        put("enabled", enabled)
      }
    )
  }

  fun sendRequestSchedule(
    action: ScheduledActionType,
    targetPositionSeconds: Double,
    explicitTargetExecutionTime: Long? = null,
  ) {
    sendJson(
      JSONObject().apply {
        put("type", "REQUEST_SCHEDULE")
        put("action", action.name)
        put("targetPositionSeconds", targetPositionSeconds)
        if (explicitTargetExecutionTime != null) {
          put("targetExecutionTime", explicitTargetExecutionTime)
        }
      }
    )
  }

  fun sendHostPlaybackSync(
    videoId: String,
    positionSeconds: Double,
    measuredAtServerMs: Long,
    playerState: Int,
  ) {
    sendJson(
      JSONObject().apply {
        put("type", "HOST_PLAYBACK_SYNC")
        put("videoId", videoId)
        put("positionSeconds", positionSeconds)
        put("measuredAtServerMs", measuredAtServerMs)
        put("playerState", playerState)
      }
    )
  }

  private fun startNtpLoop() {
    ntpLoopJob?.cancel()
    ntpLoopJob =
      scope.launch {
        while (isActive && !intentionalDisconnect) {
          performNtpBurst()
          delay(15_000L)
        }
      }
  }

  private suspend fun performNtpBurst() {
    val burstId = UUID.randomUUID().toString().take(6)
    synchronized(currentBurstSamples) {
      currentBurstId = burstId
      currentBurstSamples.clear()
    }
    pingSendNanoMap.clear()
    repeat(5) { idx ->
      val ws = webSocket ?: return
      val pId = "$burstId-$idx"
      pingSendNanoMap[pId] = System.nanoTime()
      val ping =
        JSONObject().apply {
          put("type", "PING")
          put("pingId", pId)
          put("clientSendTime", System.currentTimeMillis())
        }
      ws.send(ping.toString())
      delay(40L)
    }
  }

  private fun handleServerMessage(raw: String) {
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
    when (json.optString("type")) {
      "JOIN_ACK" -> {
        joinReadyDeferred?.complete(Unit)
        flushOutbox()
      }
      "PONG" -> {
        val nowNano = System.nanoTime()
        val t4 = System.currentTimeMillis()
        val pingId = json.optString("pingId")
        val t1 = json.optLong("clientSendTime")
        val t2 = json.optLong("serverReceiveTime")
        val t3 = json.optLong("serverSendTime")
        val sendNano = pingSendNanoMap.remove(pingId)
        val serverProcMs = (t3 - t2).coerceAtLeast(0L)
        val rtt =
          if (sendNano != null) {
            (((nowNano - sendNano) / 1_000_000L) - serverProcMs).coerceAtLeast(0L)
          } else {
            ((t4 - t1) - serverProcMs).coerceAtLeast(0L)
          }
        val offset = (((t2 - t1) + (t3 - t4)) / 2.0).let { kotlin.math.round(it).toLong() }

        val chosenSample =
          synchronized(currentBurstSamples) {
            if (!pingId.startsWith(currentBurstId)) return
            currentBurstSamples.add(NtpSample(rttMs = rtt, offsetMs = offset))
            val burstBest = currentBurstSamples.minByOrNull { it.rttMs } ?: return
            synchronized(recentBestBursts) {
              recentBestBursts.removeAll { (t4 - it.first) > 60_000L }
              recentBestBursts.add(t4 to burstBest)
              if (recentBestBursts.size > 6) recentBestBursts.removeAt(0)
              // Prefer the lowest-RTT sample across recent bursts to avoid Wi-Fi spike jitter
              recentBestBursts.minByOrNull { it.second.rttMs }?.second ?: burstBest
            }
          }

        _clockOffsetMs.value = chosenSample.offsetMs
        _lastRttMs.value = chosenSample.rttMs
        _lastSyncTimestampMs.value = t4
        sendJson(
          JSONObject().apply {
            put("type", "SYNC_STATUS")
            put("clockOffsetMs", chosenSample.offsetMs)
            put("rttMs", chosenSample.rttMs)
          }
        )
      }
      "LOAD_TRACK" -> {
        val videoId = json.optString("videoId")
        val submittedBy = json.optString("submittedBy")
        if (videoId.isNotBlank()) {
          _loadTrackEvents.tryEmit(LoadTrackEvent(videoId = videoId, submittedBy = submittedBy))
        }
      }
      "SCHEDULE_ACTION" -> {
        val cmd =
          ScheduledCommand(
            commandId = json.optString("commandId"),
            action =
              if (json.optString("action") == "PAUSE") ScheduledActionType.PAUSE
              else ScheduledActionType.PLAY,
            targetExecutionTime = json.optLong("targetExecutionTime"),
            targetPositionSeconds = json.optDouble("targetPositionSeconds", 0.0),
            videoId = json.optString("videoId"),
            issuedBy = json.optString("issuedBy"),
          )
        _scheduledCommands.tryEmit(cmd)
      }
      "ROOM_STATE" -> {
        _roomSnapshot.value = parseRoomSnapshot(json)
      }
      "ERROR" -> {
        val msg = json.optString("message")
        if (msg.isNotBlank()) {
          _serverErrors.tryEmit(msg)
        }
      }
    }
  }

  private fun flushOutbox() {
    val ws = webSocket ?: return
    val toSend =
      synchronized(pendingOutbox) {
        if (pendingOutbox.isEmpty()) return
        val copy = pendingOutbox.toList()
        pendingOutbox.clear()
        copy
      }
    toSend.forEach { msg ->
      if (!ws.send(msg)) {
        synchronized(pendingOutbox) { pendingOutbox.add(msg) }
      }
    }
  }

  private fun parseRoomSnapshot(json: JSONObject): RoomSnapshot {
    val membersArray = json.optJSONArray("members")
    val members = buildList {
      if (membersArray != null) {
        for (i in 0 until membersArray.length()) {
          val m = membersArray.getJSONObject(i)
          val role =
            if (m.optString("role") == "HOST") DeviceRole.HOST else DeviceRole.GUEST
          val readiness =
            when (m.optString("readiness")) {
              "READY" -> DeviceReadiness.READY
              "BUFFERING" -> DeviceReadiness.BUFFERING
              "ERROR" -> DeviceReadiness.ERROR
              else -> DeviceReadiness.LOCKED
            }
          add(
            RoomMember(
              id = m.optString("id"),
              displayName = m.optString("displayName"),
              role = role,
              clockOffsetMs = m.optLong("clockOffsetMs"),
              rttMs = m.optLong("rttMs"),
              readiness = readiness,
              isAudioUnlocked = m.optBoolean("isAudioUnlocked"),
            )
          )
        }
      }
    }

    val queueArray = json.optJSONArray("queue")
    val queue = buildList {
      if (queueArray != null) {
        for (i in 0 until queueArray.length()) {
          val q = queueArray.getJSONObject(i)
          val vid = q.optString("videoId")
          add(
            QueueItem(
              queueItemId = q.optString("queueItemId"),
              videoId = vid,
              title = q.optString("title"),
              artist = q.optString("artist"),
              durationSeconds = q.optDouble("durationSeconds", 0.0),
              thumbnailUrl =
                q.optString("thumbnailUrl")
                  .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
              addedBy = q.optString("addedBy"),
              isVideo = q.optBoolean("isVideo", false),
            )
          )
        }
      }
    }

    val trackObj = json.optJSONObject("currentTrack")
    val track =
      trackObj?.let { t ->
        val vid = t.optString("videoId")
        TrackInfo(
          videoId = vid,
          title = t.optString("title"),
          artist = t.optString("artist"),
          thumbnailUrl =
            t.optString("thumbnailUrl")
              .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
          submittedBy = t.optString("submittedBy"),
          durationSeconds = t.optDouble("durationSeconds", 0.0),
          isPlaying = t.isPlayingValue(),
          lastKnownPositionSeconds = t.optDouble("lastKnownPositionSeconds", 0.0),
          isVideo = t.optBoolean("isVideo", false),
        )
      }

    val schedObj = json.optJSONObject("activeSchedule")
    val sched =
      schedObj?.let { s ->
        ScheduledCommand(
          commandId = s.optString("commandId"),
          action =
            if (s.optString("action") == "PAUSE") ScheduledActionType.PAUSE
            else ScheduledActionType.PLAY,
          targetExecutionTime = s.optLong("targetExecutionTime"),
          targetPositionSeconds = s.optDouble("targetPositionSeconds", 0.0),
          videoId = s.optString("videoId"),
          issuedBy = s.optString("issuedBy"),
        )
      }

    val autoplayEnabled = json.optBoolean("autoplayEnabled", true)
    val sugObj = json.optJSONObject("autoplaySuggestion")
    val autoplaySuggestion =
      sugObj?.let { q ->
        val vid = q.optString("videoId")
        if (vid.isBlank()) null
        else {
          QueueItem(
            queueItemId = q.optString("queueItemId").ifBlank { "autoplay-$vid" },
            videoId = vid,
            title = q.optString("title"),
            artist = q.optString("artist"),
            durationSeconds = q.optDouble("durationSeconds", 0.0),
            thumbnailUrl =
              q.optString("thumbnailUrl")
                .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
            addedBy = q.optString("addedBy"),
            isVideo = q.optBoolean("isVideo", false),
          )
        }
      }

    return RoomSnapshot(
      roomCode = json.optString("roomCode"),
      delaySeconds = json.optDouble("delaySeconds", 5.0),
      members = members,
      currentTrack = track,
      queue = queue,
      activeSchedule = sched,
      autoScheduleConsumedForTrack = json.optBoolean("autoScheduleConsumedForTrack", false),
      autoplayEnabled = autoplayEnabled,
      autoplaySuggestion = autoplaySuggestion,
    )
  }

  private fun JSONObject.isPlayingValue(): Boolean = optBoolean("isPlaying", false)

  private fun sendJson(json: JSONObject) {
    val raw = json.toString()
    val ws = webSocket
    if (ws == null || !ws.send(raw)) {
      if (!intentionalDisconnect && desiredTarget != null) {
        synchronized(pendingOutbox) {
          if (pendingOutbox.size < 32) {
            pendingOutbox.add(raw)
          }
        }
        scheduleReconnect()
      }
    }
  }
}
