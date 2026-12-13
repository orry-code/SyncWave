package com.example.network

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/**
 * Uses Android's built-in Chromium V8 WebView engine on-device to execute YouTube's
 * signature decipher and n-parameter functions from base.js in an offline sandbox.
 */
class YouTubeJsSolver(
  private val appContext: Context,
) : YouTubeMusicRepository.StreamCipherSolver {

  private val evalMutex = Mutex()
  private var webView: WebView? = null
  private var loadedBaseJsUrl: String? = null
  @Volatile private var activeBaseJsBytes: ByteArray = ByteArray(0)
  @Volatile private var pageReadyDeferred: CompletableDeferred<Unit>? = null
  private val cachedSnippets = ConcurrentHashMap<String, YouTubeMusicRepository.CipherSnippets>()

  @SuppressLint("SetJavaScriptEnabled")
  private fun getOrCreateWebView(): WebView {
    webView?.let { return it }
    return WebView(appContext.applicationContext).apply {
      settings.javaScriptEnabled = true
      settings.allowFileAccess = false
      settings.allowContentAccess = false
      settings.domStorageEnabled = true
      webViewClient =
        object : WebViewClient() {
          override fun shouldInterceptRequest(
            view: WebView?,
            request: WebResourceRequest?,
          ): WebResourceResponse? {
            val url = request?.url?.toString().orEmpty()
            if (url == "https://www.youtube.com/__sw_base.js") {
              val bytes = activeBaseJsBytes
              return WebResourceResponse(
                "application/javascript",
                "UTF-8",
                ByteArrayInputStream(bytes),
              )
            }
            if (url.startsWith("https://www.youtube.com/") && url.length <= 25) {
              return null
            }
            return WebResourceResponse(
              "text/plain",
              "UTF-8",
              ByteArrayInputStream(ByteArray(0)),
            )
          }

          override fun onPageFinished(view: WebView?, url: String?) {
            pageReadyDeferred?.complete(Unit)
          }
        }
      webView = this
    }
  }

  private suspend fun ensureClosureLoaded(baseJsUrl: String, baseJs: String) {
    if (loadedBaseJsUrl == baseJsUrl && activeBaseJsBytes.isNotEmpty()) return
    val patched = YouTubeMusicRepository.injectClosureHooks(baseJs)
    activeBaseJsBytes = patched.toByteArray(StandardCharsets.UTF_8)
    val deferred = CompletableDeferred<Unit>()
    pageReadyDeferred = deferred
    val bootstrapHtml =
      """
      <!DOCTYPE html>
      <html>
      <head>
        <script>
          window.__swSig = null;
          window.__swN = null;
          window.yt = window.yt || {};
          window.ytglobal = window.ytglobal || {};
          window.ytcfg = window.ytcfg || { d_: {}, get: function(k){ return this.d_[k]; }, set: function(k,v){ this.d_[k]=v; } };
          window.ytplayer = window.ytplayer || { config: {} };
          window.ytcsi = window.ytcsi || { tick: function(){}, info: function(){} };
          window.matchMedia = window.matchMedia || function(){ return { matches: false, addListener: function(){}, removeListener: function(){} }; };
        </script>
      </head>
      <body>
        <div id="player"></div>
        <script src="https://www.youtube.com/__sw_base.js"></script>
      </body>
      </html>
      """.trimIndent()
    withContext(Dispatchers.Main) {
      val wv = getOrCreateWebView()
      wv.loadDataWithBaseURL("https://www.youtube.com/", bootstrapHtml, "text/html", "UTF-8", null)
    }
    val finished = withTimeoutOrNull(12_000L) { deferred.await() } != null
    if (finished) {
      loadedBaseJsUrl = baseJsUrl
    }
  }

  override suspend fun solve(
    baseJsUrl: String,
    baseJs: String,
    encryptedSig: String?,
    nParam: String?,
  ): Pair<String?, String?> {
    if (encryptedSig.isNullOrBlank() && nParam.isNullOrBlank()) return null to null

    val snippets =
      cachedSnippets.getOrPut(baseJsUrl) {
        YouTubeMusicRepository.extractCipherSnippets(baseJs)
      }

    val sigJson = if (!encryptedSig.isNullOrBlank()) JSONObject.quote(encryptedSig) else "null"
    val nJson = if (!nParam.isNullOrBlank()) JSONObject.quote(nParam) else "null"

    return evalMutex.withLock {
      runCatching { ensureClosureLoaded(baseJsUrl, baseJs) }

      val closureScript =
        buildString {
          append("(function(){")
          append("var out={sig:null,n:null};")
          if (!encryptedSig.isNullOrBlank()) {
            append("if(typeof window.__swSig==='function'){try{out.sig=window.__swSig(").append(sigJson).append(");}catch(_e){}}")
          }
          if (!nParam.isNullOrBlank()) {
            append("if(typeof window.__swN==='function'){try{out.n=window.__swN(").append(nJson).append(");}catch(_e){}}")
          }
          append("return JSON.stringify(out);")
          append("})();")
        }

      var result = evalScript(closureScript)
      val needSigFallback = !encryptedSig.isNullOrBlank() && result.first.isNullOrBlank() && snippets.sigScript != null
      val needNFallback = !nParam.isNullOrBlank() && result.second.isNullOrBlank() && snippets.nScript != null

      if (needSigFallback || needNFallback) {
        val fallbackScript =
          buildString {
            append("(function(){")
            append("var out={sig:null,n:null};")
            if (needSigFallback) {
              append("try{").append(snippets.sigScript).append(";out.sig=__swSig(").append(sigJson).append(");}catch(_e){}")
            }
            if (needNFallback) {
              append("try{").append(snippets.nScript).append(";out.n=__swN(").append(nJson).append(");}catch(_e){}")
            }
            append("return JSON.stringify(out);")
            append("})();")
          }
        val fb = evalScript(fallbackScript)
        result = (result.first ?: fb.first) to (result.second ?: fb.second)
      }
      result
    }
  }

  private suspend fun evalScript(script: String): Pair<String?, String?> =
    withContext(Dispatchers.Main) {
      val raw =
        withTimeoutOrNull(3_000L) {
          suspendCancellableCoroutine<String?> { cont ->
            runCatching {
              val wv = getOrCreateWebView()
              wv.evaluateJavascript(script) { res ->
                if (cont.isActive) cont.resume(res)
              }
            }.onFailure {
              if (cont.isActive) cont.resume(null)
            }
          }
        }
      parseSolverOutput(raw)
    }

  private fun parseSolverOutput(raw: String?): Pair<String?, String?> {
    if (raw.isNullOrBlank() || raw == "null") return null to null
    val unquoted =
      if (raw.startsWith("\"") && raw.endsWith("\"")) {
        runCatching { JSONObject("{\"v\":$raw}").optString("v") }.getOrDefault("")
      } else {
        raw
      }
    if (unquoted.isBlank()) return null to null
    return runCatching {
      val obj = JSONObject(unquoted)
      val sig = obj.optString("sig").takeIf { it.isNotBlank() && it != "null" }
      val n = obj.optString("n").takeIf { it.isNotBlank() && it != "null" }
      sig to n
    }.getOrDefault(null to null)
  }

  fun destroy() {
    val wv = webView ?: return
    webView = null
    loadedBaseJsUrl = null
    wv.post {
      runCatching { wv.destroy() }
    }
  }
}
