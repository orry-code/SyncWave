package com.example.network

import com.example.sync.DeviceReadiness
import com.example.sync.DeviceRole
import com.example.sync.QueueItem
import com.example.sync.RoomMember
import com.example.sync.RoomSnapshot
import com.example.sync.ScheduledActionType
import com.example.sync.ScheduledCommand
import com.example.sync.TrackInfo
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.java_websocket.WebSocket
import org.java_websocket.handshake.ClientHandshake
import org.java_websocket.server.WebSocketServer
import org.json.JSONArray
import org.json.JSONObject

class SyncRoomServer(
  val roomCode: String,
  val wsPort: Int,
  val httpPort: Int,
) {
  private val members = ConcurrentHashMap<WebSocket, RoomMember>()
  private val queue = mutableListOf<QueueItem>()
  private val trackHistory = mutableListOf<TrackInfo>()
  private var delaySeconds: Double = 5.0
  private var currentTrack: TrackInfo? = null
  private var activeSchedule: ScheduledCommand? = null
  private var autoScheduleConsumedForTrack: Boolean = false
  private var autoplayEnabled: Boolean = true
  private var autoplaySuggestion: QueueItem? = null
  private var autoplaySuggestionSeedVideoId: String? = null

  private val _snapshot =
    MutableStateFlow(
      RoomSnapshot(
        roomCode = roomCode,
        delaySeconds = delaySeconds,
        members = emptyList(),
        currentTrack = null,
        queue = emptyList(),
        activeSchedule = null,
      )
    )
  val snapshot: StateFlow<RoomSnapshot> = _snapshot.asStateFlow()

  private val running = AtomicBoolean(false)
  private val serverReadyDeferred = CompletableDeferred<Unit>()
  private var httpServerSocket: ServerSocket? = null
  private var httpThread: Thread? = null

  private val wsServer =
    object : WebSocketServer(InetSocketAddress("0.0.0.0", wsPort)) {
      override fun onOpen(conn: WebSocket, handshake: ClientHandshake) = Unit

      override fun onClose(conn: WebSocket, code: Int, reason: String, remote: Boolean) {
        synchronized(this@SyncRoomServer) {
          val removed = members.remove(conn)
          if (removed != null) {
            broadcastRoomStateLocked()
          }
        }
      }

      override fun onMessage(conn: WebSocket, message: String) {
        handleIncomingMessage(conn, message)
      }

      override fun onError(conn: WebSocket?, ex: Exception) {
        if (conn == null && !serverReadyDeferred.isCompleted) {
          serverReadyDeferred.completeExceptionally(ex)
        }
        if (conn != null) {
          synchronized(this@SyncRoomServer) {
            val removed = members.remove(conn)
            if (removed != null) {
              broadcastRoomStateLocked()
            }
          }
        }
      }

      override fun onStart() {
        isReuseAddr = true
        if (!serverReadyDeferred.isCompleted) {
          serverReadyDeferred.complete(Unit)
        }
      }
    }.apply {
      isReuseAddr = true
      connectionLostTimeout = 90
    }

  @Synchronized
  fun enqueueTracksDirectly(
    tracks: List<ResolvedTrack>,
    addedBy: String,
    playIfIdle: Boolean = true,
  ) {
    if (tracks.isEmpty()) return
    val parsedItems =
      tracks.map { t ->
        QueueItem(
          queueItemId = UUID.randomUUID().toString(),
          videoId = t.videoId,
          title = t.title.ifBlank { t.videoId },
          artist = t.artist,
          durationSeconds = t.durationSeconds,
          thumbnailUrl = t.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${t.videoId}/hqdefault.jpg" },
          addedBy = addedBy,
          isVideo = t.isVideo,
        )
      }
    if (playIfIdle && currentTrack == null) {
      val first = parsedItems.first()
      if (parsedItems.size > 1) {
        queue.addAll(parsedItems.drop(1))
      }
      loadTrackNowLocked(
        videoId = first.videoId,
        title = first.title,
        artist = first.artist,
        durationSeconds = first.durationSeconds,
        thumbnailUrl = first.thumbnailUrl,
        submittedBy = first.addedBy,
        isVideo = first.isVideo,
      )
    } else {
      queue.addAll(parsedItems)
      if (queue.isNotEmpty()) {
        autoplaySuggestion = null
        autoplaySuggestionSeedVideoId = null
      }
      broadcastRoomStateLocked()
    }
  }

  @Synchronized
  fun setAutoplayEnabledDirectly(enabled: Boolean) {
    autoplayEnabled = enabled
    if (!enabled) {
      autoplaySuggestion = null
      autoplaySuggestionSeedVideoId = null
    }
    broadcastRoomStateLocked()
  }

  @Synchronized
  fun setAutoplaySuggestionDirectly(
    seedVideoId: String,
    suggestion: ResolvedTrack?,
    hostName: String,
  ) {
    val activeTrack = currentTrack
    if (!autoplayEnabled || queue.isNotEmpty() || activeTrack == null || activeTrack.videoId != seedVideoId) {
      return
    }
    autoplaySuggestionSeedVideoId = seedVideoId
    autoplaySuggestion =
      suggestion?.let { s ->
        QueueItem(
          queueItemId = "autoplay-${s.videoId}",
          videoId = s.videoId,
          title = s.title.ifBlank { s.videoId },
          artist = s.artist,
          durationSeconds = s.durationSeconds,
          thumbnailUrl = s.thumbnailUrl.ifBlank { "https://i.ytimg.com/vi/${s.videoId}/hqdefault.jpg" },
          addedBy = "Autoplay · $hostName",
          isVideo = s.isVideo,
        )
      }
    broadcastRoomStateLocked()
  }

  @Synchronized
  fun loadTrackDirectly(
    videoId: String,
    title: String,
    artist: String,
    durationSeconds: Double,
    thumbnailUrl: String,
    submittedBy: String,
    isVideo: Boolean,
  ) {
    loadTrackNowLocked(
      videoId = videoId,
      title = title,
      artist = artist,
      durationSeconds = durationSeconds,
      thumbnailUrl = thumbnailUrl,
      submittedBy = submittedBy,
      isVideo = isVideo,
    )
  }

  suspend fun startAndAwaitReady() {
    if (running.compareAndSet(false, true)) {
      wsServer.start()
      startHttpServer()
    }
    serverReadyDeferred.await()
  }

  fun start() {
    if (!running.compareAndSet(false, true)) return
    wsServer.start()
    startHttpServer()
  }

  fun stop() {
    if (!running.compareAndSet(true, false)) return
    if (!serverReadyDeferred.isCompleted) {
      serverReadyDeferred.cancel()
    }
    runCatching { wsServer.stop(500) }
    runCatching { httpServerSocket?.close() }
    httpThread?.interrupt()
  }

  private fun startHttpServer() {
    httpThread =
      Thread {
        try {
          val server = ServerSocket(httpPort)
          server.reuseAddress = true
          httpServerSocket = server
          val html = WebClientHtml.buildHtml(roomCode = roomCode, wsPort = wsPort)
          val htmlBytes = html.toByteArray(StandardCharsets.UTF_8)
          while (running.get() && !server.isClosed) {
            val socket = server.accept()
            Thread {
              socket.use { s ->
                runCatching {
                  val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                  var line = reader.readLine()
                  while (!line.isNullOrEmpty()) {
                    line = reader.readLine()
                  }
                  val out = s.getOutputStream()
                  val header =
                    "HTTP/1.1 200 OK\r\n" +
                      "Content-Type: text/html; charset=utf-8\r\n" +
                      "Content-Length: ${htmlBytes.size}\r\n" +
                      "Connection: close\r\n\r\n"
                  out.write(header.toByteArray(StandardCharsets.UTF_8))
                  out.write(htmlBytes)
                  out.flush()
                }
              }
            }.start()
          }
        } catch (_: Exception) {
          // Server stopped
        }
      }.apply {
        name = "SyncWaveHttpServer"
        isDaemon = true
        start()
      }
  }

  @Synchronized
  private fun handleIncomingMessage(conn: WebSocket, raw: String) {
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return
    when (json.optString("type")) {
      "PING" -> {
        val serverReceiveTime = System.currentTimeMillis()
        val pong =
          JSONObject().apply {
            put("type", "PONG")
            put("pingId", json.optString("pingId"))
            put("clientSendTime", json.optLong("clientSendTime"))
            put("serverReceiveTime", serverReceiveTime)
            put("serverSendTime", System.currentTimeMillis())
          }
        sendSafe(conn, pong.toString())
      }
      "JOIN_ROOM" -> {
        val requestedCode = json.optString("roomCode", roomCode).uppercase()
        if (requestedCode.isNotBlank() && requestedCode != roomCode) {
          val err =
            JSONObject().apply {
              put("type", "ERROR")
              put("message", "Room code $requestedCode does not match host room $roomCode")
            }
          sendSafe(conn, err.toString())
          return
        }
        val clientId = json.optString("clientId").ifBlank { UUID.randomUUID().toString() }
        val displayName = json.optString("displayName").ifBlank { "Listener" }
        val role =
          if (json.optString("role") == "HOST") DeviceRole.HOST else DeviceRole.GUEST
        val unlocked = json.optBoolean("isAudioUnlocked", false)
        // Clean up stale socket entries for the same clientId when reconnecting
        members.entries.removeIf { (ws, existing) ->
          ws != conn && existing.id == clientId
        }
        val initialReadiness =
          when {
            !unlocked -> DeviceReadiness.LOCKED
            currentTrack != null -> DeviceReadiness.BUFFERING
            else -> DeviceReadiness.READY
          }
        members[conn] =
          RoomMember(
            id = clientId,
            displayName = displayName,
            role = role,
            readiness = initialReadiness,
            isAudioUnlocked = unlocked,
          )
        val ack =
          JSONObject().apply {
            put("type", "JOIN_ACK")
            put("clientId", clientId)
            put("roomCode", roomCode)
          }
        sendSafe(conn, ack.toString())
        currentTrack?.let { track ->
          val loadMsg =
            JSONObject().apply {
              put("type", "LOAD_TRACK")
              put("videoId", track.videoId)
              put("submittedBy", track.submittedBy)
              put("title", track.title)
              put("artist", track.artist)
              put("thumbnailUrl", track.thumbnailUrl)
              put("isVideo", track.isVideo)
            }
          sendSafe(conn, loadMsg.toString())
        }
        broadcastRoomStateLocked()
      }
      "SYNC_STATUS" -> {
        val current = members[conn] ?: return
        members[conn] =
          current.copy(
            clockOffsetMs = json.optLong("clockOffsetMs", current.clockOffsetMs),
            rttMs = json.optLong("rttMs", current.rttMs),
          )
        broadcastRoomStateLocked()
      }
      "AUDIO_UNLOCKED" -> {
        val current = members[conn] ?: return
        val unlocked = json.optBoolean("unlocked", true)
        val nextReadiness =
          when {
            !unlocked -> DeviceReadiness.LOCKED
            currentTrack != null && current.readiness == DeviceReadiness.LOCKED ->
              DeviceReadiness.BUFFERING
            currentTrack == null -> DeviceReadiness.READY
            else -> current.readiness
          }
        members[conn] = current.copy(isAudioUnlocked = unlocked, readiness = nextReadiness)
        broadcastRoomStateLocked()
      }
      "LOAD_TRACK" -> {
        val videoId = json.optString("videoId").trim()
        if (videoId.isEmpty()) return
        val submittedBy =
          json.optString("submittedBy").ifBlank { members[conn]?.displayName ?: "Member" }
        val title = json.optString("title").ifBlank { "Loading $videoId..." }
        val artist = json.optString("artist")
        val duration = json.optDouble("durationSeconds", 0.0)
        val thumb =
          json.optString("thumbnailUrl")
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        val isVideo = json.optBoolean("isVideo", false)
        loadTrackNowLocked(
          videoId = videoId,
          title = title,
          artist = artist,
          durationSeconds = duration,
          thumbnailUrl = thumb,
          submittedBy = submittedBy,
          isVideo = isVideo,
        )
      }
      "ENQUEUE_TRACKS" -> {
        val itemsArr = json.optJSONArray("items") ?: return
        if (itemsArr.length() == 0) return
        val defaultAddedBy = members[conn]?.displayName ?: "Member"
        val parsedItems = mutableListOf<QueueItem>()
        for (i in 0 until itemsArr.length()) {
          val obj = itemsArr.optJSONObject(i) ?: continue
          val vid = obj.optString("videoId").trim()
          if (vid.isEmpty()) continue
          parsedItems.add(
            QueueItem(
              queueItemId = obj.optString("queueItemId").ifBlank { UUID.randomUUID().toString() },
              videoId = vid,
              title = obj.optString("title").ifBlank { vid },
              artist = obj.optString("artist"),
              durationSeconds = obj.optDouble("durationSeconds", 0.0),
              thumbnailUrl =
                obj.optString("thumbnailUrl")
                  .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
              addedBy = obj.optString("addedBy").ifBlank { defaultAddedBy },
              isVideo = obj.optBoolean("isVideo", false),
            )
          )
        }
        if (parsedItems.isEmpty()) return
        val playIfIdle = json.optBoolean("playIfIdle", true)
        if (playIfIdle && currentTrack == null) {
          val first = parsedItems.first()
          if (parsedItems.size > 1) {
            queue.addAll(parsedItems.drop(1))
          }
          loadTrackNowLocked(
            videoId = first.videoId,
            title = first.title,
            artist = first.artist,
            durationSeconds = first.durationSeconds,
            thumbnailUrl = first.thumbnailUrl,
            submittedBy = first.addedBy,
            isVideo = first.isVideo,
          )
        } else {
          queue.addAll(parsedItems)
          if (queue.isNotEmpty()) {
            autoplaySuggestion = null
            autoplaySuggestionSeedVideoId = null
          }
          broadcastRoomStateLocked()
        }
      }
      "PLAY_QUEUE_ITEM" -> {
        val itemId = json.optString("queueItemId")
        val idx = queue.indexOfFirst { it.queueItemId == itemId }
        if (idx >= 0) {
          val selected = queue.removeAt(idx)
          loadTrackNowLocked(
            videoId = selected.videoId,
            title = selected.title,
            artist = selected.artist,
            durationSeconds = selected.durationSeconds,
            thumbnailUrl = selected.thumbnailUrl,
            submittedBy = selected.addedBy,
            isVideo = selected.isVideo,
          )
        }
      }
      "MOVE_QUEUE_ITEM" -> {
        val itemId = json.optString("queueItemId")
        val fromIdx = queue.indexOfFirst { it.queueItemId == itemId }
        if (fromIdx < 0) return
        val toIdx =
          if (json.has("toIndex")) {
            json.optInt("toIndex", fromIdx)
          } else {
            fromIdx + json.optInt("delta", 0)
          }.coerceIn(0, queue.lastIndex)
        if (toIdx != fromIdx) {
          val item = queue.removeAt(fromIdx)
          queue.add(toIdx, item)
          broadcastRoomStateLocked()
        }
      }
      "REMOVE_QUEUE_ITEM" -> {
        val itemId = json.optString("queueItemId")
        val removed = queue.removeAll { it.queueItemId == itemId }
        if (removed) {
          broadcastRoomStateLocked()
        }
      }
      "NEXT_TRACK" -> {
        if (queue.isNotEmpty()) {
          val next = queue.removeAt(0)
          loadTrackNowLocked(
            videoId = next.videoId,
            title = next.title,
            artist = next.artist,
            durationSeconds = next.durationSeconds,
            thumbnailUrl = next.thumbnailUrl,
            submittedBy = next.addedBy,
            isVideo = next.isVideo,
          )
        } else if (autoplayEnabled && autoplaySuggestion != null) {
          val suggested = autoplaySuggestion!!
          loadTrackNowLocked(
            videoId = suggested.videoId,
            title = suggested.title,
            artist = suggested.artist,
            durationSeconds = suggested.durationSeconds,
            thumbnailUrl = suggested.thumbnailUrl,
            submittedBy = suggested.addedBy.ifBlank { "YouTube Autoplay" },
            isVideo = suggested.isVideo,
          )
        }
      }
      "PREV_TRACK" -> {
        if (trackHistory.isNotEmpty()) {
          val prev = trackHistory.removeAt(trackHistory.lastIndex)
          currentTrack?.let { curr ->
            queue.add(
              0,
              QueueItem(
                queueItemId = UUID.randomUUID().toString(),
                videoId = curr.videoId,
                title = curr.title,
                artist = curr.artist,
                durationSeconds = curr.durationSeconds,
                thumbnailUrl = curr.thumbnailUrl,
                addedBy = curr.submittedBy,
                isVideo = curr.isVideo,
              ),
            )
          }
          loadTrackNowLocked(
            videoId = prev.videoId,
            title = prev.title,
            artist = prev.artist,
            durationSeconds = prev.durationSeconds,
            thumbnailUrl = prev.thumbnailUrl,
            submittedBy = prev.submittedBy,
            isVideo = prev.isVideo,
            pushToHistory = false,
          )
        }
      }
      "CLEAR_QUEUE" -> {
        if (queue.isNotEmpty()) {
          queue.clear()
          broadcastRoomStateLocked()
        }
      }
      "DEVICE_READY" -> {
        val current = members[conn] ?: return
        val videoId = json.optString("videoId")
        val track = currentTrack
        if (track == null || (videoId.isNotBlank() && videoId != track.videoId)) return
        val title = json.optString("title")
        val duration = json.optDouble("durationSeconds", 0.0)
        val shouldReplaceTitle =
          title.isNotBlank() &&
            title != track.videoId &&
            (track.title.startsWith("Loading ") || track.title == track.videoId)
        if (shouldReplaceTitle || (duration > 0.0 && track.durationSeconds <= 0.0)) {
          currentTrack =
            track.copy(
              title = if (shouldReplaceTitle) title else track.title,
              durationSeconds = if (duration > 0.0) duration else track.durationSeconds,
            )
        }
        members[conn] = current.copy(readiness = DeviceReadiness.READY, isAudioUnlocked = true)
        broadcastRoomStateLocked()

        if (!autoScheduleConsumedForTrack && members.isNotEmpty() &&
            members.values.all { it.readiness == DeviceReadiness.READY }
        ) {
          autoScheduleConsumedForTrack = true
          issueScheduleLocked(
            action = ScheduledActionType.PLAY,
            targetPositionSeconds = 0.0,
            issuedBy = "Auto-Sync (All Ready)",
            explicitTargetTime = null,
          )
        } else if (autoScheduleConsumedForTrack && activeSchedule != null && currentTrack?.isPlaying == true) {
          // Late-joiner / reconnected companion catches up smoothly to live playback position
          val sched = activeSchedule!!
          val now = System.currentTimeMillis()
          val catchupLeadMs = 1800L
          val targetExec = maxOf(sched.targetExecutionTime, now + catchupLeadMs)
          val elapsedSinceSchedSec = ((targetExec - sched.targetExecutionTime) / 1000.0).coerceAtLeast(0.0)
          val catchupPos =
            if (sched.action == ScheduledActionType.PLAY) sched.targetPositionSeconds + elapsedSinceSchedSec
            else sched.targetPositionSeconds
          val catchupPayload =
            JSONObject().apply {
              put("type", "SCHEDULE_ACTION")
              put("commandId", UUID.randomUUID().toString())
              put("action", sched.action.name)
              put("targetExecutionTime", targetExec)
              put("targetPositionSeconds", catchupPos)
              put("videoId", track.videoId)
              put("issuedBy", "Catch-up Sync")
            }
          sendSafe(conn, catchupPayload.toString())
        }
      }
      "TRACK_METADATA" -> {
        val track = currentTrack ?: return
        val videoId = json.optString("videoId")
        if (videoId == track.videoId) {
          val title = json.optString("title")
          val artist = json.optString("artist")
          val duration = json.optDouble("durationSeconds", 0.0)
          val thumb = json.optString("thumbnailUrl")
          currentTrack =
            track.copy(
              title = if (title.isNotBlank()) title else track.title,
              artist = if (artist.isNotBlank()) artist else track.artist,
              durationSeconds = if (duration > 0.0) duration else track.durationSeconds,
              thumbnailUrl = if (thumb.isNotBlank()) thumb else track.thumbnailUrl,
            )
          broadcastRoomStateLocked()
        }
      }
      "UPDATE_DELAY" -> {
        val requester = members[conn]
        if (requester?.role == DeviceRole.HOST) {
          val requested = json.optDouble("delaySeconds", delaySeconds)
          val clamped = ((requested * 2.0).let { kotlin.math.round(it) } / 2.0).coerceIn(1.0, 15.0)
          delaySeconds = clamped
          broadcastRoomStateLocked()
        }
      }
      "SET_AUTOPLAY" -> {
        val requester = members[conn]
        if (requester?.role == DeviceRole.HOST) {
          autoplayEnabled = json.optBoolean("enabled", true)
          if (!autoplayEnabled) {
            autoplaySuggestion = null
            autoplaySuggestionSeedVideoId = null
          }
          broadcastRoomStateLocked()
        }
      }
      "SET_AUTOPLAY_SUGGESTION" -> {
        val requester = members[conn]
        // Strictly prioritize room creator (HOST) device's YouTube suggestions
        if (requester?.role == DeviceRole.HOST) {
          val seedId = json.optString("seedVideoId")
          val activeTrack = currentTrack
          if (autoplayEnabled && queue.isEmpty() && activeTrack != null && seedId == activeTrack.videoId) {
            val sugObj = json.optJSONObject("suggestion")
            autoplaySuggestionSeedVideoId = seedId
            autoplaySuggestion =
              sugObj?.let { s ->
                val vid = s.optString("videoId").trim()
                if (vid.isEmpty()) null
                else {
                  QueueItem(
                    queueItemId = "autoplay-$vid",
                    videoId = vid,
                    title = s.optString("title").ifBlank { vid },
                    artist = s.optString("artist"),
                    durationSeconds = s.optDouble("durationSeconds", 0.0),
                    thumbnailUrl =
                      s.optString("thumbnailUrl")
                        .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                    addedBy = "Autoplay · ${requester.displayName}",
                    isVideo = s.optBoolean("isVideo", false),
                  )
                }
              }
            broadcastRoomStateLocked()
          }
        }
      }
      "REQUEST_SCHEDULE" -> {
        val actionStr = json.optString("action", "PLAY")
        val action =
          if (actionStr == "PAUSE") ScheduledActionType.PAUSE else ScheduledActionType.PLAY
        val pos = json.optDouble("targetPositionSeconds", 0.0).coerceAtLeast(0.0)
        val explicitTarget =
          if (json.has("targetExecutionTime")) json.optLong("targetExecutionTime") else null
        val issuedBy = members[conn]?.displayName ?: "Host"
        autoScheduleConsumedForTrack = true
        issueScheduleLocked(
          action = action,
          targetPositionSeconds = pos,
          issuedBy = issuedBy,
          explicitTargetTime = explicitTarget,
        )
      }
    }
  }

  private fun loadTrackNowLocked(
    videoId: String,
    title: String,
    artist: String,
    durationSeconds: Double,
    thumbnailUrl: String,
    submittedBy: String,
    isVideo: Boolean = false,
    pushToHistory: Boolean = true,
  ) {
    if (pushToHistory) {
      currentTrack?.let { prev ->
        if (prev.videoId != videoId) {
          trackHistory.add(prev)
          if (trackHistory.size > 25) trackHistory.removeAt(0)
        }
      }
    }
    currentTrack =
      TrackInfo(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        submittedBy = submittedBy,
        durationSeconds = durationSeconds,
        isPlaying = false,
        lastKnownPositionSeconds = 0.0,
        isVideo = isVideo,
      )
    activeSchedule = null
    autoScheduleConsumedForTrack = false
    autoplaySuggestion = null
    autoplaySuggestionSeedVideoId = null
    members.keys.forEach { ws ->
      members[ws]?.let { member ->
        members[ws] =
          member.copy(
            readiness =
              if (member.isAudioUnlocked) DeviceReadiness.BUFFERING else DeviceReadiness.LOCKED
          )
      }
    }
    val broadcastLoad =
      JSONObject().apply {
        put("type", "LOAD_TRACK")
        put("videoId", videoId)
        put("submittedBy", submittedBy)
        put("title", title)
        put("artist", artist)
        put("thumbnailUrl", thumbnailUrl)
        put("isVideo", isVideo)
      }
    broadcastAll(broadcastLoad.toString())
    broadcastRoomStateLocked()
  }

  private fun issueScheduleLocked(
    action: ScheduledActionType,
    targetPositionSeconds: Double,
    issuedBy: String,
    explicitTargetTime: Long?,
  ) {
    val track = currentTrack ?: return
    val targetTime =
      explicitTargetTime ?: (System.currentTimeMillis() + (delaySeconds * 1000.0).toLong())
    val command =
      ScheduledCommand(
        commandId = UUID.randomUUID().toString(),
        action = action,
        targetExecutionTime = targetTime,
        targetPositionSeconds = targetPositionSeconds,
        videoId = track.videoId,
        issuedBy = issuedBy,
      )
    activeSchedule = command
    currentTrack =
      track.copy(
        isPlaying = action == ScheduledActionType.PLAY,
        lastKnownPositionSeconds = targetPositionSeconds,
      )

    val payload =
      JSONObject().apply {
        put("type", "SCHEDULE_ACTION")
        put("commandId", command.commandId)
        put("action", command.action.name)
        put("targetExecutionTime", command.targetExecutionTime)
        put("targetPositionSeconds", command.targetPositionSeconds)
        put("videoId", command.videoId)
        put("issuedBy", command.issuedBy)
      }
    broadcastAll(payload.toString())
    broadcastRoomStateLocked()
  }

  private fun broadcastRoomStateLocked() {
    val sortedMembers =
      members.values.sortedWith(
        compareBy<RoomMember> { it.role != DeviceRole.HOST }.thenBy { it.displayName }
      )
    val queueSnapshot = queue.toList()
    val visibleAutoplaySuggestion =
      if (queueSnapshot.isEmpty() && autoplayEnabled) autoplaySuggestion else null
    val snapshotValue =
      RoomSnapshot(
        roomCode = roomCode,
        delaySeconds = delaySeconds,
        members = sortedMembers,
        currentTrack = currentTrack,
        queue = queueSnapshot,
        activeSchedule = activeSchedule,
        autoScheduleConsumedForTrack = autoScheduleConsumedForTrack,
        autoplayEnabled = autoplayEnabled,
        autoplaySuggestion = visibleAutoplaySuggestion,
      )
    _snapshot.value = snapshotValue

    val payload =
      JSONObject().apply {
        put("type", "ROOM_STATE")
        put("roomCode", roomCode)
        put("delaySeconds", delaySeconds)
        put("autoScheduleConsumedForTrack", autoScheduleConsumedForTrack)
        put("autoplayEnabled", autoplayEnabled)
        put(
          "members",
          JSONArray().apply {
            sortedMembers.forEach { m ->
              put(
                JSONObject().apply {
                  put("id", m.id)
                  put("displayName", m.displayName)
                  put("role", m.role.name)
                  put("clockOffsetMs", m.clockOffsetMs)
                  put("rttMs", m.rttMs)
                  put("readiness", m.readiness.name)
                  put("isAudioUnlocked", m.isAudioUnlocked)
                }
              )
            }
          },
        )
        put(
          "queue",
          JSONArray().apply {
            queueSnapshot.forEach { q ->
              put(
                JSONObject().apply {
                  put("queueItemId", q.queueItemId)
                  put("videoId", q.videoId)
                  put("title", q.title)
                  put("artist", q.artist)
                  put("durationSeconds", q.durationSeconds)
                  put("thumbnailUrl", q.thumbnailUrl)
                  put("addedBy", q.addedBy)
                  put("isVideo", q.isVideo)
                }
              )
            }
          },
        )
        currentTrack?.let { t ->
          put(
            "currentTrack",
            JSONObject().apply {
              put("videoId", t.videoId)
              put("title", t.title)
              put("artist", t.artist)
              put("thumbnailUrl", t.thumbnailUrl)
              put("submittedBy", t.submittedBy)
              put("durationSeconds", t.durationSeconds)
              put("isPlaying", t.isPlaying)
              put("lastKnownPositionSeconds", t.lastKnownPositionSeconds)
              put("isVideo", t.isVideo)
            },
          )
        }
        visibleAutoplaySuggestion?.let { s ->
          put(
            "autoplaySuggestion",
            JSONObject().apply {
              put("queueItemId", s.queueItemId)
              put("videoId", s.videoId)
              put("title", s.title)
              put("artist", s.artist)
              put("durationSeconds", s.durationSeconds)
              put("thumbnailUrl", s.thumbnailUrl)
              put("addedBy", s.addedBy)
              put("isVideo", s.isVideo)
            },
          )
        }
        activeSchedule?.let { s ->
          put(
            "activeSchedule",
            JSONObject().apply {
              put("commandId", s.commandId)
              put("action", s.action.name)
              put("targetExecutionTime", s.targetExecutionTime)
              put("targetPositionSeconds", s.targetPositionSeconds)
              put("videoId", s.videoId)
              put("issuedBy", s.issuedBy)
            },
          )
        }
      }
    broadcastAll(payload.toString())
  }

  private fun broadcastAll(text: String) {
    members.keys.forEach { ws -> sendSafe(ws, text) }
  }

  private fun sendSafe(ws: WebSocket, text: String) {
    if (ws.isOpen) {
      runCatching { ws.send(text) }
    }
  }
}
