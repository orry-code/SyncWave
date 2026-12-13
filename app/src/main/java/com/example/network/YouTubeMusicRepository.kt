package com.example.network

import com.example.sync.MusicSearchResult
import com.example.sync.MusicSearchResultType
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject

data class ResolvedTrack(
  val videoId: String,
  val title: String,
  val artist: String = "",
  val durationSeconds: Double = 0.0,
  val thumbnailUrl: String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
  val isVideo: Boolean = false,
)

data class DirectMediaStream(
  val videoId: String,
  val url: String,
  val mimeType: String,
  val contentLength: Long? = null,
  val userAgent: String,
  val originHeader: String? = null,
  val refererHeader: String? = null,
  val cookieHeader: String? = null,
  val isAudioOnly: Boolean = false,
  val isMuxed: Boolean = false,
  val sourceClient: String = "",
  val fetchedAtMs: Long = System.currentTimeMillis(),
)

enum class MusicSearchFilter(val label: String, val innertubeParams: String) {
  ALL("All", ""),
  SONGS("Songs", "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"),
  ALBUMS("Albums", "EgWKAQIYAWoKEAMQBBAJEAoQBQ%3D%3D"),
  PLAYLISTS("Playlists", "EgWKAQIoAWoKEAMQBBAJEAoQBQ%3D%3D"),
}

