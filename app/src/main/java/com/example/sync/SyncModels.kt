package com.example.sync

enum class DeviceRole {
  HOST,
  GUEST,
}

enum class DeviceReadiness {
  LOCKED,
  BUFFERING,
  READY,
  ERROR,
}

enum class ScheduledActionType {
  PLAY,
  PAUSE,
}

data class RoomMember(
  val id: String,
  val displayName: String,
  val role: DeviceRole,
  val clockOffsetMs: Long = 0L,
  val rttMs: Long = 0L,
  val readiness: DeviceReadiness = DeviceReadiness.LOCKED,
  val isAudioUnlocked: Boolean = false,
)

data class QueueItem(
  val queueItemId: String,
  val videoId: String,
  val title: String,
  val artist: String = "",
  val durationSeconds: Double = 0.0,
  val thumbnailUrl: String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
  val addedBy: String = "",
  val isVideo: Boolean = false,
)

data class TrackInfo(
  val videoId: String,
  val title: String = "Loading YouTube track...",
  val artist: String = "",
  val thumbnailUrl: String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
  val submittedBy: String = "",
  val durationSeconds: Double = 0.0,
  val isPlaying: Boolean = false,
  val lastKnownPositionSeconds: Double = 0.0,
  val isVideo: Boolean = false,
)

data class ScheduledCommand(
  val commandId: String,
  val action: ScheduledActionType,
  val targetExecutionTime: Long,
  val targetPositionSeconds: Double,
  val videoId: String,
  val issuedBy: String,
)

data class RoomSnapshot(
  val roomCode: String,
  val delaySeconds: Double,
  val members: List<RoomMember>,
  val currentTrack: TrackInfo?,
  val queue: List<QueueItem> = emptyList(),
  val activeSchedule: ScheduledCommand?,
  val autoScheduleConsumedForTrack: Boolean = false,
  val autoplayEnabled: Boolean = true,
  val autoplaySuggestion: QueueItem? = null,
)

data class DiscoveredRoom(
  val serviceName: String,
  val roomCode: String,
  val hostIp: String,
  val wsPort: Int,
  val httpPort: Int,
  val hostName: String,
)

data class NtpSample(
  val rttMs: Long,
  val offsetMs: Long,
)

enum class MusicSearchResultType {
  SONG,
  VIDEO,
  ALBUM,
  PLAYLIST,
}

data class MusicSearchResult(
  val id: String,
  val type: MusicSearchResultType,
  val title: String,
  val subtitle: String,
  val durationSeconds: Double = 0.0,
  val durationLabel: String = "",
  val thumbnailUrl: String = "",
  val videoId: String? = null,
  val playlistId: String? = null,
  val browseId: String? = null,
)
