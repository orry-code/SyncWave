package com.example.network

import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import okhttp3.Response

/**
 * Buffers remote YouTube media streams onto local temporary storage on the Host device
 * while simultaneously streaming live bytes to LAN browsers.
 *
 * Eliminates repeated TLS handshakes, Google CDN range throttling, and 403-on-seek
 * failures when browsers issue multiple Range requests (e.g. moov atom inspection,
 * pre-seek, or catch-up sync).
 */
class HostStreamBuffer(
  private val cacheDir: File,
  private val opener: (DirectMediaStream, String?, Boolean, Boolean) -> Response,
  private val maxCachedEntries: Int = 3,
) {
  data class ByteRange(val start: Long, val endInclusive: Long?)

  class BufferSession(
    val key: String,
    val stream: DirectMediaStream,
    val file: File,
  ) {
    val lock = Object()
    @Volatile var totalBytes: Long? = stream.contentLength ?: extractClenFromUrl(stream.url)
    @Volatile var downloadedBytes: Long = 0L
    @Volatile var contentType: String = stream.mimeType
    @Volatile var upstreamStatus: Int = 200
    @Volatile var isComplete: Boolean = false
    @Volatile var failedReason: String? = null
    val cancelled = AtomicBoolean(false)
    @Volatile var lastAccessedMs: Long = System.currentTimeMillis()
  }

  companion object {
    private fun extractClenFromUrl(rawUrl: String): Long? {
      val q = rawUrl.substringAfter('?', "")
      if (q.isEmpty()) return null
      for (pair in q.split('&')) {
        val idx = pair.indexOf('=')
        if (idx > 0 && pair.substring(0, idx) == "clen") {
          return pair.substring(idx + 1).toLongOrNull()?.takeIf { it > 0L }
        }
      }
      return null
    }
  }

  private val dir = File(cacheDir, "syncwave_streams").apply { mkdirs() }
  private val sessions = ConcurrentHashMap<String, BufferSession>()

  fun parseRangeHeader(rawHeader: String?): ByteRange? {
    if (rawHeader.isNullOrBlank()) return null
    val spec = rawHeader.trim().removePrefix("bytes=").trim()
    if (!spec.contains('-') || spec.contains(',')) return null
    val parts = spec.split('-', limit = 2)
    val startStr = parts.getOrNull(0)?.trim().orEmpty()
    val endStr = parts.getOrNull(1)?.trim().orEmpty()
    if (startStr.isEmpty()) return null
    val start = startStr.toLongOrNull()?.takeIf { it >= 0L } ?: return null
    val end = if (endStr.isEmpty()) null else endStr.toLongOrNull()?.takeIf { it >= start }
    return ByteRange(start = start, endInclusive = end)
  }

  fun startOrGetSession(cacheKey: String, stream: DirectMediaStream): BufferSession {
    val existing = sessions[cacheKey]
    if (existing != null && existing.stream.url == stream.url && existing.failedReason == null && existing.file.exists()) {
      existing.lastAccessedMs = System.currentTimeMillis()
      return existing
    }
    evictIfNeeded(keepKey = cacheKey)
    val safeName = "sw_${cacheKey.replace(Regex("[^a-zA-Z0-9_-]"), "_")}_${System.currentTimeMillis()}.bin"
    val file = File(dir, safeName)
    val created = BufferSession(key = cacheKey, stream = stream, file = file)
    val race = sessions.putIfAbsent(cacheKey, created)
    if (race != null && race.stream.url == stream.url && race.failedReason == null && race.file.exists()) {
      runCatching { file.delete() }
      race.lastAccessedMs = System.currentTimeMillis()
      return race
    }
    val prev = sessions.put(cacheKey, created)
    if (prev != null && prev !== created) {
      prev.cancelled.set(true)
      synchronized(prev.lock) { prev.lock.notifyAll() }
      runCatching { prev.file.delete() }
    }
    startDownloaderThread(created)
    return created
  }

  fun invalidate(videoId: String) {
    val toRemove = sessions.keys.filter { it.startsWith("$videoId:") }
    for (k in toRemove) {
      sessions.remove(k)?.let { session ->
        session.cancelled.set(true)
        synchronized(session.lock) { session.lock.notifyAll() }
        runCatching { session.file.delete() }
      }
    }
  }

  fun clearAll() {
    val keys = sessions.keys.toList()
    for (k in keys) {
      sessions.remove(k)?.let { session ->
        session.cancelled.set(true)
        synchronized(session.lock) { session.lock.notifyAll() }
        runCatching { session.file.delete() }
      }
    }
  }

  private fun evictIfNeeded(keepKey: String) {
    if (sessions.size < maxCachedEntries) return
    val oldest =
      sessions.values
        .filter { it.key != keepKey }
        .sortedBy { it.lastAccessedMs }
        .take((sessions.size - maxCachedEntries) + 1)
    for (victim in oldest) {
      if (sessions.remove(victim.key, victim)) {
        victim.cancelled.set(true)
        synchronized(victim.lock) { victim.lock.notifyAll() }
        runCatching { victim.file.delete() }
      }
    }
  }

  private fun appendOrReplaceRangeParam(rawUrl: String, start: Long, endInclusive: Long): String {
    val rangeVal = "$start-$endInclusive"
    val qIdx = rawUrl.indexOf('?')
    if (qIdx < 0) return "$rawUrl?range=$rangeVal"
    val base = rawUrl.substring(0, qIdx)
    val query = rawUrl.substring(qIdx + 1)
    var replaced = false
    val parts =
      query.split('&').filter { it.isNotBlank() }.map { pair ->
        val key = pair.substringBefore('=')
        if (key == "range") {
          replaced = true
          "range=$rangeVal"
        } else {
          pair
        }
      }
    return if (replaced) "$base?${parts.joinToString("&")}" else "$rawUrl&range=$rangeVal"
  }

  private fun downloadInBoundedChunks(
    session: BufferSession,
    initialOffset: Long,
    useRangeQueryParam: Boolean,
  ): Boolean {
    val chunkSize = 262_144L
    var offset = initialOffset
    var activeUrl = session.stream.url
    var alrRedirects = 0
    while (!session.cancelled.get()) {
      val knownTotal = session.totalBytes
      if (knownTotal != null && offset >= knownTotal) {
        synchronized(session.lock) {
          session.totalBytes = maxOf(knownTotal, session.downloadedBytes)
          session.isComplete = true
          session.lock.notifyAll()
        }
        return true
      }

      var chunkSucceeded = false
      var completedEarly = false
      var attempt = 0
      while (attempt < 3 && !chunkSucceeded && !session.cancelled.get()) {
        val latestKnownTotal = session.totalBytes
        val attemptEnd =
          if (latestKnownTotal != null && latestKnownTotal > 0L) minOf(offset + chunkSize - 1L, latestKnownTotal - 1L)
          else (offset + chunkSize - 1L)
        val targetStream =
          if (useRangeQueryParam) {
            session.stream.copy(url = appendOrReplaceRangeParam(activeUrl, offset, attemptEnd))
          } else {
            session.stream.copy(url = activeUrl)
          }
        val reqRangeHeader = if (useRangeQueryParam) null else "bytes=$offset-$attemptEnd"
        var chunkBytesRead = 0L
        var retryDelayMs = 0L

        try {
          opener(targetStream, reqRangeHeader, false, false).use { resp ->
            if (resp.code == 416 && offset > 0L) {
              synchronized(session.lock) {
                session.totalBytes = session.downloadedBytes
                session.isComplete = true
                session.lock.notifyAll()
              }
              return true
            }
            if (!resp.isSuccessful && resp.code != 206) {
              session.upstreamStatus = resp.code
              if (resp.code >= 500 || resp.code == 429) {
                retryDelayMs = 150L * (attempt + 1)
                return@use
              }
              return false
            }

            val rawCt = resp.header("Content-Type")?.trim().orEmpty()
            if (rawCt.startsWith("audio/", ignoreCase = true) || rawCt.startsWith("video/", ignoreCase = true)) {
              session.contentType = rawCt
            } else if (rawCt.startsWith("text/", ignoreCase = true) ||
                rawCt.contains("html", ignoreCase = true) ||
                rawCt.contains("yt-ump", ignoreCase = true)
            ) {
              val bodyPreview =
                if (rawCt.startsWith("text/plain", ignoreCase = true)) {
                  runCatching { resp.body?.string()?.trim().orEmpty() }.getOrDefault("")
                } else {
                  ""
                }
              if (bodyPreview.startsWith("https://") && alrRedirects < 4) {
                activeUrl = bodyPreview.lineSequence().first().trim()
                alrRedirects++
                retryDelayMs = 10L
                return@use
              }
              session.upstreamStatus = 403
              return false
            }

            val totalFromRange =
              resp.header("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
            val cl = resp.header("Content-Length")?.toLongOrNull()
            if (totalFromRange != null) {
              session.totalBytes = totalFromRange
            } else if (!useRangeQueryParam && offset == 0L && resp.code == 200 && cl != null && cl > 0L) {
              // Only trust full Content-Length on HTTP 200 when no ?range= query subset was requested
              session.totalBytes = cl
            }
            session.upstreamStatus = resp.code

            val bodyStream = resp.body?.byteStream() ?: run {
              retryDelayMs = 150L * (attempt + 1)
              return@use
            }
            FileOutputStream(session.file, offset > 0L).use { fos ->
              val buf = ByteArray(32 * 1024)
              while (!session.cancelled.get()) {
                val n = bodyStream.read(buf)
                if (n == -1) break
                fos.write(buf, 0, n)
                fos.flush()
                chunkBytesRead += n
                synchronized(session.lock) {
                  session.downloadedBytes += n
                  session.lock.notifyAll()
                }
              }
            }

            if (session.cancelled.get()) return false
            if (chunkBytesRead <= 0L) {
              if (offset > 0L) {
                completedEarly = true
                chunkSucceeded = true
              } else {
                retryDelayMs = 150L * (attempt + 1)
              }
              return@use
            }

            offset += chunkBytesRead

            // If upstream closed early before sending the declared chunk Content-Length, resume remaining bytes
            if (cl != null && chunkBytesRead < cl) {
              retryDelayMs = 120L
              return@use
            }

            chunkSucceeded = true
            val requestedLen = attemptEnd - (offset - chunkBytesRead) + 1L
            // If server returned 200 OK instead of 206 Partial Content (ignoring Range), the entire stream was delivered
            if (resp.code == 200 && !useRangeQueryParam) {
              completedEarly = true
            } else if (chunkBytesRead < requestedLen) {
              completedEarly = true
            }
          }
        } catch (_: Throwable) {
          if (session.cancelled.get()) return false
          offset += chunkBytesRead
          retryDelayMs = 180L * (attempt + 1)
        }

        if (!chunkSucceeded && !session.cancelled.get()) {
          attempt++
          if (attempt < 3 && retryDelayMs > 0L) {
            runCatching { Thread.sleep(retryDelayMs) }
          }
        }
      }

      if (!chunkSucceeded) return false

      val latestTotal = session.totalBytes
      if (completedEarly || (latestTotal != null && offset >= latestTotal)) {
        synchronized(session.lock) {
          session.totalBytes = session.downloadedBytes
          session.isComplete = true
          session.lock.notifyAll()
        }
        return true
      }
    }
    return false
  }

  private fun startDownloaderThread(session: BufferSession) {
    Thread {
      try {
        var lastErrorStatus = 0
        var lastErrorMsg: String? = null
        var needsChunkedRetry = false
        var resumeFromOffset = 0L

        try {
          opener(session.stream, "bytes=0-", false, false).use { resp ->
            if (!resp.isSuccessful && resp.code != 206) {
              lastErrorStatus = resp.code
              lastErrorMsg = "Upstream media HTTP ${resp.code}"
              needsChunkedRetry = true
              return@use
            }
            val rawCt = resp.header("Content-Type")?.trim().orEmpty()
            if (rawCt.startsWith("audio/", ignoreCase = true) || rawCt.startsWith("video/", ignoreCase = true)) {
              session.contentType = rawCt
            } else if (rawCt.startsWith("text/", ignoreCase = true) ||
                rawCt.contains("html", ignoreCase = true) ||
                rawCt.contains("yt-ump", ignoreCase = true)
            ) {
              lastErrorStatus = 403
              lastErrorMsg = "Upstream media blocked ($rawCt)"
              needsChunkedRetry = true
              return@use
            }

            val totalFromRange =
              resp.header("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
            val cl = resp.header("Content-Length")?.toLongOrNull()
            session.totalBytes =
              totalFromRange ?: cl ?: session.stream.contentLength ?: session.totalBytes
            session.upstreamStatus = resp.code

            val bodyStream = resp.body?.byteStream()
            if (bodyStream == null) {
              lastErrorMsg = "Empty upstream media body"
              needsChunkedRetry = true
              return@use
            }

            FileOutputStream(session.file).use { fos ->
              val buf = ByteArray(32 * 1024)
              while (!session.cancelled.get()) {
                val n = bodyStream.read(buf)
                if (n == -1) break
                fos.write(buf, 0, n)
                fos.flush()
                synchronized(session.lock) {
                  session.downloadedBytes += n
                  session.lock.notifyAll()
                }
              }
            }
            if (!session.cancelled.get()) {
              val knownTotal = session.totalBytes
              if (knownTotal != null && session.downloadedBytes in 1L until knownTotal) {
                resumeFromOffset = session.downloadedBytes
                needsChunkedRetry = true
              } else {
                synchronized(session.lock) {
                  if (session.totalBytes == null || session.downloadedBytes > 0L) {
                    session.totalBytes = session.downloadedBytes
                  }
                  session.isComplete = true
                  session.lock.notifyAll()
                }
                return@Thread
              }
            } else {
              return@Thread
            }
          }
        } catch (t: Throwable) {
          if (session.cancelled.get()) return@Thread
          lastErrorMsg = t.message ?: "Upstream stream interrupted"
          resumeFromOffset = session.downloadedBytes
          needsChunkedRetry = true
        }

        if (needsChunkedRetry && !session.cancelled.get()) {
          val okHeaderChunk =
            downloadInBoundedChunks(
              session = session,
              initialOffset = resumeFromOffset,
              useRangeQueryParam = false,
            )
          if (okHeaderChunk || session.cancelled.get()) return@Thread

          val okParamChunk =
            downloadInBoundedChunks(
              session = session,
              initialOffset = session.downloadedBytes,
              useRangeQueryParam = true,
            )
          if (okParamChunk || session.cancelled.get()) return@Thread

          synchronized(session.lock) {
            val statusCode = session.upstreamStatus.takeIf { it >= 400 } ?: lastErrorStatus
            if (statusCode >= 400) {
              session.upstreamStatus = statusCode
              session.failedReason = "Upstream media HTTP $statusCode"
            } else {
              session.failedReason = lastErrorMsg ?: "Upstream stream interrupted"
            }
            session.lock.notifyAll()
          }
        }
      } catch (t: Throwable) {
        if (!session.cancelled.get()) {
          synchronized(session.lock) {
            session.failedReason = t.message ?: "Upstream stream interrupted"
            session.lock.notifyAll()
          }
        }
      }
    }.apply {
      name = "SyncWaveStreamPrefetch-${session.stream.videoId}"
      isDaemon = true
      start()
    }
  }

  /**
   * Awaits initial stream readiness (or failure) up to [timeoutMs].
   * Returns true if at least metadata + first bytes are available or complete.
   */
  fun awaitInitialReady(session: BufferSession, timeoutMs: Long = 6_500L): Boolean {
    val deadline = System.currentTimeMillis() + timeoutMs
    synchronized(session.lock) {
      while (!session.cancelled.get() &&
        session.failedReason == null &&
        !session.isComplete &&
        session.downloadedBytes == 0L
      ) {
        val rem = deadline - System.currentTimeMillis()
        if (rem <= 0L) break
        session.lock.wait(minOf(rem, 150L))
      }
      return session.failedReason == null && (session.downloadedBytes > 0L || session.isComplete)
    }
  }

  /**
   * Streams requested [range] from local buffer file to [out].
   * Returns false if caller should fall back to direct upstream passthrough (e.g., far-ahead seek).
   */
  fun tryServeFromBuffer(
    session: BufferSession,
    range: ByteRange?,
    isHead: Boolean,
    isServerRunning: () -> Boolean,
    out: OutputStream,
  ): Boolean {
    session.lastAccessedMs = System.currentTimeMillis()
    val start = range?.start ?: 0L
    synchronized(session.lock) {
      // If browser seeks far ahead before prefetch reaches that offset, use direct range passthrough
      if (!session.isComplete && start > session.downloadedBytes + 1024L * 1024L) {
        return false
      }
      if (session.failedReason != null && session.downloadedBytes <= start) {
        return false
      }
      if (session.totalBytes == null && start > 0L && !session.isComplete && session.failedReason == null) {
        val waitDeadline = System.currentTimeMillis() + 2_500L
        while (!session.cancelled.get() &&
          isServerRunning() &&
          session.totalBytes == null &&
          !session.isComplete &&
          session.failedReason == null
        ) {
          val rem = waitDeadline - System.currentTimeMillis()
          if (rem <= 0L) break
          session.lock.wait(minOf(rem, 150L))
        }
      }
    }

    val total = session.totalBytes
    if (total != null && start >= total && total > 0L) {
      val header =
        StringBuilder()
          .append("HTTP/1.1 416 Range Not Satisfiable\r\n")
          .append("Content-Range: bytes */").append(total).append("\r\n")
          .append("Access-Control-Allow-Origin: *\r\n")
          .append("Connection: close\r\n\r\n")
          .toString()
      out.write(header.toByteArray(java.nio.charset.StandardCharsets.UTF_8))
      out.flush()
      return true
    }

    val effectiveEnd: Long? =
      when {
        range?.endInclusive != null && total != null -> minOf(range.endInclusive, total - 1L)
        range?.endInclusive != null -> range.endInclusive
        total != null -> total - 1L
        else -> null
      }

    // Never return 200 OK for a mid-file byte offset when total and end are both unknown
    if (range != null && start > 0L && total == null && effectiveEnd == null) {
      return false
    }

    val isPartial = range != null && effectiveEnd != null
    val statusText = if (isPartial) "206 Partial Content" else "200 OK"
    val contentLength =
      if (effectiveEnd != null) (effectiveEnd - start + 1L).coerceAtLeast(0L) else null

    val headerBuilder =
      StringBuilder()
        .append("HTTP/1.1 ").append(statusText).append("\r\n")
        .append("Content-Type: ").append(session.contentType).append("\r\n")
        .append("Accept-Ranges: bytes\r\n")
        .append("Cache-Control: no-store\r\n")
        .append("Access-Control-Allow-Origin: *\r\n")
        .append("Access-Control-Expose-Headers: X-Relay-Error, X-Relay-Source, X-Relay-Mime\r\n")
        .append("X-Relay-Source: HostBuffer\r\n")
        .append("X-Relay-Mime: ").append(session.contentType).append("\r\n")
    if (isPartial && effectiveEnd != null) {
      headerBuilder.append("Content-Range: bytes ").append(start).append('-').append(effectiveEnd)
        .append('/').append(total?.toString() ?: "*").append("\r\n")
    }
    if (contentLength != null) {
      headerBuilder.append("Content-Length: ").append(contentLength).append("\r\n")
    }
    headerBuilder.append("Connection: close\r\n\r\n")
    out.write(headerBuilder.toString().toByteArray(java.nio.charset.StandardCharsets.UTF_8))
    if (isHead) {
      out.flush()
      return true
    }

    RandomAccessFile(session.file, "r").use { raf ->
      raf.seek(start)
      var pos = start
      val readBuf = ByteArray(32 * 1024)
      while (isServerRunning() && !session.cancelled.get()) {
        val targetEnd =
          effectiveEnd ?: synchronized(session.lock) {
            if (session.isComplete) (session.downloadedBytes - 1L) else null
          }
        if (targetEnd != null && pos > targetEnd) break

        var avail: Long
        var done: Boolean
        var err: String?
        synchronized(session.lock) {
          avail = session.downloadedBytes
          done = session.isComplete
          err = session.failedReason
          while (!session.cancelled.get() && isServerRunning() && avail <= pos && !done && err == null) {
            session.lock.wait(150L)
            avail = session.downloadedBytes
            done = session.isComplete
            err = session.failedReason
          }
        }
        if (err != null && avail <= pos) break
        if (avail <= pos && done) break

        val remainingInWindow =
          if (targetEnd != null) minOf(avail - pos, (targetEnd - pos) + 1L) else (avail - pos)
        if (remainingInWindow <= 0L) {
          if (done) break else continue
        }
        val toRead = minOf(readBuf.size.toLong(), remainingInWindow).toInt()
        val n = raf.read(readBuf, 0, toRead)
        if (n <= 0) break
        out.write(readBuf, 0, n)
        pos += n
      }
    }
    out.flush()
    return true
  }
}
