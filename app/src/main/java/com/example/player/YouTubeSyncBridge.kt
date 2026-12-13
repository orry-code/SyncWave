package com.example.player

import android.webkit.JavascriptInterface
import android.webkit.WebView
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class PlayerPrimeResult(
  val videoId: String,
  val title: String,
  val durationSeconds: Double,
)

data class PlayerProgress(
  val currentTimeSeconds: Double,
  val durationSeconds: Double,
  val loadedFraction: Double,
  val playerState: Int,
  val timestampMs: Long = System.currentTimeMillis(),
)

data class InterceptedMediaStream(
  val videoId: String,
  val url: String,
  val mimeType: String,
  val userAgent: String,
  val origin: String? = null,
  val referer: String? = null,
  val cookie: String? = null,
)

class YouTubeSyncBridge {

  private var webView: WebView? = null
  private var pendingPrimeVideoId: String? = null
  private var pendingCueVideoId: String? = null
  @Volatile var currentActiveVideoId: String? = null
    private set

  private val _isIframeReady = MutableStateFlow(false)
  val isIframeReady: StateFlow<Boolean> = _isIframeReady.asStateFlow()

  private val _primeCompleted = MutableSharedFlow<PlayerPrimeResult>(extraBufferCapacity = 8)
  val primeCompleted: SharedFlow<PlayerPrimeResult> = _primeCompleted.asSharedFlow()

  private val _videoEnded = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val videoEnded: SharedFlow<String> = _videoEnded.asSharedFlow()

  private val _interceptedStreams =
    MutableSharedFlow<InterceptedMediaStream>(extraBufferCapacity = 16)
  val interceptedStreams: SharedFlow<InterceptedMediaStream> = _interceptedStreams.asSharedFlow()

  private val _progress =
    MutableStateFlow(
      PlayerProgress(
        currentTimeSeconds = 0.0,
        durationSeconds = 0.0,
        loadedFraction = 0.0,
        playerState = -1,
        timestampMs = System.currentTimeMillis(),
      )
    )
  val progress: StateFlow<PlayerProgress> = _progress.asStateFlow()

  private val _playerErrors = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val playerErrors: SharedFlow<String> = _playerErrors.asSharedFlow()

  fun attachWebView(view: WebView) {
    webView = view
    _isIframeReady.value = false
  }

  fun detachWebView(view: WebView) {
    if (webView === view) {
      webView = null
      _isIframeReady.value = false
    }
  }

  fun notifyInterceptedStream(
    videoId: String,
    url: String,
    mimeType: String,
    headers: Map<String, String>,
  ) {
    val ua =
      headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value.orEmpty()
    val origin =
      headers.entries.firstOrNull { it.key.equals("Origin", ignoreCase = true) }?.value
    val referer =
      headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
    val cookie =
      headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value
    _interceptedStreams.tryEmit(
      InterceptedMediaStream(
        videoId = videoId,
        url = url,
        mimeType = mimeType,
        userAgent = ua,
        origin = origin,
        referer = referer,
        cookie = cookie,
      )
    )
  }

  fun unlockAudioInWebView() {
    evalJs("window.syncWaveUnlockAudio && window.syncWaveUnlockAudio();")
  }

  fun cuePreview(videoId: String) {
    currentActiveVideoId = videoId
    if (!_isIframeReady.value || webView == null) {
      pendingCueVideoId = videoId
      return
    }
    pendingCueVideoId = null
    val safeId = videoId.replace("'", "")
    evalJs("window.syncWaveCuePreview && window.syncWaveCuePreview('$safeId');")
  }

  fun primeVideo(videoId: String) {
    currentActiveVideoId = videoId
    if (!_isIframeReady.value || webView == null) {
      pendingPrimeVideoId = videoId
      return
    }
    pendingPrimeVideoId = null
    pendingCueVideoId = null
    val safeId = videoId.replace("'", "")
    evalJs("window.syncWaveLoadAndPrime && window.syncWaveLoadAndPrime('$safeId');")
  }

  fun preSeek(positionSeconds: Double) {
    evalJs("window.syncWavePreSeek && window.syncWavePreSeek($positionSeconds);")
  }

  fun executePlay(positionSeconds: Double) {
    evalJs("window.syncWaveExecutePlay && window.syncWaveExecutePlay($positionSeconds);")
  }

  fun microReseek(positionSeconds: Double) {
    evalJs("window.syncWaveMicroReseek && window.syncWaveMicroReseek($positionSeconds);")
  }

  fun executePause(positionSeconds: Double) {
    evalJs("window.syncWaveExecutePause && window.syncWaveExecutePause($positionSeconds);")
  }

  private fun evalJs(script: String) {
    val view = webView ?: return
    view.post {
      runCatching {
        if (webView === view) {
          view.evaluateJavascript(script, null)
        }
      }
    }
  }

  @JavascriptInterface
  fun onPlayerReady() {
    _isIframeReady.value = true
    val toPrime = pendingPrimeVideoId
    val toCue = pendingCueVideoId
    if (toPrime != null) {
      pendingPrimeVideoId = null
      pendingCueVideoId = null
      primeVideo(toPrime)
    } else if (toCue != null) {
      pendingCueVideoId = null
      cuePreview(toCue)
    }
  }

  @JavascriptInterface
  fun onPrimeComplete(videoId: String, title: String, durationSeconds: Double) {
    _primeCompleted.tryEmit(
      PlayerPrimeResult(
        videoId = videoId,
        title = title.ifBlank { videoId },
        durationSeconds = durationSeconds.coerceAtLeast(0.0),
      )
    )
  }

  @JavascriptInterface
  fun onVideoEnded(videoId: String) {
    _videoEnded.tryEmit(videoId)
  }

  @JavascriptInterface
  fun onProgressUpdate(
    currentTimeSeconds: Double,
    durationSeconds: Double,
    loadedFraction: Double,
    playerState: Int,
  ) {
    _progress.value =
      PlayerProgress(
        currentTimeSeconds = currentTimeSeconds.coerceAtLeast(0.0),
        durationSeconds = durationSeconds.coerceAtLeast(0.0),
        loadedFraction = loadedFraction.coerceIn(0.0, 1.0),
        playerState = playerState,
        timestampMs = System.currentTimeMillis(),
      )
  }

  @JavascriptInterface
  fun onPlayerError(errorCode: Int) {
    val msg =
      when (errorCode) {
        2 -> "Invalid YouTube video ID."
        5 -> "HTML5 player error on this device."
        100 -> "YouTube video not found or private."
        101,
        150,
        153 -> "This video restricts embedded playback (Error $errorCode). Try another song or search YouTube Music."
        else -> "YouTube player error (code $errorCode)."
      }
    _playerErrors.tryEmit(msg)
  }
}
