package com.example.player

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

private fun stripPlaybackRangeParams(rawUrl: String): String {
  val qIdx = rawUrl.indexOf('?')
  if (qIdx < 0) return rawUrl
  val base = rawUrl.substring(0, qIdx)
  val query = rawUrl.substring(qIdx + 1)
  val dropKeys = setOf("range", "rn", "rbuf", "alr", "srfvp")
  val kept =
    query.split("&").filter { pair ->
      val key = pair.substringBefore('=')
      key !in dropKeys && pair.isNotBlank()
    }
  return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
}

private fun buildYouTubePlayerHtml(originUrl: String): String = """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no"/>
  <meta name="referrer" content="strict-origin-when-cross-origin" />
  <style>
    html, body {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      background-color: #090B10;
      overflow: hidden;
    }
    #player {
      position: absolute;
      inset: 0;
      width: 100%;
      height: 100%;
    }
  </style>
</head>
<body>
  <div id="player"></div>
  <script src="https://www.youtube.com/iframe_api"></script>
  <script>
    var player = null;
    var audioCtx = null;
    var primeState = null;
    var primeTimeout = null;
    var primePoll = null;
    var endedNotifiedForVideo = null;
    var lastPreSeekPos = -999;
    var lastPreSeekAt = 0;

    function onYouTubeIframeAPIReady() {
      player = new YT.Player('player', {
        height: '100%',
        width: '100%',
        playerVars: {
          playsinline: 1,
          controls: 0,
          disablekb: 1,
          enablejsapi: 1,
          fs: 0,
          iv_load_policy: 3,
          modestbranding: 1,
          rel: 0,
          origin: '$originUrl'
        },
        events: {
          onReady: function() {
            if (window.AndroidBridge) {
              window.AndroidBridge.onPlayerReady();
            }
            setInterval(emitProgress, 120);
          },
          onStateChange: handleStateChange,
          onError: function(event) {
            clearPrimeTimers();
            primeState = null;
            if (window.AndroidBridge) {
              window.AndroidBridge.onPlayerError(event.data || 0);
            }
          }
        }
      });
    }

    function emitProgress() {
      if (!player || !window.AndroidBridge) return;
      try {
        var cur = player.getCurrentTime ? player.getCurrentTime() : 0;
        var dur = player.getDuration ? player.getDuration() : 0;
        var frac = player.getVideoLoadedFraction ? player.getVideoLoadedFraction() : 0;
        var st = player.getPlayerState ? player.getPlayerState() : -1;
        window.AndroidBridge.onProgressUpdate(cur || 0, dur || 0, frac || 0, st);
      } catch (e) {}
    }

    function clearPrimeTimers() {
      if (primeTimeout) { clearTimeout(primeTimeout); primeTimeout = null; }
      if (primePoll) { clearInterval(primePoll); primePoll = null; }
    }

    function finalizePrime(videoId) {
      if (!primeState || primeState.videoId !== videoId || primeState.done) return;
      primeState.done = true;
      clearPrimeTimers();
      try {
        player.pauseVideo();
        player.seekTo(0, true);
        player.unMute();
        var data = player.getVideoData ? player.getVideoData() : {};
        var dur = player.getDuration ? player.getDuration() : 0;
        var title = (data && data.title) ? data.title : videoId;
        if (window.AndroidBridge) {
          window.AndroidBridge.onPrimeComplete(videoId, title, dur || 0);
        }
      } catch (e) {
        if (window.AndroidBridge) {
          window.AndroidBridge.onPrimeComplete(videoId, videoId, 0);
        }
      }
      primeState = null;
    }

    function handleStateChange(event) {
      emitProgress();
      var st = event.data;

      if (st === YT.PlayerState.ENDED && (!primeState || primeState.done)) {
        try {
          var data = player.getVideoData ? player.getVideoData() : {};
          var vid = data && data.video_id ? data.video_id : '';
          if (vid && endedNotifiedForVideo !== vid) {
            endedNotifiedForVideo = vid;
            if (window.AndroidBridge) {
              window.AndroidBridge.onVideoEnded(vid);
            }
          }
        } catch (e) {}
      }

      if (!primeState || primeState.done) return;
      if (st === YT.PlayerState.PLAYING && !primeState.briefPlayStarted) {
        primeState.briefPlayStarted = true;
        setTimeout(function() {
          if (!primeState || primeState.done) return;
          try {
            player.pauseVideo();
            player.seekTo(0, true);
            player.unMute();
          } catch (e) {}
          primePoll = setInterval(function() {
            if (!primeState || primeState.done) return;
            try {
              var pState = player.getPlayerState();
              var loaded = player.getVideoLoadedFraction ? player.getVideoLoadedFraction() : 0;
              if ((pState === YT.PlayerState.PAUSED || pState === YT.PlayerState.CUED) && loaded > 0.1) {
                finalizePrime(primeState.videoId);
              }
            } catch (e) {}
          }, 80);
          setTimeout(function() {
            if (primeState && !primeState.done) {
              finalizePrime(primeState.videoId);
            }
          }, 1100);
        }, 160);
      }
    }

    window.syncWaveUnlockAudio = function() {
      try {
        var AC = window.AudioContext || window.webkitAudioContext;
        if (!audioCtx && AC) audioCtx = new AC();
        if (audioCtx && audioCtx.state === 'suspended') audioCtx.resume();
        if (audioCtx) {
          var osc = audioCtx.createOscillator();
          var gain = audioCtx.createGain();
          gain.gain.value = 0.0001;
          osc.connect(gain);
          gain.connect(audioCtx.destination);
          osc.start();
          osc.stop(audioCtx.currentTime + 0.04);
        }
      } catch (e) {}
    };

    window.syncWaveLoadAndPrime = function(videoId) {
      if (!player) return;
      clearPrimeTimers();
      endedNotifiedForVideo = null;
      primeState = { videoId: videoId, briefPlayStarted: false, done: false };
      try {
        player.mute();
        player.loadVideoById({ videoId: videoId, startSeconds: 0 });
      } catch (e) {}
      primeTimeout = setTimeout(function() {
        if (primeState && primeState.videoId === videoId && !primeState.done) {
          finalizePrime(videoId);
        }
      }, 3200);
    };

    window.syncWaveCuePreview = function(videoId) {
      if (!player) return;
      try {
        player.cueVideoById({ videoId: videoId, startSeconds: 0 });
      } catch (e) {}
    };

    window.syncWavePreSeek = function(posSeconds) {
      if (!player) return;
      try {
        lastPreSeekPos = posSeconds;
        lastPreSeekAt = Date.now();
        var st = player.getPlayerState ? player.getPlayerState() : -1;
        var cur = player.getCurrentTime ? player.getCurrentTime() : 0;
        // Skip seek if player is already paused/cued right on the target timestamp
        if ((st === YT.PlayerState.PAUSED || st === YT.PlayerState.CUED) && Math.abs(cur - posSeconds) < 0.28) {
          return;
        }
        player.seekTo(posSeconds, true);
      } catch (e) {}
    };

    window.syncWaveExecutePlay = function(posSeconds) {
      if (!player) return;
      try {
        endedNotifiedForVideo = null;
        var st = player.getPlayerState ? player.getPlayerState() : -1;
        var cur = player.getCurrentTime ? player.getCurrentTime() : 0;
        var recentlyPreSeeked = (Date.now() - lastPreSeekAt) < 2500 && Math.abs(lastPreSeekPos - posSeconds) < 0.35;
        if (Math.abs(cur - posSeconds) > 0.32 && (!recentlyPreSeeked || st === YT.PlayerState.UNSTARTED)) {
          player.seekTo(posSeconds, true);
        }
        lastPreSeekAt = 0;
        player.unMute();
        player.playVideo();
      } catch (e) {}
    };

    window.syncWaveMicroReseek = function(posSeconds) {
      if (!player) return;
      try {
        var cur = player.getCurrentTime ? player.getCurrentTime() : 0;
        if (Math.abs(cur - posSeconds) > 0.40) {
          player.seekTo(posSeconds, true);
          player.unMute();
          player.playVideo();
        }
      } catch (e) {}
    };

    window.syncWaveExecutePause = function(posSeconds) {
      if (!player) return;
      try {
        lastPreSeekAt = 0;
        player.pauseVideo();
        var cur = player.getCurrentTime ? player.getCurrentTime() : 0;
        if (Math.abs(cur - posSeconds) > 0.35) {
          player.seekTo(posSeconds, true);
        }
      } catch (e) {}
    };
  </script>
</body>
</html>
"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerWebView(
  bridge: YouTubeSyncBridge,
  modifier: Modifier = Modifier,
) {
  AndroidView(
    modifier = modifier,
    factory = { context ->
      val originUrl = "https://${context.packageName}"
      WebView(context).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
        setBackgroundColor(android.graphics.Color.parseColor("#090B10"))
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        settings.apply {
          javaScriptEnabled = true
          domStorageEnabled = true
          mediaPlaybackRequiresUserGesture = false
          mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
          useWideViewPort = true
          loadWithOverviewMode = true
        }
        webChromeClient =
          object : WebChromeClient() {
            override fun onConsoleMessage(consoleMessage: ConsoleMessage?): Boolean = true
          }
        webViewClient =
          object : WebViewClient() {
            override fun shouldInterceptRequest(
              view: WebView?,
              request: WebResourceRequest?,
            ): WebResourceResponse? {
              val req = request ?: return null
              if (!req.method.equals("GET", ignoreCase = true)) return null
              val urlStr = req.url?.toString() ?: return null
              if (!urlStr.contains(".googlevideo.com/videoplayback", ignoreCase = true)) return null
              if (urlStr.contains("ump=1", ignoreCase = true) ||
                  urlStr.contains("sabr=1", ignoreCase = true)
              ) {
                return null
              }
              val activeVid = bridge.currentActiveVideoId ?: return null
              val mime = req.url.getQueryParameter("mime").orEmpty()
              val itag = req.url.getQueryParameter("itag")?.toIntOrNull() ?: 0
              val isUsableStream =
                mime.startsWith("audio/", ignoreCase = true) ||
                  itag == 18 ||
                  itag == 22 ||
                  itag == 37 ||
                  itag == 43
              if (isUsableStream) {
                val cleanUrl = stripPlaybackRangeParams(urlStr)
                bridge.notifyInterceptedStream(
                  videoId = activeVid,
                  url = cleanUrl,
                  mimeType =
                    mime.ifBlank {
                      if (itag == 18 || itag == 22 || itag == 37) "video/mp4" else "audio/mp4"
                    },
                  headers = req.requestHeaders ?: emptyMap(),
                )
              }
              return null
            }
          }
        addJavascriptInterface(bridge, "AndroidBridge")
        bridge.attachWebView(this)
        loadDataWithBaseURL(
          originUrl,
          buildYouTubePlayerHtml(originUrl),
          "text/html",
          "UTF-8",
          null,
        )
      }
    },
    onRelease = { view ->
      bridge.detachWebView(view)
      view.removeJavascriptInterface("AndroidBridge")
      view.destroy()
    },
  )
}