class YouTubeMusicRepository(
  private val cipherSolver: StreamCipherSolver? = null,
  private val webStreamExtractor: WebStreamExtractor? = null,
  private val cacheDir: java.io.File? = null,
) {

  fun interface StreamCipherSolver {
    suspend fun solve(
      baseJsUrl: String,
      baseJs: String,
      encryptedSig: String?,
      nParam: String?,
    ): Pair<String?, String?>
  }

  fun interface WebStreamExtractor {
    suspend fun extractStream(videoId: String): DirectMediaStream?
  }

  data class CipherSnippets(
    val sigScript: String?,
    val nScript: String?,
  )

  private val client =
    OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()

  private val probeClient =
    OkHttpClient.Builder()
      .connectTimeout(6, TimeUnit.SECONDS)
      .readTimeout(8, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

  private val streamClient =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(45, TimeUnit.SECONDS)
      .followRedirects(true)
      .build()

  val streamBuffer: HostStreamBuffer? =
    cacheDir?.let { HostStreamBuffer(it, ::openDirectStreamResponse) }

  private fun defaultCountry(): String =
    runCatching {
      java.util.Locale.getDefault().country.uppercase().takeIf { it.length == 2 && it.all(Char::isLetter) }
    }.getOrNull() ?: "US"

  private val directStreamCache = ConcurrentHashMap<String, DirectMediaStream>()
  private val interceptedStreamCache = ConcurrentHashMap<String, DirectMediaStream>()
  private val inFlightStreams = ConcurrentHashMap<String, CompletableDeferred<DirectMediaStream?>>()
  private val lastStreamErrors = ConcurrentHashMap<String, String>()
  private val failedClientsByVideo = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()
  private val failedUrlsByVideo = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
  private val userAgent =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

  @Volatile private var cachedApiKey: String? = null
  @Volatile private var cachedClientVersion: String = "1.20250201.01.00"
  @Volatile private var cachedYtApiKey: String? = null
  @Volatile private var cachedWebVisitorData: String? = null
  @Volatile private var cachedAndroidVrVisitorData: String? = null
  @Volatile private var cachedBaseJsUrl: String? = null
  @Volatile private var cachedBaseJsCode: String? = null
  @Volatile private var cachedSignatureTimestamp: Int? = null

  private suspend fun ensureInnertubeConfig(): Pair<String, String> {
    val existingKey = cachedApiKey
    if (!existingKey.isNullOrBlank()) {
      return existingKey to cachedClientVersion
    }
    return withContext(Dispatchers.IO) {
      val req =
        Request.Builder()
          .url("https://music.youtube.com/")
          .header("User-Agent", userAgent)
          .header("Accept-Language", "en-US,en;q=0.9")
          .build()
      val html =
        runCatching {
            client.newCall(req).execute().use { resp -> resp.body?.string().orEmpty() }
          }
          .getOrDefault("")
      val keyMatch = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(html)
      val verMatch = Regex("\"INNERTUBE_CLIENT_VERSION\":\"([^\"]+)\"").find(html)
      val visMatch = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(html)
      val apiKey = keyMatch?.groupValues?.getOrNull(1).orEmpty()
      val ver = verMatch?.groupValues?.getOrNull(1).orEmpty().ifBlank { cachedClientVersion }
      val vis = visMatch?.groupValues?.getOrNull(1).orEmpty()
      if (apiKey.isNotBlank()) {
        cachedApiKey = apiKey
        cachedClientVersion = ver
      }
      if (vis.isNotBlank() && cachedWebVisitorData.isNullOrBlank()) {
        cachedWebVisitorData = vis
      }
      apiKey to ver
    }
  }

  private suspend fun ensureYouTubePlayerConfig(): Pair<String, String> {
    val existingKey = cachedYtApiKey
    val existingVis = cachedWebVisitorData
    if (!existingKey.isNullOrBlank() && !existingVis.isNullOrBlank()) {
      return existingKey to existingVis
    }
    return withContext(Dispatchers.IO) {
      val desktopUa =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
      val embedHtml =
        runCatching {
          val req =
            Request.Builder()
              .url("https://www.youtube.com/embed/dQw4w9WgXcQ")
              .header("User-Agent", desktopUa)
              .header("Accept-Language", "en-US,en;q=0.9")
              .header("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+678; SOCS=CAI")
              .build()
          client.newCall(req).execute().use { resp -> resp.body?.string().orEmpty() }
        }.getOrDefault("")
      var key = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(embedHtml)?.groupValues?.getOrNull(1).orEmpty()
      var vis = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(embedHtml)?.groupValues?.getOrNull(1).orEmpty()
      val jsPath =
        (Regex("\"jsUrl\":\"([^\"]+base\\.js)\"").find(embedHtml)?.groupValues?.getOrNull(1)
          ?: Regex("\"PLAYER_JS_URL\":\"([^\"]+base\\.js)\"").find(embedHtml)?.groupValues?.getOrNull(1))
          ?.replace("\\/", "/")
          .orEmpty()
      val sts = Regex("\"sts\":(\\d+)").find(embedHtml)?.groupValues?.getOrNull(1)?.toIntOrNull()
      if (jsPath.isNotBlank()) cachedBaseJsUrl = jsPath
      if (sts != null) cachedSignatureTimestamp = sts

      if (key.isBlank() || vis.isBlank()) {
        val homeHtml =
          runCatching {
            val req =
              Request.Builder()
                .url("https://www.youtube.com/")
                .header("User-Agent", desktopUa)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+678; SOCS=CAI")
                .build()
            client.newCall(req).execute().use { resp -> resp.body?.string().orEmpty() }
          }.getOrDefault("")
        if (key.isBlank()) {
          key = Regex("\"INNERTUBE_API_KEY\":\"([^\"]+)\"").find(homeHtml)?.groupValues?.getOrNull(1).orEmpty()
        }
        if (vis.isBlank()) {
          vis = Regex("\"VISITOR_DATA\":\"([^\"]+)\"").find(homeHtml)?.groupValues?.getOrNull(1).orEmpty()
        }
        if (cachedBaseJsUrl.isNullOrBlank()) {
          (Regex("\"jsUrl\":\"([^\"]+base\\.js)\"").find(homeHtml)?.groupValues?.getOrNull(1)
            ?: Regex("\"PLAYER_JS_URL\":\"([^\"]+base\\.js)\"").find(homeHtml)?.groupValues?.getOrNull(1))
            ?.replace("\\/", "/")
            ?.let { cachedBaseJsUrl = it }
        }
        if (cachedSignatureTimestamp == null) {
          Regex("\"sts\":(\\d+)").find(homeHtml)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            cachedSignatureTimestamp = it
          }
        }
      }
      if (key.isBlank()) {
        key = ensureInnertubeConfig().first
      }
      if (key.isNotBlank()) cachedYtApiKey = key
      if (vis.isNotBlank()) cachedWebVisitorData = vis
      key to (cachedWebVisitorData ?: "")
    }
  }

  private suspend fun ensureAndroidVrVisitorData(apiKey: String): String {
    cachedAndroidVrVisitorData?.takeIf { it.isNotBlank() }?.let { return it }
    return withContext(Dispatchers.IO) {
      val vrUa =
        "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 14; eureka-user Build/UP1A.231005.007.A1) gzip"
      val endpoints =
        listOfNotNull(
          if (apiKey.isNotBlank()) "https://youtubei.googleapis.com/youtubei/v1/visitor_id?key=$apiKey"
          else "https://youtubei.googleapis.com/youtubei/v1/visitor_id",
          if (apiKey.isNotBlank()) "https://www.youtube.com/youtubei/v1/visitor_id?key=$apiKey"
          else "https://www.youtube.com/youtubei/v1/visitor_id",
        )
      var vis = ""
      for (endpoint in endpoints) {
        vis =
          runCatching {
            val payload =
              JSONObject().apply {
                put(
                  "context",
                  JSONObject().put(
                    "client",
                    JSONObject().apply {
                      put("clientName", "ANDROID_VR")
                      put("clientVersion", "1.71.26")
                      put("osName", "Android")
                      put("osVersion", "14")
                      put("deviceMake", "Oculus")
                      put("deviceModel", "Quest 3")
                      put("androidSdkVersion", 34)
                      put("hl", "en")
                      put("gl", defaultCountry())
                    },
                  ),
                )
              }
            val req =
              Request.Builder()
                .url(endpoint)
                .header("User-Agent", vrUa)
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", "28")
                .header("X-YouTube-Client-Version", "1.71.26")
                .header("X-Goog-Api-Format-Version", "2")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use ""
              val body = resp.body?.string().orEmpty()
              val json = JSONObject(body)
              json.optJSONObject("responseContext")?.optString("visitorData").orEmpty()
            }
          }.getOrDefault("")
        if (vis.isNotBlank()) break
      }
      if (vis.isNotBlank()) cachedAndroidVrVisitorData = vis
      vis
    }
  }

  private suspend fun ensureBaseJsAndSts(): Pair<String, String?> {
    cachedBaseJsCode?.takeIf { it.isNotBlank() }?.let { code ->
      return (cachedBaseJsUrl ?: "") to code
    }
    ensureYouTubePlayerConfig()
    return withContext(Dispatchers.IO) {
      var jsPath = cachedBaseJsUrl.orEmpty().replace("\\/", "/")
      if (jsPath.isBlank()) {
        val iframeApi =
          runCatching {
            val req = Request.Builder().url("https://www.youtube.com/iframe_api").build()
            client.newCall(req).execute().use { it.body?.string().orEmpty() }
          }.getOrDefault("")
        val ver =
          Regex("player\\\\?/([a-zA-Z0-9_-]+)/").find(iframeApi)?.groupValues?.getOrNull(1)
        if (!ver.isNullOrBlank()) {
          jsPath = "/s/player/$ver/player_ias.vflset/en_US/base.js"
          cachedBaseJsUrl = jsPath
        }
      }
      if (jsPath.isBlank()) return@withContext "" to null
      val fullUrl =
        if (jsPath.startsWith("http")) jsPath else "https://www.youtube.com$jsPath"
      val jsCode =
        runCatching {
          val desktopUa =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
          val req = Request.Builder().url(fullUrl).header("User-Agent", desktopUa).build()
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            resp.body?.string()
          }
        }.getOrNull()
      if (!jsCode.isNullOrBlank()) {
        cachedBaseJsCode = jsCode
        if (cachedSignatureTimestamp == null) {
          Regex("signatureTimestamp:(\\d+)").find(jsCode)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            cachedSignatureTimestamp = it
          }
        }
      }
      jsPath to jsCode
    }
  }

  private fun buildContextJson(
    clientName: String,
    clientVersion: String,
    visitorData: String? = null,
  ): JSONObject {
    return JSONObject().apply {
      put(
        "client",
        JSONObject().apply {
          put("clientName", clientName)
          put("clientVersion", clientVersion)
          put("hl", "en")
          put("gl", defaultCountry())
          if (!visitorData.isNullOrBlank()) {
            put("visitorData", visitorData)
          }
        },
      )
    }
  }

  suspend fun fetchSingleTrackMetadata(videoId: String, isVideo: Boolean = false): ResolvedTrack =
    withContext(Dispatchers.IO) {
      val encoded = URLEncoder.encode("https://www.youtube.com/watch?v=$videoId", "UTF-8")
      val req =
        Request.Builder()
          .url("https://www.youtube.com/oembed?url=$encoded&format=json")
          .header("User-Agent", userAgent)
          .build()
      val parsed =
        runCatching {
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@use null
            val body = resp.body?.string() ?: return@use null
            val json = JSONObject(body)
            val title = json.optString("title").ifBlank { videoId }
            val author = json.optString("author_name")
            val thumb =
              json.optString("thumbnail_url")
                .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
            val thumbW = json.optInt("thumbnail_width", 0)
            val thumbH = json.optInt("thumbnail_height", 0)
            val detectedVideo =
              if (thumbW > 0 && thumbH > 0) thumbW > (thumbH * 1.15) else isVideo
            ResolvedTrack(
              videoId = videoId,
              title = title,
              artist = author,
              thumbnailUrl = thumb,
              isVideo = isVideo || detectedVideo,
            )
          }
        }.getOrNull()
      parsed ?: ResolvedTrack(videoId = videoId, title = videoId, isVideo = isVideo)
    }

  fun streamCacheKey(
    videoId: String,
    preferVideo: Boolean,
    preferWebm: Boolean = false,
    requireMuxed: Boolean = false,
  ): String =
    "$videoId:${if (preferVideo) 1 else 0}:${if (preferWebm) 1 else 0}:${if (requireMuxed) 1 else 0}"

  fun invalidateDirectStream(videoId: String) {
    directStreamCache.keys.filter { it.startsWith("$videoId:") }.forEach { directStreamCache.remove(it) }
    interceptedStreamCache.keys.filter { it.startsWith("$videoId:") }.forEach { interceptedStreamCache.remove(it) }
    streamBuffer?.invalidate(videoId)
    failedClientsByVideo.remove(videoId)
    failedUrlsByVideo.remove(videoId)
    lastStreamErrors.remove(videoId)
  }

  fun reportStreamFailed(videoId: String, stream: DirectMediaStream?, reason: String? = null) {
    if (videoId.isBlank()) return
    val now = System.currentTimeMillis()
    if (stream != null) {
      if (stream.url.isNotBlank()) {
        failedUrlsByVideo.computeIfAbsent(videoId) { ConcurrentHashMap() }[stream.url] = now
      }
      val clientKey = stream.sourceClient.substringBefore('/').trim()
      if (clientKey.isNotBlank()) {
        failedClientsByVideo.computeIfAbsent(videoId) { ConcurrentHashMap() }[clientKey] = now
      }
    }
    directStreamCache.keys.filter { it.startsWith("$videoId:") }.forEach { directStreamCache.remove(it) }
    interceptedStreamCache.keys.filter { it.startsWith("$videoId:") }.forEach { interceptedStreamCache.remove(it) }
    streamBuffer?.invalidate(videoId)
    if (!reason.isNullOrBlank()) {
      lastStreamErrors[videoId] = reason
    }
  }

  private fun recentFailedKeys(map: ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>, videoId: String): Set<String> {
    val entries = map[videoId] ?: return emptySet()
    val cutoff = System.currentTimeMillis() - 180_000L
    val active = hashSetOf<String>()
    val iter = entries.entries.iterator()
    while (iter.hasNext()) {
      val e = iter.next()
      if (e.value < cutoff) iter.remove() else active.add(e.key)
    }
    return active
  }

  fun clearStreamBuffers() {
    streamBuffer?.clearAll()
  }

  fun getLastStreamError(videoId: String): String? = lastStreamErrors[videoId]

  suspend fun registerInterceptedStream(
    videoId: String,
    url: String,
    mimeType: String,
    userAgent: String,
    origin: String? = null,
    referer: String? = null,
    cookie: String? = null,
  ) {
    if (videoId.isBlank() || url.isBlank()) return
    val isAudio = mimeType.startsWith("audio/", ignoreCase = true)
    val isMuxed = mimeType.startsWith("video/", ignoreCase = true)
    val cacheKey = "$videoId:${if (isMuxed) 1 else 0}"
    val existing = interceptedStreamCache[cacheKey]
    if (existing != null &&
        (System.currentTimeMillis() - existing.fetchedAtMs) < 35 * 60 * 1000L
    ) {
      return
    }
    val parsedClen = extractQueryParamRaw(url, "clen")?.toLongOrNull()?.takeIf { it > 0L }
    val candidate =
      DirectMediaStream(
        videoId = videoId,
        url = url,
        mimeType = mimeType.substringBefore(";").ifBlank { "audio/mp4" },
        contentLength = parsedClen,
        userAgent = userAgent.ifBlank { this.userAgent },
        originHeader = origin ?: "https://www.youtube.com",
        refererHeader = referer ?: "https://www.youtube.com/",
        cookieHeader = cookie,
        isAudioOnly = isAudio,
        isMuxed = isMuxed,
        sourceClient = "WEBVIEW_INTERCEPT",
      )
    val reachable = withContext(Dispatchers.IO) { probeStreamReachable(candidate) }
    if (reachable) {
      interceptedStreamCache[cacheKey] = candidate
    }
  }

  suspend fun warmDirectStream(videoId: String, preferVideo: Boolean = false) {
    runCatching {
      val preferWebm = !preferVideo
      val stream =
        fetchDirectPlayableStream(
          videoId = videoId,
          preferVideo = preferVideo,
          preferWebm = preferWebm,
          requireMuxed = false,
          forceRefresh = false,
        )
      if (stream != null) {
        val bufKey = streamCacheKey(videoId, preferVideo, preferWebm, false)
        streamBuffer?.startOrGetSession(bufKey, stream)
      }
    }
  }

  suspend fun fetchDirectPlayableStream(
    videoId: String,
    preferVideo: Boolean = false,
    forceRefresh: Boolean = false,
    preferWebm: Boolean = false,
    requireMuxed: Boolean = false,
  ): DirectMediaStream? {
    if (videoId.isBlank()) return null
    val cacheKey = streamCacheKey(videoId, preferVideo, preferWebm, requireMuxed)
    if (!forceRefresh) {
      val cached = directStreamCache[cacheKey]
      if (cached != null && (System.currentTimeMillis() - cached.fetchedAtMs) < 35 * 60 * 1000L) {
        return cached
      }
    }

    val existingFlight = if (!forceRefresh) inFlightStreams[cacheKey] else null
    if (existingFlight != null) {
      return runCatching { existingFlight.await() }.getOrNull()
    }

    val flight = CompletableDeferred<DirectMediaStream?>()
    val prev = inFlightStreams.putIfAbsent(cacheKey, flight)
    if (prev != null && !forceRefresh) {
      return runCatching { prev.await() }.getOrNull()
    }

    try {
      val resolved =
        resolveDirectPlayableStreamInternal(
          videoId = videoId,
          preferVideo = preferVideo,
          preferWebm = preferWebm,
          requireMuxed = requireMuxed,
          forceRefresh = forceRefresh,
        )
      flight.complete(resolved)
      return resolved
    } catch (t: Throwable) {
      flight.complete(null)
      return null
    } finally {
      inFlightStreams.remove(cacheKey, flight)
    }
  }

  private suspend fun resolveDirectPlayableStreamInternal(
    videoId: String,
    preferVideo: Boolean,
    preferWebm: Boolean,
    requireMuxed: Boolean,
    forceRefresh: Boolean,
  ): DirectMediaStream? =
    withContext(Dispatchers.IO) {
      val cacheKey = streamCacheKey(videoId, preferVideo, preferWebm, requireMuxed)
      if (!forceRefresh) {
        val cached = directStreamCache[cacheKey]
        if (cached != null && (System.currentTimeMillis() - cached.fetchedAtMs) < 35 * 60 * 1000L) {
          return@withContext cached
        }
      }

      val (apiKey, webVisitorData) = ensureYouTubePlayerConfig()
      val vrVisitorData = ensureAndroidVrVisitorData(apiKey)
      val ytEndpoint =
        if (apiKey.isNotBlank()) "https://www.youtube.com/youtubei/v1/player?key=$apiKey"
        else "https://www.youtube.com/youtubei/v1/player"
      val googleApisEndpoint =
        if (apiKey.isNotBlank()) "https://youtubei.googleapis.com/youtubei/v1/player?key=$apiKey&prettyPrint=false"
        else "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false"

      data class ClientSpec(
        val clientName: String,
        val clientIdHeader: String,
        val clientVersion: String,
        val ua: String,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val androidSdkVersion: Int? = null,
        val embedThirdParty: Boolean = false,
        val sendBrowserHeaders: Boolean = false,
        val sendApiFormatV2: Boolean = false,
        val includeSts: Boolean = false,
        val visitorDataToUse: String? = null,
        val playerEndpoint: String = ytEndpoint,
        val originHeader: String = "https://www.youtube.com",
        val refererHeader: String = "https://www.youtube.com/",
      )

      val desktopUa =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
      val cobaltUa = "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"
      val countryCode = defaultCountry()

      val specs =
        listOf(
          ClientSpec(
            clientName = "ANDROID_VR",
            clientIdHeader = "28",
            clientVersion = "1.71.26",
            ua = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 14; eureka-user Build/UP1A.231005.007.A1) gzip",
            osName = "Android",
            osVersion = "14",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 34,
            sendApiFormatV2 = true,
            visitorDataToUse = vrVisitorData,
            playerEndpoint = googleApisEndpoint,
          ),
          ClientSpec(
            clientName = "ANDROID_VR",
            clientIdHeader = "28",
            clientVersion = "1.65.10",
            ua = "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            osName = "Android",
            osVersion = "12L",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 32,
            sendApiFormatV2 = true,
            visitorDataToUse = vrVisitorData,
            playerEndpoint = googleApisEndpoint,
          ),
          ClientSpec(
            clientName = "ANDROID_VR",
            clientIdHeader = "28",
            clientVersion = "1.71.26",
            ua = "com.google.android.apps.youtube.vr.oculus/1.71.26 (Linux; U; Android 14; eureka-user Build/UP1A.231005.007.A1) gzip",
            osName = "Android",
            osVersion = "14",
            deviceMake = "Oculus",
            deviceModel = "Quest 3",
            androidSdkVersion = 34,
            sendApiFormatV2 = true,
            visitorDataToUse = null,
            playerEndpoint = googleApisEndpoint,
          ),
          ClientSpec(
            clientName = "TVHTML5_SIMPLY_EMBEDDED_PLAYER",
            clientIdHeader = "85",
            clientVersion = "2.0",
            ua = cobaltUa,
            embedThirdParty = true,
            sendBrowserHeaders = true,
            includeSts = true,
            visitorDataToUse = webVisitorData,
            refererHeader = "https://www.youtube.com/tv",
          ),
          ClientSpec(
            clientName = "TVHTML5",
            clientIdHeader = "7",
            clientVersion = "7.20260114.12.00",
            ua = cobaltUa,
            sendBrowserHeaders = true,
            includeSts = true,
            visitorDataToUse = webVisitorData,
            refererHeader = "https://www.youtube.com/tv",
          ),
          ClientSpec(
            clientName = "WEB_EMBEDDED_PLAYER",
            clientIdHeader = "56",
            clientVersion = "1.20260114.00.00",
            ua = desktopUa,
            embedThirdParty = true,
            sendBrowserHeaders = true,
            includeSts = true,
            visitorDataToUse = webVisitorData,
            refererHeader = "https://www.youtube.com/embed/$videoId",
          ),
          ClientSpec(
            clientName = "MWEB",
            clientIdHeader = "2",
            clientVersion = "2.20260114.01.00",
            ua = userAgent,
            sendBrowserHeaders = true,
            includeSts = true,
            visitorDataToUse = webVisitorData,
            originHeader = "https://m.youtube.com",
            refererHeader = "https://m.youtube.com/",
          ),
          ClientSpec(
            clientName = "ANDROID",
            clientIdHeader = "3",
            clientVersion = "20.10.38",
            ua = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip",
            osName = "Android",
            osVersion = "14",
            androidSdkVersion = 34,
            sendApiFormatV2 = true,
            playerEndpoint = googleApisEndpoint,
          ),
          ClientSpec(
            clientName = "IOS",
            clientIdHeader = "5",
            clientVersion = "20.10.4",
            ua = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            osName = "iPhone",
            osVersion = "18.3.2.22D82",
            deviceMake = "Apple",
            deviceModel = "iPhone16,2",
            sendApiFormatV2 = true,
            playerEndpoint = googleApisEndpoint,
          ),
        )

      val failedClients = recentFailedKeys(failedClientsByVideo, videoId)
      val failedUrls = recentFailedKeys(failedUrlsByVideo, videoId)
      var lastReason = lastStreamErrors[videoId] ?: "YouTube returned no streamable formats"

      for (spec in specs) {
        if (spec.clientName in failedClients) continue
        if (spec.includeSts && cachedSignatureTimestamp == null) {
          ensureBaseJsAndSts()
        }
        val playerJson =
          runCatching {
            val clientObj =
              JSONObject().apply {
                put("clientName", spec.clientName)
                put("clientVersion", spec.clientVersion)
                put("hl", "en")
                put("gl", countryCode)
                if (!spec.visitorDataToUse.isNullOrBlank()) {
                  put("visitorData", spec.visitorDataToUse)
                }
                spec.osName?.let { put("osName", it) }
                spec.osVersion?.let { put("osVersion", it) }
                spec.deviceMake?.let { put("deviceMake", it) }
                spec.deviceModel?.let { put("deviceModel", it) }
                spec.androidSdkVersion?.let { put("androidSdkVersion", it) }
              }
            val contextObj =
              JSONObject().apply {
                put("client", clientObj)
                if (spec.embedThirdParty) {
                  put("thirdParty", JSONObject().put("embedUrl", "https://www.youtube.com/"))
                }
              }
            val payload =
              JSONObject().apply {
                put("context", contextObj)
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                val sts = cachedSignatureTimestamp
                if (spec.includeSts && sts != null) {
                  put(
                    "playbackContext",
                    JSONObject().put(
                      "contentPlaybackContext",
                      JSONObject()
                        .put("html5Preference", "HTML5_PREF_WANTS")
                        .put("signatureTimestamp", sts),
                    ),
                  )
                }
              }
            val reqBuilder =
              Request.Builder()
                .url(spec.playerEndpoint)
                .header("User-Agent", spec.ua)
                .header("Content-Type", "application/json")
                .header("X-YouTube-Client-Name", spec.clientIdHeader)
                .header("X-YouTube-Client-Version", spec.clientVersion)
            if (spec.sendApiFormatV2) {
              reqBuilder.header("X-Goog-Api-Format-Version", "2")
            }
            if (spec.sendBrowserHeaders) {
              reqBuilder
                .header("Origin", spec.originHeader)
                .header("Referer", spec.refererHeader)
            }
            if (!spec.visitorDataToUse.isNullOrBlank()) {
              reqBuilder.header("X-Goog-Visitor-Id", spec.visitorDataToUse)
            }
            client.newCall(reqBuilder.post(payload.toString().toRequestBody(jsonMediaType)).build())
              .execute()
              .use { resp ->
                if (!resp.isSuccessful) {
                  lastReason = "${spec.clientName} HTTP ${resp.code}"
                  return@use null
                }
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                JSONObject(body)
              }
          }.getOrNull()

        if (playerJson != null) {
          val playStatusObj = playerJson.optJSONObject("playabilityStatus")
          val playStatus = playStatusObj?.optString("status").orEmpty()
          val playabilityReason = playStatusObj?.optString("reason").orEmpty()
          if (playabilityReason.isNotBlank()) {
            lastReason = "${spec.clientName}: $playabilityReason"
          }
          val originForStream = if (spec.sendBrowserHeaders) spec.originHeader else null
          val resolved =
            resolveReachableCandidateFromJson(
              videoId = videoId,
              json = playerJson,
              preferVideo = preferVideo,
              preferWebm = preferWebm,
              requireMuxed = requireMuxed,
              ua = spec.ua,
              originHeader = originForStream,
              sourceClient = spec.clientName,
              failedUrls = failedUrls,
            )
          if (resolved != null) {
            directStreamCache[cacheKey] = resolved
            lastStreamErrors.remove(videoId)
            return@withContext resolved
          } else if (playStatus.equals("OK", ignoreCase = true)) {
            lastReason = "${spec.clientName}: streams rejected (HTTP 403/cipher)"
          }
        }
      }

      // Secondary fallback: watch page ytInitialPlayerResponse + base.js deciphering
      val htmlJson =
        if ("WEB_WATCH" in failedClients) {
          null
        } else {
          runCatching {
            val req =
              Request.Builder()
                .url("https://www.youtube.com/watch?v=$videoId")
                .header("User-Agent", desktopUa)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+678; SOCS=CAI")
                .build()
            val html = client.newCall(req).execute().use { resp -> resp.body?.string().orEmpty() }
            Regex("\"jsUrl\":\"([^\"]+base\\.js)\"").find(html)?.groupValues?.getOrNull(1)
              ?.replace("\\/", "/")
              ?.let { cachedBaseJsUrl = it }
            extractEmbeddedJson(html, "ytInitialPlayerResponse = ")
          }.getOrNull()
        }

      if (htmlJson != null) {
        val htmlResolved =
          resolveReachableCandidateFromJson(
            videoId = videoId,
            json = htmlJson,
            preferVideo = preferVideo,
            preferWebm = preferWebm,
            requireMuxed = requireMuxed,
            ua = desktopUa,
            originHeader = "https://www.youtube.com",
            sourceClient = "WEB_WATCH",
            failedUrls = failedUrls,
          )
        if (htmlResolved != null) {
          directStreamCache[cacheKey] = htmlResolved
          lastStreamErrors.remove(videoId)
          return@withContext htmlResolved
        }
      }

      // Tertiary fallback: live WebView intercepted stream if Innertube clients failed
      val interceptedKeys =
        if (requireMuxed) listOf("$videoId:1")
        else if (preferVideo) listOf("$videoId:1", "$videoId:0")
        else listOf("$videoId:0", "$videoId:1")
      for (ikey in interceptedKeys) {
        val cand = interceptedStreamCache[ikey]
        if (cand != null &&
            cand.url !in failedUrls &&
            cand.sourceClient.substringBefore('/') !in failedClients &&
            (System.currentTimeMillis() - cand.fetchedAtMs) < 35 * 60 * 1000L
        ) {
          if (probeStreamReachable(cand)) {
            directStreamCache[cacheKey] = cand
            lastStreamErrors.remove(videoId)
            return@withContext cand
          }
        }
      }

      // Final fallback: offscreen Chromium WebView player extraction with MediaSource disabled
      val webExtracted =
        runCatching { webStreamExtractor?.extractStream(videoId) }.getOrNull()
      if (webExtracted != null && webExtracted.url !in failedUrls && probeStreamReachable(webExtracted)) {
        directStreamCache[cacheKey] = webExtracted
        lastStreamErrors.remove(videoId)
        return@withContext webExtracted
      }

      if (preferVideo && !requireMuxed) {
        val cachedAudio =
          directStreamCache[streamCacheKey(videoId, preferVideo = false, preferWebm = preferWebm, requireMuxed = false)]
            ?: directStreamCache[streamCacheKey(videoId, preferVideo = false, preferWebm = false, requireMuxed = false)]
        if (cachedAudio != null &&
            cachedAudio.url !in failedUrls &&
            (System.currentTimeMillis() - cachedAudio.fetchedAtMs) < 35 * 60 * 1000L
        ) {
          return@withContext cachedAudio
        }
      }

      lastStreamErrors[videoId] = lastReason
      null
    }

  private suspend fun resolveReachableCandidateFromJson(
    videoId: String,
    json: JSONObject,
    preferVideo: Boolean,
    preferWebm: Boolean,
    requireMuxed: Boolean,
    ua: String,
    originHeader: String?,
    sourceClient: String = "",
    failedUrls: Set<String> = emptySet(),
  ): DirectMediaStream? {
    val rawCandidates = extractRawCandidatesFromPlayerJson(json).filter { it.url !in failedUrls }
    if (rawCandidates.isEmpty()) return null
    val ordered =
      selectOrderedStreamCandidates(
        videoId = videoId,
        candidates = rawCandidates,
        preferVideo = preferVideo,
        ua = ua,
        originHeader = originHeader,
        preferWebm = preferWebm,
        requireMuxed = requireMuxed,
      )
    if (ordered.isEmpty()) return null
    val probeList =
      buildList {
        addAll(ordered.take(2))
        ordered.firstOrNull { it.isMuxed && it.itag == 18 && it !in this }?.let { add(it) }
        ordered.firstOrNull { it.isMuxed && it !in this }?.let { add(it) }
      }.take(3)
    for (cand in probeList) {
      val readyUrl = materializeCandidateUrl(cand) ?: continue
      val stream =
        DirectMediaStream(
          videoId = videoId,
          url = readyUrl,
          mimeType = cand.mimeType.substringBefore(";").ifBlank { if (cand.isMuxed) "video/mp4" else "audio/mp4" },
          contentLength = cand.contentLength,
          userAgent = ua,
          originHeader = originHeader,
          refererHeader = originHeader?.let { "$it/" },
          isAudioOnly = !cand.isMuxed && cand.mimeType.startsWith("audio/", ignoreCase = true),
          isMuxed = cand.isMuxed,
          sourceClient = if (sourceClient.isNotBlank()) "$sourceClient/${cand.itag}" else "itag${cand.itag}",
        )
      if (probeStreamReachable(stream)) {
        return stream
      }
    }
    return null
  }

  private suspend fun materializeCandidateUrl(candidate: StreamFormatCandidate): String? {
    var finalUrl = candidate.url
    var solvedN: String? = null
    val existingN = extractQueryParamRaw(finalUrl, "n")
    val needsSig = !candidate.encryptedSig.isNullOrBlank()
    val needsN = !existingN.isNullOrBlank() && (candidate.isCiphered || candidate.originHeader != null)

    val solver = cipherSolver
    if (needsSig || (needsN && solver != null)) {
      val (jsUrl, jsCode) = ensureBaseJsAndSts()
      if (!jsCode.isNullOrBlank()) {
        val pair =
          if (solver != null) {
            runCatching {
              solver.solve(
                baseJsUrl = jsUrl,
                baseJs = jsCode,
                encryptedSig = candidate.encryptedSig,
                nParam = if (needsN) existingN else null,
              )
            }.getOrDefault(null to null)
          } else {
            val fallbackSig =
              candidate.encryptedSig?.let { decipherSignatureFallback(jsCode, it) }
            fallbackSig to null
          }
        val solvedSig = pair.first
        solvedN = pair.second

        if (needsSig) {
          val sigValue = solvedSig ?: candidate.encryptedSig?.let { decipherSignatureFallback(jsCode, it) }
            ?: return null
          val sigParamName = candidate.sigParamName.ifBlank { "signature" }
          val sep = if (finalUrl.contains('?')) "&" else "?"
          finalUrl = "$finalUrl$sep$sigParamName=${URLEncoder.encode(sigValue, "UTF-8")}"
        }
      } else if (needsSig) {
        return null
      }
    } else if (needsSig) {
      return null
    }

    if (!solvedN.isNullOrBlank() && !existingN.isNullOrBlank()) {
      finalUrl = replaceQueryParamRaw(finalUrl, "n", solvedN)
    }
    return finalUrl
  }

  internal fun looksLikeValidMediaHeader(bytes: ByteArray, mimeType: String): Boolean {
    if (bytes.size < 8) return false
    // Reject obvious text / HTML / JSON / HLS playlists
    val firstChar = bytes[0].toInt().toChar()
    if (firstChar == '<' || firstChar == '{' || firstChar == '#') return false
    val m = mimeType.lowercase()
    if (m.contains("mp4") || m.contains("m4a")) {
      val boxType = String(bytes, 4, 4, Charsets.US_ASCII)
      return boxType == "ftyp" || boxType == "styp" || boxType == "sidx" || boxType == "moov" || boxType == "moof"
    }
    if (m.contains("webm")) {
      return bytes[0] == 0x1A.toByte() &&
        bytes[1] == 0x45.toByte() &&
        bytes[2] == 0xDF.toByte() &&
        bytes[3] == 0xA3.toByte()
    }
    if (m.contains("ogg")) {
      return bytes[0] == 'O'.code.toByte() &&
        bytes[1] == 'g'.code.toByte() &&
        bytes[2] == 'g'.code.toByte() &&
        bytes[3] == 'S'.code.toByte()
    }
    return true
  }

  private fun probeStreamReachable(stream: DirectMediaStream): Boolean {
    val headOk =
      runCatching {
        openDirectStreamResponse(
          stream = stream,
          rangeHeader = "bytes=0-65535",
          isHead = false,
          useProbeClient = true,
        ).use { resp ->
          if (resp.code != 200 && resp.code != 206) return@use false
          val ct = resp.header("Content-Type").orEmpty()
          if (ct.startsWith("text/", ignoreCase = true) ||
              ct.contains("html", ignoreCase = true) ||
              ct.contains("yt-ump", ignoreCase = true) ||
              ct.contains("mpegurl", ignoreCase = true)
          ) {
            return@use false
          }
          val source = resp.body?.source() ?: return@use false
          if (!source.request(12)) return@use false
          val headerBytes = source.buffer.clone().readByteArray(minOf(12L, source.buffer.size))
          val effectiveMime =
            if (ct.startsWith("audio/", ignoreCase = true) || ct.startsWith("video/", ignoreCase = true)) ct
            else stream.mimeType
          looksLikeValidMediaHeader(headerBytes, effectiveMime)
        }
      }.getOrDefault(false)
    if (!headOk) return false

    // Also confirm mid-file range reads aren't rejected with HTTP 403/500 after the 1KB header
    val len = stream.contentLength
    if (len == null || len > 65536L) {
      val midOk =
        runCatching {
          openDirectStreamResponse(
            stream = stream,
            rangeHeader = "bytes=32768-33791",
            isHead = false,
            useProbeClient = true,
          ).use { resp ->
            if (resp.code != 200 && resp.code != 206) return@use false
            val ct = resp.header("Content-Type").orEmpty()
            if (ct.startsWith("text/", ignoreCase = true) ||
                ct.contains("html", ignoreCase = true) ||
                ct.contains("yt-ump", ignoreCase = true)
            ) {
              return@use false
            }
            val source = resp.body?.source() ?: return@use false
            source.request(64)
          }
        }.getOrDefault(false)
      if (!midOk) return false
    }
    return true
  }

  private fun extractEmbeddedJson(html: String, marker: String): JSONObject? {
    val startIdx = html.indexOf(marker)
    if (startIdx < 0) return null
    val jsonStart = html.indexOf('{', startIdx + marker.length)
    if (jsonStart < 0) return null
    var depth = 0
    var inString = false
    var escaped = false
    for (i in jsonStart until html.length) {
      val ch = html[i]
      if (escaped) {
        escaped = false
        continue
      }
      if (inString) {
        if (ch == '\\') escaped = true
        else if (ch == '"') inString = false
        continue
      }
      if (ch == '"') inString = true
      else if (ch == '{') depth++
      else if (ch == '}') {
        depth--
        if (depth == 0) {
          return runCatching { JSONObject(html.substring(jsonStart, i + 1)) }.getOrNull()
        }
      }
    }
    return null
  }

  suspend fun fetchThumbnailBytes(rawUrl: String): Pair<ByteArray, String>? =
    withContext(Dispatchers.IO) {
      val trimmed = rawUrl.trim()
      if (!trimmed.startsWith("https://") && !trimmed.startsWith("http://")) return@withContext null
      val host = runCatching { java.net.URI(trimmed).host?.lowercase().orEmpty() }.getOrDefault("")
      val allowedHost =
        host.endsWith("ytimg.com") ||
          host.endsWith("ggpht.com") ||
          host.endsWith("googleusercontent.com") ||
          host.endsWith("youtube.com")
      if (!allowedHost) return@withContext null
      runCatching {
        val req =
          Request.Builder()
            .url(trimmed)
            .header("User-Agent", userAgent)
            .build()
        client.newCall(req).execute().use { resp ->
          if (!resp.isSuccessful) return@use null
          val bytes = resp.body?.bytes() ?: return@use null
          val contentType = resp.header("Content-Type")?.substringBefore(";") ?: "image/jpeg"
          bytes to contentType
        }
      }.getOrNull()
    }

  internal data class StreamFormatCandidate(
    val itag: Int,
    val url: String,
    val mimeType: String,
    val bitrate: Int,
    val contentLength: Long?,
    val isMuxed: Boolean,
    val encryptedSig: String? = null,
    val sigParamName: String = "signature",
    val isCiphered: Boolean = false,
    val originHeader: String? = null,
    val audioChannels: Int = 2,
    val isDefaultAudioTrack: Boolean = true,
    val isDrc: Boolean = false,
  )

  private fun isBrowserCompatibleAudioFormat(cand: StreamFormatCandidate): Boolean {
    if (cand.audioChannels > 2) return false
    val m = cand.mimeType.lowercase()
    if (m.contains("ec-3") ||
        m.contains("ac-3") ||
        m.contains("dtsc") ||
        m.contains("dtse") ||
        m.contains("flac") ||
        m.contains("mp4a.40.42")
    ) {
      return false
    }
    // Reject Opus-in-MP4 (e.g. itag 774) which causes MEDIA_ERR_SRC_NOT_SUPPORTED in progressive <video>
    if (m.startsWith("audio/mp4") && m.contains("opus")) return false
    return true
  }

  private fun isBrowserCompatibleMuxedFormat(cand: StreamFormatCandidate): Boolean {
    val m = cand.mimeType.lowercase()
    if (m.contains("ec-3") || m.contains("ac-3")) return false
    return true
  }

  internal fun selectOrderedStreamCandidates(
    videoId: String,
    candidates: List<StreamFormatCandidate>,
    preferVideo: Boolean,
    ua: String = userAgent,
    originHeader: String? = null,
    preferWebm: Boolean = false,
    requireMuxed: Boolean = false,
  ): List<StreamFormatCandidate> {
    val valid =
      candidates
        .filter { it.url.isNotBlank() }
        .filter { !it.url.contains("ump=1", ignoreCase = true) && !it.url.contains("sabr=1", ignoreCase = true) }
        .map { it.copy(originHeader = originHeader ?: it.originHeader) }
    val muxed = valid.filter { it.isMuxed && isBrowserCompatibleMuxedFormat(it) }
    val audio =
      valid.filter {
        !it.isMuxed &&
          it.mimeType.startsWith("audio/", ignoreCase = true) &&
          isBrowserCompatibleAudioFormat(it)
      }

    val orderedMuxed =
      buildList {
        muxed.firstOrNull { it.itag == 18 }?.let { add(it) }
        muxed
          .filter { it.itag != 18 && it.mimeType.startsWith("video/mp4", ignoreCase = true) }
          .sortedWith(
            compareByDescending<StreamFormatCandidate> { it.mimeType.contains("avc1", ignoreCase = true) }
              .thenBy { it.bitrate }
          )
          .forEach { add(it) }
        muxed
          .filter { !it.mimeType.startsWith("video/mp4", ignoreCase = true) }
          .forEach { add(it) }
      }

    if (requireMuxed) {
      return orderedMuxed.distinctBy { it.itag to it.url }
    }

    val mp4Audio =
      audio
        .filter { it.mimeType.startsWith("audio/mp4", ignoreCase = true) }
        .sortedWith(
          compareByDescending<StreamFormatCandidate> { it.isDefaultAudioTrack }
            .thenByDescending { it.itag == 140 || it.itag == 139 || it.mimeType.contains("mp4a.40.2", ignoreCase = true) }
            .thenByDescending { !it.isDrc }
            .thenByDescending { it.itag == 140 }
            .thenByDescending { it.bitrate }
        )

    val otherAudio =
      audio
        .filter { !it.mimeType.startsWith("audio/mp4", ignoreCase = true) }
        .sortedWith(
          compareByDescending<StreamFormatCandidate> { it.isDefaultAudioTrack }
            .thenByDescending { !it.isDrc }
            .thenByDescending { it.itag == 251 || it.itag == 250 || it.itag == 249 }
            .thenByDescending { it.bitrate }
        )

    val orderedAudio =
      if (preferWebm) otherAudio + mp4Audio
      else mp4Audio + otherAudio

    return if (preferVideo) {
      (orderedMuxed + orderedAudio).distinctBy { it.itag to it.url }
    } else {
      (orderedAudio + orderedMuxed).distinctBy { it.itag to it.url }
    }
  }

  internal fun selectBestDirectStreamCandidate(
    videoId: String,
    candidates: List<StreamFormatCandidate>,
    ua: String = userAgent,
    preferVideo: Boolean = true,
  ): DirectMediaStream? {
    val first =
      selectOrderedStreamCandidates(
        videoId = videoId,
        candidates = candidates,
        preferVideo = preferVideo,
        ua = ua,
      ).firstOrNull() ?: return null
    val mime = first.mimeType.substringBefore(";").ifBlank { "video/mp4" }
    return DirectMediaStream(
      videoId = videoId,
      url = first.url,
      mimeType = mime,
      contentLength = first.contentLength,
      userAgent = ua,
      isAudioOnly = !first.isMuxed && first.mimeType.startsWith("audio/", ignoreCase = true),
      isMuxed = first.isMuxed,
    )
  }

  private fun extractRawCandidatesFromPlayerJson(json: JSONObject): List<StreamFormatCandidate> {
    val streamingData = json.optJSONObject("streamingData") ?: return emptyList()
    val candidates = mutableListOf<StreamFormatCandidate>()

    fun collectArray(arr: JSONArray?, isMuxed: Boolean) {
      if (arr == null) return
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val drmFamilies = obj.optJSONArray("drmFamilies")
        if (drmFamilies != null && drmFamilies.length() > 0) continue
        if (obj.optString("type") == "FORMAT_STREAM_TYPE_OTF") continue
        val directUrl = obj.optString("url")
        val cipherStr =
          obj.optString("signatureCipher").ifBlank { obj.optString("cipher") }
        val parsedCipher =
          if (directUrl.isBlank() && cipherStr.isNotBlank()) parseSignatureCipher(cipherStr) else null
        val targetUrl = directUrl.ifBlank { parsedCipher?.url.orEmpty() }
        if (targetUrl.isNotBlank()) {
          val isDefaultTrack =
            obj.optJSONObject("audioTrack")?.optBoolean("audioIsDefault", true) ?: true
          val parsedContentLength =
            obj.optString("contentLength").toLongOrNull()?.takeIf { it > 0L }
              ?: extractQueryParamRaw(targetUrl, "clen")?.toLongOrNull()?.takeIf { it > 0L }
          candidates.add(
            StreamFormatCandidate(
              itag = obj.optInt("itag", 0),
              url = targetUrl,
              mimeType = obj.optString("mimeType"),
              bitrate = obj.optInt("bitrate", 0),
              contentLength = parsedContentLength,
              isMuxed = isMuxed,
              encryptedSig = parsedCipher?.sig,
              sigParamName = parsedCipher?.sp ?: "signature",
              isCiphered = parsedCipher != null,
              audioChannels = obj.optInt("audioChannels", 2),
              isDefaultAudioTrack = isDefaultTrack,
              isDrc = obj.optBoolean("isDrc", false),
            )
          )
        }
      }
    }

    collectArray(streamingData.optJSONArray("formats"), isMuxed = true)
    collectArray(streamingData.optJSONArray("adaptiveFormats"), isMuxed = false)
    return candidates
  }

  internal fun parseDirectStreamFromPlayerJson(
    videoId: String,
    json: JSONObject,
    ua: String = userAgent,
  ): DirectMediaStream? {
    val candidates = extractRawCandidatesFromPlayerJson(json).filter { !it.isCiphered }
    return selectBestDirectStreamCandidate(videoId, candidates, ua, preferVideo = true)
  }

  fun openDirectStreamResponse(
    stream: DirectMediaStream,
    rangeHeader: String?,
    isHead: Boolean = false,
    useProbeClient: Boolean = false,
  ): Response {
    val builder =
      Request.Builder()
        .url(stream.url)
        .header("User-Agent", stream.userAgent)
        .header("Accept", "*/*")
        .header("Accept-Encoding", "identity")
    stream.originHeader?.takeIf { it.isNotBlank() }?.let { builder.header("Origin", it) }
    stream.refererHeader?.takeIf { it.isNotBlank() }?.let { builder.header("Referer", it) }
    stream.cookieHeader?.takeIf { it.isNotBlank() }?.let { builder.header("Cookie", it) }
    if (!rangeHeader.isNullOrBlank()) {
      builder.header("Range", rangeHeader)
    }
    if (isHead) {
      builder.head()
    } else {
      builder.get()
    }
    val http = if (useProbeClient) probeClient else streamClient
    return http.newCall(builder.build()).execute()
  }

  internal data class ParsedCipher(
    val url: String,
    val sig: String,
    val sp: String,
  )

  internal fun parseSignatureCipher(cipher: String): ParsedCipher? {
    var url = ""
    var sig = ""
    var sp = "signature"
    for (pair in cipher.split("&")) {
      val idx = pair.indexOf('=')
      if (idx <= 0) continue
      val k = pair.substring(0, idx)
      val v = runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrDefault("")
      when (k) {
        "url" -> url = v
        "s" -> sig = v
        "sp" -> if (v.isNotBlank()) sp = v
      }
    }
    if (url.isBlank() || sig.isBlank()) return null
    return ParsedCipher(url = url, sig = sig, sp = sp)
  }

  private fun extractQueryParamRaw(rawUrl: String, key: String): String? {
    val q = rawUrl.substringAfter('?', "")
    if (q.isEmpty()) return null
    for (pair in q.split('&')) {
      val idx = pair.indexOf('=')
      if (idx > 0 && pair.substring(0, idx) == key) {
        return runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull()
      }
    }
    return null
  }

  private fun replaceQueryParamRaw(rawUrl: String, key: String, newValue: String): String {
    val qIdx = rawUrl.indexOf('?')
    if (qIdx < 0) return rawUrl
    val base = rawUrl.substring(0, qIdx)
    val q = rawUrl.substring(qIdx + 1)
    val encodedVal = URLEncoder.encode(newValue, "UTF-8")
    var replaced = false
    val parts =
      q.split('&').map { pair ->
        val idx = pair.indexOf('=')
        if (idx > 0 && pair.substring(0, idx) == key) {
          replaced = true
          "$key=$encodedVal"
        } else {
          pair
        }
      }
    return if (replaced) "$base?${parts.joinToString("&")}" else "$rawUrl&$key=$encodedVal"
  }

  data class CipherMetadata(
    val sigFnName: String? = null,
    val sigConstArg: Int? = null,
    val nFnVarName: String? = null,
    val nArrayIndex: Int? = null,
  )

  companion object {
    internal data class JsStringTable(
      val varName: String,
      val tokens: List<String>,
    )

    internal fun extractJsStringTable(baseJs: String): JsStringTable? {
      val searchLimit = minOf(baseJs.length, 180_000)
      var idx = 0
      while (idx < searchLimit) {
        val splitIdx = baseJs.indexOf(".split(", idx)
        if (splitIdx < 0 || splitIdx >= searchLimit) break
        val quoteChar = if (splitIdx > 0) baseJs[splitIdx - 1] else ' '
        if (quoteChar == '"' || quoteChar == '\'') {
          val strEnd = splitIdx - 1
          // Scan backwards to find matching unescaped quote
          var strStart = -1
          var p = strEnd - 1
          val minStart = maxOf(0, strEnd - 120_000)
          while (p >= minStart) {
            if (baseJs[p] == quoteChar) {
              var backslashes = 0
              var b = p - 1
              while (b >= 0 && baseJs[b] == '\\') {
                backslashes++
                b--
              }
              if (backslashes % 2 == 0) {
                strStart = p
                break
              }
            }
            p--
          }
          if (strStart > 4 && (strEnd - strStart) > 400) {
            // Check preceding "= " or "=" and variable name
            var eqIdx = strStart - 1
            while (eqIdx >= 0 && baseJs[eqIdx].isWhitespace()) eqIdx--
            if (eqIdx > 0 && baseJs[eqIdx] == '=') {
              var nameEnd = eqIdx - 1
              while (nameEnd >= 0 && baseJs[nameEnd].isWhitespace()) nameEnd--
              var nameStart = nameEnd
              while (nameStart >= 0 && (baseJs[nameStart].isLetterOrDigit() || baseJs[nameStart] == '_' || baseJs[nameStart] == '$')) {
                nameStart--
              }
              val varName = baseJs.substring(nameStart + 1, nameEnd + 1)
              // Parse delimiter inside .split("...") or .split('...')
              val argStart = splitIdx + 7
              val argEnd = baseJs.indexOf(')', argStart)
              if (varName.isNotBlank() && argEnd in (argStart + 2)..(argStart + 16)) {
                val delimRaw = baseJs.substring(argStart, argEnd).trim()
                if (delimRaw.length >= 3 && (delimRaw.first() == '"' || delimRaw.first() == '\'') && delimRaw.first() == delimRaw.last()) {
                  val delim =
                    delimRaw.substring(1, delimRaw.length - 1)
                      .replace("\\n", "\n")
                      .replace("\\r", "\r")
                      .replace("\\t", "\t")
                  val rawContent = baseJs.substring(strStart + 1, strEnd)
                  if (delim.isNotEmpty()) {
                    return JsStringTable(varName = varName, tokens = rawContent.split(delim))
                  }
                }
              }
            }
          }
        }
        idx = splitIdx + 7
      }
      return null
    }

    fun extractCipherMetadata(baseJs: String): CipherMetadata {
      val strTable = extractJsStringTable(baseJs)

      val sigCall1 =
        Regex("""a\.set\("alr"\s*,\s*"yes"\);[a-zA-Z0-9_$]+&&\([a-zA-Z0-9_$]+=([a-zA-Z0-9_$]+)\((?:(\d+)\s*,\s*)?decodeURIComponent\(""")
          .find(baseJs)
      val sigCall2 =
        if (sigCall1 == null) {
          Regex("""\.set\([a-zA-Z0-9_$]+\s*,\s*encodeURIComponent\(([a-zA-Z0-9_$]+)\((?:(\d+)\s*,\s*)?decodeURIComponent\(""")
            .find(baseJs)
        } else null
      val sigCallTable =
        if (sigCall1 == null && sigCall2 == null && strTable != null) {
          val alrIdx = strTable.tokens.indexOf("alr")
          if (alrIdx >= 0) {
            val tbl = Regex.escape(strTable.varName)
            Regex("""\.set\($tbl\[$alrIdx\]\s*,[^)]+\)[;,][a-zA-Z0-9_$]+&&\([a-zA-Z0-9_$]+=([a-zA-Z0-9_$]+)\((?:(\d+)\s*,\s*)?decodeURIComponent\(""")
              .find(baseJs)
          } else null
        } else null
      val sigCallUniversal =
        if (sigCall1 == null && sigCall2 == null && sigCallTable == null) {
          Regex("""encodeURIComponent\(([a-zA-Z0-9_$]+)\((?:(\d+)\s*,\s*)?decodeURIComponent\(""")
            .find(baseJs)
            ?: Regex("""([a-zA-Z0-9_$]+)\((?:(\d+)\s*,\s*)?decodeURIComponent\([a-zA-Z0-9_$.\[\]]+\)\)[^;\n]{0,120}encodeURIComponent\(""")
              .find(baseJs)
        } else null
      val sigMatch = sigCall1 ?: sigCall2 ?: sigCallTable ?: sigCallUniversal
      val sigFnName =
        sigMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
          ?: Regex("""\b([a-zA-Z0-9_$]{1,12})=function\(a\)\{a=a\.split\(""\);([a-zA-Z0-9_$]{1,12})\.""")
            .find(baseJs)?.groupValues?.getOrNull(1)
          ?: strTable?.let { tbl ->
            val emptyIdx = tbl.tokens.indexOf("")
            if (emptyIdx >= 0) {
              val t = Regex.escape(tbl.varName)
              Regex("""\b([a-zA-Z0-9_$]{1,12})=function\([a-zA-Z0-9_$,]+\)\{[a-zA-Z0-9_$]+=[a-zA-Z0-9_$]+\.split\($t\[$emptyIdx\]\);""")
                .find(baseJs)?.groupValues?.getOrNull(1)
            } else null
          }
      val sigConstArg = sigMatch?.groupValues?.getOrNull(2)?.toIntOrNull()

      val nCall1 =
        Regex("""\.get\("n"\)\)&&\(b=([a-zA-Z0-9_$]+)(?:\[(\d+)\])?\(b\)""").find(baseJs)
      val nCall2 =
        if (nCall1 == null) {
          Regex("""\.get\("n"\)\)&&\([a-zA-Z0-9_$]+=([a-zA-Z0-9_$]+)(?:\[(\d+)\])?\([a-zA-Z0-9_$]+\)""")
            .find(baseJs)
        } else null
      val nCallTable =
        if (nCall1 == null && nCall2 == null && strTable != null) {
          val nIdx = strTable.tokens.indexOf("n")
          if (nIdx >= 0) {
            val tbl = Regex.escape(strTable.varName)
            Regex("""\.get\($tbl\[$nIdx\]\)\)&&\([a-zA-Z0-9_$]+=([a-zA-Z0-9_$]+)(?:\[(\d+)\])?\([a-zA-Z0-9_$]+\)""")
              .find(baseJs)
          } else null
        } else null
      val nMatch = nCall1 ?: nCall2 ?: nCallTable
      var nVarName =
        nMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
          ?: Regex("""([a-zA-Z0-9_$]{1,12})=function\(a\)\{var\s+b=a\.split\(""\),c=\[""")
            .find(baseJs)?.groupValues?.getOrNull(1)
      val nArrIdx = nMatch?.groupValues?.getOrNull(2)?.toIntOrNull()

      if (nVarName.isNullOrBlank()) {
        val markerIdx =
          baseJs.indexOf("enhanced_except_").takeIf { it >= 0 }
            ?: strTable?.let { tbl ->
              val tokIdx = tbl.tokens.indexOfFirst { it.startsWith("enhanced_except_") }
              if (tokIdx >= 0) baseJs.indexOf("${tbl.varName}[$tokIdx]") else -1
            } ?: -1
        if (markerIdx > 0) {
          val windowStart = maxOf(0, markerIdx - 6000)
          val snippet = baseJs.substring(windowStart, markerIdx)
          val fnMatches = Regex("""([a-zA-Z0-9_$]{1,12})=function\([a-zA-Z0-9_$,]+\)\{""").findAll(snippet).toList()
          nVarName = fnMatches.lastOrNull()?.groupValues?.getOrNull(1)
        }
      }

      return CipherMetadata(
        sigFnName = sigFnName,
        sigConstArg = sigConstArg,
        nFnVarName = nVarName,
        nArrayIndex = nArrIdx,
      )
    }

    fun injectClosureHooks(baseJs: String, meta: CipherMetadata = extractCipherMetadata(baseJs)): String {
      val hookBuilder = StringBuilder(";")
      if (!meta.sigFnName.isNullOrBlank()) {
        val fn = meta.sigFnName
        val arg = meta.sigConstArg
        if (arg != null) {
          hookBuilder.append("try{if(typeof ").append(fn).append("==='function'){window.__swSig=function(s){return ")
            .append(fn).append("(").append(arg).append(",s);};}}catch(_e){}")
        } else {
          hookBuilder.append("try{if(typeof ").append(fn).append("==='function'){window.__swSig=").append(fn)
            .append(";}}catch(_e){}")
        }
      }
      if (!meta.nFnVarName.isNullOrBlank()) {
        val nExpr =
          if (meta.nArrayIndex != null) "${meta.nFnVarName}[${meta.nArrayIndex}]" else meta.nFnVarName
        hookBuilder.append("try{var __fn=").append(nExpr)
          .append(";if(typeof __fn==='function'){window.__swN=__fn;}}catch(_e){}")
      }
      val hookCode = hookBuilder.toString()
      if (hookCode == ";") return baseJs

      val closingTokens = listOf("})(_yt_player);", "})(_yt_player)", "})();", "}())")
      for (tok in closingTokens) {
        val idx = baseJs.lastIndexOf(tok)
        if (idx > 0) {
          return baseJs.substring(0, idx) + hookCode + baseJs.substring(idx)
        }
      }
      return baseJs + hookCode
    }

    fun extractCipherSnippets(baseJs: String): CipherSnippets {
      val sigScript = extractSignatureScript(baseJs)
      val nScript = extractNScript(baseJs)
      return CipherSnippets(sigScript = sigScript, nScript = nScript)
    }

    private fun extractSignatureScript(baseJs: String): String? {
      val meta = extractCipherMetadata(baseJs)
      val fnName = meta.sigFnName ?: return null
      val fnDecl = extractJsFunctionDefinition(baseJs, fnName) ?: return null
      val constArg = meta.sigConstArg
      val sigAssignment =
        if (constArg != null) {
          "var __swSigRaw=$fnDecl;var __swSig=function(s){return __swSigRaw($constArg,s);};"
        } else {
          "var __swSig=$fnDecl;"
        }
      val helperName =
        Regex("([a-zA-Z0-9_$]{1,12})\\.[a-zA-Z0-9_$]{1,12}\\((?:a|b)[,)]").find(fnDecl)?.groupValues?.getOrNull(1)
          ?: return sigAssignment
      val helperDecl = extractJsVarObject(baseJs, helperName) ?: return null
      return "$helperDecl;$sigAssignment"
    }

    private fun extractNScript(baseJs: String): String? {
      val meta = extractCipherMetadata(baseJs)
      val varName = meta.nFnVarName ?: return null
      val arrIdx = meta.nArrayIndex
      val targetName =
        if (arrIdx != null) {
          val arrMatch =
            Regex("(?:var|let|const)?\\s*${Regex.escape(varName)}=\\[([^\\]]+)\\]").find(baseJs)?.groupValues?.getOrNull(1)
          arrMatch?.split(',')?.getOrNull(arrIdx)?.trim() ?: return null
        } else {
          varName
        }

      val fnBody = extractJsFunctionDefinition(baseJs, targetName) ?: return null
      return "var __swN=$fnBody;"
    }

    private fun extractJsFunctionDefinition(js: String, name: String): String? {
      val escaped = Regex.escape(name)
      val patterns =
        listOf(
          Regex("(?:^|[;,\\s])$escaped=(function\\([^)]*\\)\\{)"),
          Regex("(?:^|[;,\\s])(?:var|let|const)\\s+$escaped=(function\\([^)]*\\)\\{)"),
          Regex("function\\s+$escaped(\\([^)]*\\)\\{)"),
        )
      for (pat in patterns) {
        val m = pat.find(js) ?: continue
        val braceOpenIdx = js.indexOf('{', m.range.first)
        if (braceOpenIdx < 0) continue
        val braceCloseIdx = findMatchingBrace(js, braceOpenIdx) ?: continue
        val prefix = m.groupValues[1]
        return if (prefix.startsWith("function")) {
          prefix.substringBefore('{') + js.substring(braceOpenIdx, braceCloseIdx + 1)
        } else {
          "function" + prefix.substringBefore('{') + js.substring(braceOpenIdx, braceCloseIdx + 1)
        }
      }
      return null
    }

    private fun extractJsVarObject(js: String, name: String): String? {
      val escaped = Regex.escape(name)
      val m = Regex("(?:^|[;,\\s])(?:(?:var|let|const)\\s+)?$escaped=\\{").find(js) ?: return null
      val braceOpenIdx = js.indexOf('{', m.range.first)
      if (braceOpenIdx < 0) return null
      val braceCloseIdx = findMatchingBrace(js, braceOpenIdx) ?: return null
      return "var $name=" + js.substring(braceOpenIdx, braceCloseIdx + 1)
    }

    private fun findMatchingBrace(text: String, openIdx: Int): Int? {
      var depth = 0
      var inSingle = false
      var inDouble = false
      var escaped = false
      for (i in openIdx until text.length) {
        val ch = text[i]
        if (escaped) {
          escaped = false
          continue
        }
        if (inSingle) {
          if (ch == '\\') escaped = true else if (ch == '\'') inSingle = false
          continue
        }
        if (inDouble) {
          if (ch == '\\') escaped = true else if (ch == '"') inDouble = false
          continue
        }
        when (ch) {
          '\'' -> inSingle = true
          '"' -> inDouble = true
          '{' -> depth++
          '}' -> {
            depth--
            if (depth == 0) return i
          }
        }
      }
      return null
    }

    /**
     * Pure Kotlin fallback for YouTube's classic split/reverse/splice/swap signature cipher.
     */
    fun decipherSignatureFallback(baseJs: String, encryptedSig: String): String? {
      val snippet = extractSignatureScript(baseJs) ?: return null
      val body = snippet.substringAfter("var __swSig=")
      val helperBlock = snippet.substringBefore(";var __swSig=")
      val chars = encryptedSig.toCharArray().toMutableList()

      val opMap = mutableMapOf<String, String>()
      val methodRegex = Regex("([a-zA-Z0-9_$]+):function\\([^)]*\\)\\{([^}]+)\\}")
      for (m in methodRegex.findAll(helperBlock)) {
        val mName = m.groupValues[1]
        val mBody = m.groupValues[2]
        val kind =
          when {
            mBody.contains("reverse") -> "REV"
            mBody.contains("splice") -> "SPLICE"
            mBody.contains("length") -> "SWAP"
            else -> continue
          }
        opMap[mName] = kind
      }
      if (opMap.isEmpty()) return null

      val callRegex = Regex("[a-zA-Z0-9_$]+\\.([a-zA-Z0-9_$]+)\\(a(?:,(\\d+))?\\)")
      var matchedAny = false
      for (call in callRegex.findAll(body)) {
        val methodName = call.groupValues[1]
        val arg = call.groupValues[2].toIntOrNull() ?: 0
        when (opMap[methodName]) {
          "REV" -> {
            chars.reverse()
            matchedAny = true
          }
          "SPLICE" -> {
            if (arg in 1..chars.size) {
              repeat(arg) { chars.removeAt(0) }
            }
            matchedAny = true
          }
          "SWAP" -> {
            if (chars.isNotEmpty()) {
              val idx = arg % chars.size
              val tmp = chars[0]
              chars[0] = chars[idx]
              chars[idx] = tmp
            }
            matchedAny = true
          }
        }
      }
      return if (matchedAny) chars.joinToString("") else null
    }
  }

  /**
   * Fetches YouTube / YouTube Music's Up Next suggestion seeded from [seedVideoId],
   * skipping [seedVideoId] and any IDs in [excludeVideoIds].
   */
  suspend fun fetchUpNextSuggestion(
    seedVideoId: String,
    excludeVideoIds: Set<String> = emptySet(),
  ): Result<ResolvedTrack?> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (seedVideoId.isBlank()) return@runCatching null
        val (apiKey, clientVersion) = ensureInnertubeConfig()
        val blocked = excludeVideoIds + seedVideoId

        // 1. Primary: YouTube Music "RDAMVM<videoId>" radio mix via WEB_REMIX next endpoint
        val ytmCandidates =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://music.youtube.com/youtubei/v1/next?key=$apiKey"
              } else {
                "https://music.youtube.com/youtubei/v1/next"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB_REMIX", clientVersion))
                put("videoId", seedVideoId)
                put("playlistId", "RDAMVM$seedVideoId")
                put("isAudioOnly", false)
                put("enablePersistentPlaylistPanel", true)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("X-Origin", "https://music.youtube.com")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractTracksFromInnertubeJson(json, isVideo = false)
            }
          }.getOrDefault(emptyList())

        pickFirstFreshSuggestion(ytmCandidates, seedVideoId, blocked)?.let {
          return@runCatching it
        }

        // 2. Fallback: standard YouTube Watch Next suggestions (works well for non-music videos too)
        val ytWebCandidates =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://www.youtube.com/youtubei/v1/next?key=$apiKey"
              } else {
                "https://www.youtube.com/youtubei/v1/next"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB", "2.20250201.00.00"))
                put("videoId", seedVideoId)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("Origin", "https://www.youtube.com")
                .header("Referer", "https://www.youtube.com/watch?v=$seedVideoId")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractWatchNextRecommendations(json)
            }
          }.getOrDefault(emptyList())

        pickFirstFreshSuggestion(ytWebCandidates, seedVideoId, blocked)?.let {
          return@runCatching it
        }

        // 3. Fallback: parse YouTube watch page ytInitialData
        val htmlReq =
          Request.Builder()
            .url("https://www.youtube.com/watch?v=$seedVideoId")
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val html =
          runCatching {
            client.newCall(htmlReq).execute().use { resp -> resp.body?.string().orEmpty() }
          }.getOrDefault("")
        val initialData = extractYtInitialData(html)
        if (initialData != null) {
          val htmlCandidates =
            extractWatchNextRecommendations(initialData)
              .ifEmpty { extractTracksFromInnertubeJson(initialData, isVideo = true) }
          pickFirstFreshSuggestion(htmlCandidates, seedVideoId, blocked)?.let {
            return@runCatching it
          }
        }

        null
      }
    }

  internal fun pickFirstFreshSuggestion(
    candidates: List<ResolvedTrack>,
    seedVideoId: String,
    blocked: Set<String>,
  ): ResolvedTrack? {
    val fresh = candidates.firstOrNull { it.videoId.isNotBlank() && it.videoId !in blocked }
    if (fresh != null) return fresh
    return candidates.firstOrNull { it.videoId.isNotBlank() && it.videoId != seedVideoId }
  }

  suspend fun searchYouTubeMusic(
    query: String,
    filter: MusicSearchFilter = MusicSearchFilter.ALL,
  ): Result<List<MusicSearchResult>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val (apiKey, clientVersion) = ensureInnertubeConfig()
        val url =
          if (apiKey.isNotBlank()) {
            "https://music.youtube.com/youtubei/v1/search?key=$apiKey"
          } else {
            "https://music.youtube.com/youtubei/v1/search"
          }
        val payload =
          JSONObject().apply {
            put("context", buildContextJson("WEB_REMIX", clientVersion))
            put("query", query.trim())
            if (filter.innertubeParams.isNotEmpty()) {
              put("params", java.net.URLDecoder.decode(filter.innertubeParams, "UTF-8"))
            }
          }
        val req =
          Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Content-Type", "application/json")
            .header("X-Origin", "https://music.youtube.com")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        val responseJson =
          client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
              error("YouTube Music search failed (HTTP ${resp.code})")
            }
            JSONObject(resp.body?.string().orEmpty())
          }

        parseSearchResults(responseJson, filter)
      }
    }

  suspend fun fetchPlaylistOrAlbumTracks(
    listId: String?,
    browseId: String?,
    isVideo: Boolean = false,
  ): Result<List<ResolvedTrack>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val targetBrowseId =
          when {
            !browseId.isNullOrBlank() -> browseId
            !listId.isNullOrBlank() ->
              if (listId.startsWith("VL")) listId else "VL$listId"
            else -> error("Missing playlist or album ID")
          }

        val (apiKey, clientVersion) = ensureInnertubeConfig()
        val tracksFromBrowse =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://music.youtube.com/youtubei/v1/browse?key=$apiKey"
              } else {
                "https://music.youtube.com/youtubei/v1/browse"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB_REMIX", clientVersion))
                put("browseId", targetBrowseId)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("X-Origin", "https://music.youtube.com")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractTracksFromInnertubeJson(json, isVideo)
            }
          }.getOrDefault(emptyList())

        if (tracksFromBrowse.isNotEmpty()) {
          return@runCatching tracksFromBrowse
        }

        val cleanListId = listId?.removePrefix("VL") ?: targetBrowseId.removePrefix("VL")

        // Fallback 1: youtubei/v1/next with playlistId (handles RD* mixes, radios, & albums)
        val tracksFromNext =
          runCatching {
            val url =
              if (apiKey.isNotBlank()) {
                "https://music.youtube.com/youtubei/v1/next?key=$apiKey"
              } else {
                "https://music.youtube.com/youtubei/v1/next"
              }
            val payload =
              JSONObject().apply {
                put("context", buildContextJson("WEB_REMIX", clientVersion))
                put("playlistId", cleanListId)
                put("enablePersistentPlaylistPanel", true)
              }
            val req =
              Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Content-Type", "application/json")
                .header("X-Origin", "https://music.youtube.com")
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
              if (!resp.isSuccessful) return@use emptyList()
              val json = JSONObject(resp.body?.string().orEmpty())
              extractTracksFromInnertubeJson(json, isVideo)
            }
          }.getOrDefault(emptyList())

        if (tracksFromNext.isNotEmpty()) {
          return@runCatching tracksFromNext
        }

        // Fallback 2: standard YouTube playlist HTML ytInitialData extraction
        val htmlReq =
          Request.Builder()
            .url("https://www.youtube.com/playlist?list=$cleanListId")
            .header("User-Agent", userAgent)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()
        val html =
          client.newCall(htmlReq).execute().use { resp -> resp.body?.string().orEmpty() }
        val initialDataJson = extractYtInitialData(html)
        if (initialDataJson != null) {
          val fallbackTracks = extractTracksFromInnertubeJson(initialDataJson, isVideo)
          if (fallbackTracks.isNotEmpty()) {
            return@runCatching fallbackTracks
          }
        }

        error("Could not load tracks from this playlist or album.")
      }
    }

  private fun extractYtInitialData(html: String): JSONObject? {
    val marker = "var ytInitialData = "
    val startIdx = html.indexOf(marker)
    val altMarker = "ytInitialData = "
    val actualStart =
      if (startIdx >= 0) startIdx + marker.length
      else {
        val alt = html.indexOf(altMarker)
        if (alt >= 0) alt + altMarker.length else -1
      }
    if (actualStart < 0) return null
    val endIdx = html.indexOf(";</script>", actualStart)
    if (endIdx <= actualStart) return null
    return runCatching { JSONObject(html.substring(actualStart, endIdx)) }.getOrNull()
  }

  internal fun classifySearchResultType(
    directVideoId: String?,
    primaryBrowseId: String?,
    primaryBrowsePageType: String,
    musicVideoType: String,
    subtitleText: String,
    thumbWidth: Int,
    thumbHeight: Int,
    activeFilter: MusicSearchFilter,
  ): MusicSearchResultType? {
    val isPrimaryAlbum =
      primaryBrowsePageType == "MUSIC_PAGE_TYPE_ALBUM" ||
        (primaryBrowseId != null && primaryBrowseId.startsWith("MPREb_"))
    val isPrimaryPlaylist =
      primaryBrowsePageType == "MUSIC_PAGE_TYPE_PLAYLIST" ||
        (primaryBrowseId != null && primaryBrowseId.startsWith("VL"))

    // Songs/Videos have a direct playable videoId (from watchEndpoint / playlistItemData);
    // only treat an item as a multi-track ALBUM/PLAYLIST when its primary/title navigation targets
    // an album or playlist browse page rather than a playable track.
    if (isPrimaryAlbum && directVideoId == null) {
      return MusicSearchResultType.ALBUM
    }
    if (isPrimaryPlaylist && directVideoId == null) {
      return MusicSearchResultType.PLAYLIST
    }
    if (directVideoId != null) {
      val isVideo =
        when (musicVideoType) {
          "MUSIC_VIDEO_TYPE_OMV",
          "MUSIC_VIDEO_TYPE_UGC",
          "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC" -> true
          "MUSIC_VIDEO_TYPE_ATV" -> false
          else -> {
            if (activeFilter == MusicSearchFilter.SONGS) {
              subtitleText.startsWith("Video", ignoreCase = true)
            } else {
              subtitleText.startsWith("Video", ignoreCase = true) ||
                subtitleText.contains("• Video •", ignoreCase = true) ||
                (thumbWidth > 0 && thumbHeight > 0 && thumbWidth > thumbHeight * 1.15)
            }
          }
        }
      return if (isVideo) MusicSearchResultType.VIDEO else MusicSearchResultType.SONG
    }
    if (isPrimaryAlbum) return MusicSearchResultType.ALBUM
    if (isPrimaryPlaylist) return MusicSearchResultType.PLAYLIST
    return null
  }

  internal fun filterSearchResultsForFilter(
    results: List<MusicSearchResult>,
    filter: MusicSearchFilter,
  ): List<MusicSearchResult> {
    return when (filter) {
      MusicSearchFilter.ALL -> results
      MusicSearchFilter.SONGS -> results.filter { it.type == MusicSearchResultType.SONG }
      MusicSearchFilter.ALBUMS -> results.filter { it.type == MusicSearchResultType.ALBUM }
      MusicSearchFilter.PLAYLISTS -> results.filter { it.type == MusicSearchResultType.PLAYLIST }
    }
  }

  private fun parseSearchResults(
    root: JSONObject,
    filter: MusicSearchFilter = MusicSearchFilter.ALL,
  ): List<MusicSearchResult> {
    val renderers = mutableListOf<JSONObject>()
    findObjectsWithKey(root, "musicResponsiveListItemRenderer", renderers)

    val results = mutableListOf<MusicSearchResult>()
    val seenKeys = hashSetOf<String>()

    for (item in renderers) {
      val parsed = parseResponsiveListItem(item, filter) ?: continue
      val dedupKey = "${parsed.type}:${parsed.videoId ?: parsed.playlistId ?: parsed.browseId}"
      if (seenKeys.add(dedupKey)) {
        results.add(parsed)
      }
    }
    return filterSearchResultsForFilter(results, filter)
  }

  private fun parseResponsiveListItem(
    item: JSONObject,
    filter: MusicSearchFilter = MusicSearchFilter.ALL,
  ): MusicSearchResult? {
    val flexCols = item.optJSONArray("flexColumns") ?: return null
    val titleCol = flexCols.optJSONObject(0)
    val titleText = extractRunsText(titleCol)
    if (titleText.isBlank()) return null

    val subtitleText = extractRunsText(flexCols.optJSONObject(1))
    val thumbUrl = extractBestThumbnail(item)

    // Inspect ONLY primary/title/overlay navigation endpoints so album/artist subtitle links on a
    // Song row never misclassify the single song as an ALBUM!
    val navEndpoint = item.optJSONObject("navigationEndpoint")
    val titleNavEndpoint = findFirstObjectWithKey(titleCol, "navigationEndpoint")
    val overlayPlayEndpoint =
      findFirstObjectWithKey(item.optJSONObject("overlay"), "playNavigationEndpoint")

    val watchEndpoint =
      navEndpoint?.optJSONObject("watchEndpoint")
        ?: titleNavEndpoint?.optJSONObject("watchEndpoint")
        ?: overlayPlayEndpoint?.optJSONObject("watchEndpoint")
    val primaryBrowseEndpoint =
      navEndpoint?.optJSONObject("browseEndpoint")
        ?: titleNavEndpoint?.optJSONObject("browseEndpoint")

    val directVideoId =
      item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
        ?: watchEndpoint?.optString("videoId")?.takeIf { it.isNotBlank() }

    val browseId = primaryBrowseEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() }
    val pageType =
      primaryBrowseEndpoint
        ?.optJSONObject("browseEndpointContextSupportedConfigs")
        ?.optJSONObject("browseEndpointContextMusicConfig")
        ?.optString("pageType")
        .orEmpty()

    val (thumbW, thumbH) = extractBestThumbnailDimensions(item)
    val musicVideoType = extractMusicVideoType(item)

    val resultType =
      classifySearchResultType(
        directVideoId = directVideoId,
        primaryBrowseId = browseId,
        primaryBrowsePageType = pageType,
        musicVideoType = musicVideoType,
        subtitleText = subtitleText,
        thumbWidth = thumbW,
        thumbHeight = thumbH,
        activeFilter = filter,
      ) ?: return null

    val durationRegex = Regex("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b")
    val durationMatch = durationRegex.find(subtitleText)
    val durationLabel = durationMatch?.groupValues?.getOrNull(1).orEmpty()
    val durationSeconds = parseDurationLabel(durationLabel)

    return when (resultType) {
      MusicSearchResultType.ALBUM -> {
        val playEndpoint = findFirstObjectWithKey(item, "watchPlaylistEndpoint")
        val playlistId = playEndpoint?.optString("playlistId")?.takeIf { it.isNotBlank() }
        MusicSearchResult(
          id = browseId ?: playlistId ?: titleText,
          type = MusicSearchResultType.ALBUM,
          title = titleText,
          subtitle = subtitleText.ifBlank { "Album" },
          thumbnailUrl = thumbUrl,
          playlistId = playlistId,
          browseId = browseId,
        )
      }
      MusicSearchResultType.PLAYLIST -> {
        val playlistId = browseId?.removePrefix("VL")
        MusicSearchResult(
          id = browseId ?: titleText,
          type = MusicSearchResultType.PLAYLIST,
          title = titleText,
          subtitle = subtitleText.ifBlank { "Playlist" },
          thumbnailUrl = thumbUrl,
          playlistId = playlistId,
          browseId = browseId,
        )
      }
      MusicSearchResultType.SONG,
      MusicSearchResultType.VIDEO -> {
        val vid = directVideoId ?: return null
        MusicSearchResult(
          id = vid,
          type = resultType,
          title = titleText,
          subtitle = subtitleText,
          durationSeconds = durationSeconds,
          durationLabel = durationLabel,
          thumbnailUrl = thumbUrl.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
          videoId = vid,
        )
      }
    }
  }

  private fun extractTracksFromInnertubeJson(
    root: JSONObject,
    isVideo: Boolean = false,
  ): List<ResolvedTrack> {
    val tracks = mutableListOf<ResolvedTrack>()
    val seenIds = hashSetOf<String>()

    // 1. YouTube Music responsive list items (playlists & albums)
    val ytmItems = mutableListOf<JSONObject>()
    findObjectsWithKey(root, "musicResponsiveListItemRenderer", ytmItems)
    val albumArtistFallback = extractAlbumArtistHeader(root)

    for (item in ytmItems) {
      val flexCols = item.optJSONArray("flexColumns") ?: continue
      val title = extractRunsText(flexCols.optJSONObject(0))
      val subtitle = extractRunsText(flexCols.optJSONObject(1))
      val videoId =
        item.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.isNotBlank() }
          ?: findFirstObjectWithKey(item, "watchEndpoint")?.optString("videoId")?.takeIf {
            it.isNotBlank()
          }
          ?: continue
      if (title.isBlank() || !seenIds.add(videoId)) continue

      val durationFromFixed =
        extractRunsText(item.optJSONArray("fixedColumns")?.optJSONObject(0))
      val durationStr =
        durationFromFixed.ifBlank {
          Regex("\\b(\\d{1,2}:\\d{2}(?::\\d{2})?)\\b").find(subtitle)?.value.orEmpty()
        }
      val artist =
        subtitle
          .split("•")
          .firstOrNull()
          ?.trim()
          ?.takeIf { it.isNotBlank() && !it.matches(Regex("\\d+:\\d+")) }
          ?: albumArtistFallback
      val thumb =
        extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
      val (thumbW, thumbH) = extractBestThumbnailDimensions(item)
      val itemIsVideo = detectTrackIsVideo(item, thumbW, thumbH, subtitle, isVideo)

      tracks.add(
        ResolvedTrack(
          videoId = videoId,
          title = title,
          artist = artist,
          durationSeconds = parseDurationLabel(durationStr),
          thumbnailUrl = thumb,
          isVideo = itemIsVideo,
        )
      )
    }

    // 2. YouTube Music playlistPanelVideoRenderer (from youtubei/v1/next)
    if (tracks.isEmpty()) {
      val panelItems = mutableListOf<JSONObject>()
      findObjectsWithKey(root, "playlistPanelVideoRenderer", panelItems)
      for (item in panelItems) {
        val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
        if (!seenIds.add(videoId)) continue
        val title = extractRunsText(item.optJSONObject("title"))
        if (title.isBlank()) continue
        val artist = extractRunsText(item.optJSONObject("shortBylineText"))
        val durationStr = extractRunsText(item.optJSONObject("lengthText"))
        val thumb =
          extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        val (thumbW, thumbH) = extractBestThumbnailDimensions(item)
        val itemIsVideo = detectTrackIsVideo(item, thumbW, thumbH, "", isVideo)
        tracks.add(
          ResolvedTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            durationSeconds = parseDurationLabel(durationStr),
            thumbnailUrl = thumb,
            isVideo = itemIsVideo,
          )
        )
      }
    }

    // 3. Standard YouTube playlistVideoRenderer items
    if (tracks.isEmpty()) {
      val ytItems = mutableListOf<JSONObject>()
      findObjectsWithKey(root, "playlistVideoRenderer", ytItems)
      for (item in ytItems) {
        val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
        if (!seenIds.add(videoId)) continue
        val title = extractRunsText(item.optJSONObject("title"))
        if (title.isBlank()) continue
        val artist = extractRunsText(item.optJSONObject("shortBylineText"))
        val durationSec = item.optString("lengthSeconds").toDoubleOrNull() ?: 0.0
        val thumb =
          extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
        tracks.add(
          ResolvedTrack(
            videoId = videoId,
            title = title,
            artist = artist,
            durationSeconds = durationSec,
            thumbnailUrl = thumb,
            isVideo = true,
          )
        )
      }
    }

    return tracks
  }

  private fun extractWatchNextRecommendations(root: JSONObject): List<ResolvedTrack> {
    val tracks = mutableListOf<ResolvedTrack>()
    val seenIds = hashSetOf<String>()

    val compactVideos = mutableListOf<JSONObject>()
    findObjectsWithKey(root, "compactVideoRenderer", compactVideos)
    for (item in compactVideos) {
      val videoId = item.optString("videoId").takeIf { it.isNotBlank() } ?: continue
      if (!seenIds.add(videoId)) continue
      val title = extractRunsText(item.optJSONObject("title"))
      if (title.isBlank()) continue
      val artist =
        extractRunsText(item.optJSONObject("shortBylineText"))
          .ifBlank { extractRunsText(item.optJSONObject("longBylineText")) }
      val durationStr = extractRunsText(item.optJSONObject("lengthText"))
      val thumb =
        extractBestThumbnail(item).ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
      tracks.add(
        ResolvedTrack(
          videoId = videoId,
          title = title,
          artist = artist,
          durationSeconds = parseDurationLabel(durationStr),
          thumbnailUrl = thumb,
          isVideo = true,
        )
      )
    }

    if (tracks.isEmpty()) {
      tracks.addAll(extractTracksFromInnertubeJson(root, isVideo = false))
    }

    return tracks
  }

  private fun detectTrackIsVideo(
    item: JSONObject,
    thumbW: Int,
    thumbH: Int,
    subtitle: String,
    defaultIsVideo: Boolean,
  ): Boolean {
    return when (extractMusicVideoType(item)) {
      "MUSIC_VIDEO_TYPE_OMV",
      "MUSIC_VIDEO_TYPE_UGC",
      "MUSIC_VIDEO_TYPE_OFFICIAL_SOURCE_MUSIC" -> true
      "MUSIC_VIDEO_TYPE_ATV" -> false
      else ->
        defaultIsVideo ||
          subtitle.contains("Video", ignoreCase = true) ||
          (thumbW > 0 && thumbH > 0 && thumbW > thumbH * 1.15)
    }
  }

  private fun extractMusicVideoType(item: JSONObject): String {
    val musicConfig = findFirstObjectWithKey(item, "watchEndpointMusicConfig")
    return musicConfig?.optString("musicVideoType").orEmpty()
  }

  private fun extractAlbumArtistHeader(root: JSONObject): String {
    val header =
      findFirstObjectWithKey(root, "musicResponsiveHeaderRenderer")
        ?: findFirstObjectWithKey(root, "musicDetailHeaderRenderer")
        ?: return ""
    return extractRunsText(header.optJSONObject("straplineTextOne"))
      .ifBlank { extractRunsText(header.optJSONObject("subtitle")) }
  }

  private fun extractRunsText(container: JSONObject?): String {
    if (container == null) return ""
    val textObj =
      container.optJSONObject("musicResponsiveListItemFlexColumnRenderer")?.optJSONObject("text")
        ?: container.optJSONObject("musicResponsiveListItemFixedColumnRenderer")?.optJSONObject("text")
        ?: container
    val simple = textObj.optString("simpleText")
    if (simple.isNotBlank()) return simple
    val runs = textObj.optJSONArray("runs") ?: return ""
    return buildString {
      for (i in 0 until runs.length()) {
        append(runs.optJSONObject(i)?.optString("text").orEmpty())
      }
    }.trim()
  }

  private fun extractBestThumbnail(item: JSONObject): String {
    val thumbRenderer = findFirstObjectWithKey(item, "musicThumbnailRenderer")
    val thumbs =
      thumbRenderer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: return ""
    if (thumbs.length() == 0) return ""
    return thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
  }

  private fun extractBestThumbnailDimensions(item: JSONObject): Pair<Int, Int> {
    val thumbRenderer = findFirstObjectWithKey(item, "musicThumbnailRenderer")
    val thumbs =
      thumbRenderer?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: item.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        ?: return 0 to 0
    if (thumbs.length() == 0) return 0 to 0
    val last = thumbs.optJSONObject(thumbs.length() - 1) ?: return 0 to 0
    return last.optInt("width", 0) to last.optInt("height", 0)
  }

  private fun parseDurationLabel(label: String): Double {
    if (label.isBlank()) return 0.0
    val parts = label.split(":").mapNotNull { it.toIntOrNull() }
    return when (parts.size) {
      2 -> (parts[0] * 60 + parts[1]).toDouble()
      3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).toDouble()
      else -> 0.0
    }
  }

  private fun findObjectsWithKey(
    node: Any?,
    targetKey: String,
    out: MutableList<JSONObject>,
  ) {
    when (node) {
      is JSONObject -> {
        val keys = node.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = node.opt(k)
          if (k == targetKey && v is JSONObject) {
            out.add(v)
          } else {
            findObjectsWithKey(v, targetKey, out)
          }
        }
      }
      is JSONArray -> {
        for (i in 0 until node.length()) {
          findObjectsWithKey(node.opt(i), targetKey, out)
        }
      }
    }
  }

  private fun findFirstObjectWithKey(node: Any?, targetKey: String): JSONObject? {
    when (node) {
      is JSONObject -> {
        val keys = node.keys()
        while (keys.hasNext()) {
          val k = keys.next()
          val v = node.opt(k)
          if (k == targetKey && v is JSONObject) return v
          val nested = findFirstObjectWithKey(v, targetKey)
          if (nested != null) return nested
        }
      }
      is JSONArray -> {
        for (i in 0 until node.length()) {
          val nested = findFirstObjectWithKey(node.opt(i), targetKey)
          if (nested != null) return nested
        }
      }
    }
    return null
  }
}
