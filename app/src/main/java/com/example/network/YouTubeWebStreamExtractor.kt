package com.example.network

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.ConsoleMessage
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Fallback stream extractor using a real offscreen Android Chromium WebView.
 *
 * When direct Innertube clients are blocked or throttled (e.g. BotGuard PO Token
 * enforcement or updated base.js ciphers), loading the mobile/embed watch page
 * with MediaSource disabled causes YouTube's own player JS + BotGuard to resolve
 * a progressive googlevideo.com/videoplayback stream automatically.
 */
class YouTubeWebStreamExtractor(
  private val appContext: Context,
) : YouTubeMusicRepository.WebStreamExtractor {

  private val extractMutex = Mutex()
  private var webView: WebView? = null

  @Volatile private var activeVideoId: String? = null
  @Volatile private var activeDeferred: CompletableDeferred<DirectMediaStream?>? = null

  private val mobileUa =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

  private val htmlClient =
    OkHttpClient.Builder()
      .connectTimeout(7, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

  @SuppressLint("SetJavaScriptEnabled")
  private fun getOrCreateWebView(): WebView {
    webView?.let { return it }
    val cm = CookieManager.getInstance()
    cm.setAcceptCookie(true)
    val existingCookies = cm.getCookie("https://m.youtube.com").orEmpty()
    if (!existingCookies.contains("SOCS=")) {
      cm.setCookie("https://.youtube.com", "SOCS=CAI; path=/; domain=.youtube.com; Secure")
    }
    if (!existingCookies.contains("CONSENT=")) {
      cm.setCookie(
        "https://.youtube.com",
        "CONSENT=YES+cb.20210328-17-p0.en+FX+678; path=/; domain=.youtube.com; Secure",
      )
    }
    return WebView(appContext.applicationContext).apply {
      cm.setAcceptThirdPartyCookies(this, true)
      settings.apply {
        javaScriptEnabled = true
        domStorageEnabled = true
        mediaPlaybackRequiresUserGesture = false
        mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        userAgentString = mobileUa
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
            val urlStr = req.url?.toString().orEmpty()
            if (urlStr.isBlank()) return null

            // 1. Capture progressive googlevideo playback requests
            if (urlStr.contains(".googlevideo.com/videoplayback", ignoreCase = true) &&
                req.method.equals("GET", ignoreCase = true)
            ) {
              if (urlStr.contains("ump=1", ignoreCase = true) ||
                  urlStr.contains("sabr=1", ignoreCase = true)
              ) {
                return null
              }
              val vid = activeVideoId ?: return null
              val deferred = activeDeferred ?: return null
              if (deferred.isCompleted) {
                return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
              }
              val mime = req.url.getQueryParameter("mime").orEmpty()
              val itag = req.url.getQueryParameter("itag")?.toIntOrNull() ?: 0
              val isUsable =
                mime.startsWith("audio/", ignoreCase = true) ||
                  mime.startsWith("video/mp4", ignoreCase = true) ||
                  itag == 18 ||
                  itag == 22 ||
                  itag == 140 ||
                  itag == 139 ||
                  itag == 251 ||
                  itag == 250 ||
                  itag == 249
              if (isUsable) {
                val cleanUrl = stripPlaybackRangeParams(urlStr)
                val headers = req.requestHeaders ?: emptyMap()
                val ua =
                  headers.entries.firstOrNull { it.key.equals("User-Agent", ignoreCase = true) }?.value
                    ?: mobileUa
                val origin =
                  headers.entries.firstOrNull { it.key.equals("Origin", ignoreCase = true) }?.value
                    ?: "https://m.youtube.com"
                val referer =
                  headers.entries.firstOrNull { it.key.equals("Referer", ignoreCase = true) }?.value
                    ?: "https://m.youtube.com/"
                val cookie =
                  headers.entries.firstOrNull { it.key.equals("Cookie", ignoreCase = true) }?.value
                    ?: CookieManager.getInstance().getCookie(cleanUrl)
                val resolvedMime =
                  mime.substringBefore(";").ifBlank {
                    if (itag == 18 || itag == 22) "video/mp4" else "audio/mp4"
                  }
                val isMuxed = resolvedMime.startsWith("video/", ignoreCase = true)
                deferred.complete(
                  DirectMediaStream(
                    videoId = vid,
                    url = cleanUrl,
                    mimeType = resolvedMime,
                    userAgent = ua,
                    originHeader = origin,
                    refererHeader = referer,
                    cookieHeader = cookie,
                    isAudioOnly = !isMuxed,
                    isMuxed = isMuxed,
                    sourceClient = "WEBVIEW_MWEB/$itag",
                  )
                )
                return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
              }
              return null
            }

            // 2. Disable MediaSource on main watch/embed document so YouTube falls back to progressive <video src>
            if (req.isForMainFrame &&
                req.method.equals("GET", ignoreCase = true) &&
                (urlStr.startsWith("https://m.youtube.com/watch") ||
                  urlStr.startsWith("https://www.youtube.com/embed/"))
            ) {
              return fetchAndPatchMainHtml(urlStr, req.requestHeaders ?: emptyMap())
            }
            return null
          }

          override fun onPageFinished(view: WebView?, url: String?) {
            val v = view ?: return
            if (activeVideoId == null || activeDeferred?.isCompleted == true) return
            val kickScript =
              """
              (function(){
                try {
                  if (window.__swKickTimer) clearInterval(window.__swKickTimer);
                  var tries = 0;
                  window.__swKickTimer = setInterval(function(){
                    tries++;
                    if (tries > 24) { clearInterval(window.__swKickTimer); return; }
                    var vids = document.querySelectorAll('video,audio');
                    for (var i = 0; i < vids.length; i++) {
                      var m = vids[i];
                      m.muted = true;
                      m.volume = 0;
                      if (m.paused && m.play) { try { m.play().catch(function(){}); } catch(_e){} }
                    }
                    var btn = document.querySelector('.ytp-large-play-button, button[aria-label="Play"], .player-controls-content button[aria-label*="Play"]');
                    if (btn && btn.click) { try { btn.click(); } catch(_e){} }
                  }, 300);
                } catch(_e) {}
              })();
              """.trimIndent()
            v.evaluateJavascript(kickScript, null)
          }
        }
      webView = this
    }
  }

  private fun fetchAndPatchMainHtml(
    url: String,
    reqHeaders: Map<String, String>,
  ): WebResourceResponse? {
    return runCatching {
      val cm = CookieManager.getInstance()
      val cookieStr = cm.getCookie(url).orEmpty()
      val rb =
        Request.Builder()
          .url(url)
          .header("User-Agent", mobileUa)
          .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
          .header("Accept-Language", "en-US,en;q=0.9")
      val mergedCookie =
        buildString {
          if (cookieStr.isNotBlank()) append(cookieStr)
          if (!cookieStr.contains("SOCS=")) {
            if (isNotEmpty()) append("; ")
            append("SOCS=CAI")
          }
          if (!cookieStr.contains("CONSENT=")) {
            if (isNotEmpty()) append("; ")
            append("CONSENT=YES+cb.20210328-17-p0.en+FX+678")
          }
        }
      if (mergedCookie.isNotBlank()) {
        rb.header("Cookie", mergedCookie)
      }
      reqHeaders["Referer"]?.let { rb.header("Referer", it) }

      htmlClient.newCall(rb.build()).execute().use { resp ->
        if (!resp.isSuccessful) return@use null
        for (sc in resp.headers("Set-Cookie")) {
          cm.setCookie(url, sc)
        }
        val html = resp.body?.string().orEmpty()
        if (html.isBlank()) return@use null
        val patch =
          "<script>try{Object.defineProperty(window,'MediaSource',{value:undefined,writable:true,configurable:true});Object.defineProperty(window,'ManagedMediaSource',{value:undefined,writable:true,configurable:true});}catch(_e){window.MediaSource=undefined;window.ManagedMediaSource=undefined;}</script>"
        val headIdx = html.indexOf("<head>", ignoreCase = true)
        val patched =
          if (headIdx >= 0) {
            html.substring(0, headIdx + 6) + patch + html.substring(headIdx + 6)
          } else {
            val headOpen = html.indexOf("<head", ignoreCase = true)
            val headClose = if (headOpen >= 0) html.indexOf('>', headOpen) else -1
            if (headClose >= 0) {
              html.substring(0, headClose + 1) + patch + html.substring(headClose + 1)
            } else {
              patch + html
            }
          }
        WebResourceResponse(
          "text/html",
          "UTF-8",
          ByteArrayInputStream(patched.toByteArray(StandardCharsets.UTF_8)),
        )
      }
    }.getOrNull()
  }

  private fun stripPlaybackRangeParams(rawUrl: String): String {
    val qIdx = rawUrl.indexOf('?')
    if (qIdx < 0) return rawUrl
    val base = rawUrl.substring(0, qIdx)
    val query = rawUrl.substring(qIdx + 1)
    val pairs = query.split("&").filter { it.isNotBlank() }
    val signedKeys =
      pairs
        .firstOrNull { it.substringBefore('=') == "sparams" }
        ?.substringAfter('=', "")
        ?.let { raw ->
          runCatching { java.net.URLDecoder.decode(raw, "UTF-8") }.getOrDefault(raw)
        }
        ?.split(',')
        ?.map { it.trim() }
        ?.toSet()
        ?: emptySet()
    val dropKeys = setOf("range", "rn", "rbuf", "alr", "srfvp") - signedKeys
    val kept =
      pairs.filter { pair ->
        val key = pair.substringBefore('=')
        key !in dropKeys
      }
    return if (kept.isEmpty()) base else "$base?${kept.joinToString("&")}"
  }

  override suspend fun extractStream(videoId: String): DirectMediaStream? {
    if (videoId.isBlank()) return null
    return extractMutex.withLock {
      val urls =
        listOf(
          "https://m.youtube.com/watch?v=$videoId&bpctr=9999999999&has_verified=1",
          "https://www.youtube.com/embed/$videoId?autoplay=1&mute=1&playsinline=1",
        )
      var found: DirectMediaStream? = null
      for (targetUrl in urls) {
        val deferred = CompletableDeferred<DirectMediaStream?>()
        activeVideoId = videoId
        activeDeferred = deferred
        withContext(Dispatchers.Main) {
          val wv = getOrCreateWebView()
          wv.loadUrl(targetUrl)
        }
        val candidate = withTimeoutOrNull(8_500L) { deferred.await() }
        withContext(Dispatchers.Main) {
          runCatching {
            webView?.evaluateJavascript(
              "try{if(window.__swKickTimer)clearInterval(window.__swKickTimer);}catch(_e){}",
              null,
            )
            webView?.stopLoading()
            webView?.loadUrl("about:blank")
          }
        }
        activeVideoId = null
        activeDeferred = null
        if (candidate != null) {
          found = candidate
          break
        }
      }
      found
    }
  }

  fun destroy() {
    val wv = webView ?: return
    webView = null
    activeVideoId = null
    activeDeferred?.cancel()
    activeDeferred = null
    wv.post {
      runCatching {
        wv.stopLoading()
        wv.destroy()
      }
    }
  }
}
