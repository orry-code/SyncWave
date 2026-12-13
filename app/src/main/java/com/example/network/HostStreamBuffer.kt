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
    @Volatile var totalBytes: Long? = stream.contentLength
    @Volatile var downloadedBytes: Long = 0L
    @Volatile var contentType: String = stream.mimeType
    @Volatile var upstreamStatus: Int = 200
    @Volatile var isComplete: Boolean = false
    @Volatile var failedReason: String? = null
    val cancelled = AtomicBoolean(false)
    @Volatile var lastAccessedMs: Long = System.currentTimeMillis()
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

  private fun startDownloaderThread(session: BufferSession) {
    Thread {
      try {
        opener(session.stream, "bytes=0-", false, false).use { resp ->
          if (!resp.isSuccessful && resp.code != 206) {
            session.upstreamStatus = resp.code
            session.failedReason = "Upstream media HTTP ${resp.code}"
            synchronized(session.lock) { session.lock.notifyAll() }
            return@use
          }
          val rawCt = resp.header("Content-Type")?.trim().orEmpty()
          if (rawCt.startsWith("audio/", ignoreCase = true) || rawCt.startsWith("video/", ignoreCase = true)) {
            session.contentType = rawCt
          }
          val totalFromRange =
            resp.header("Content-Range")?.substringAfterLast('/')?.trim()?.toLongOrNull()
          val cl = resp.header("Content-Length")?.toLongOrNull()
          session.totalBytes = totalFromRange ?: cl ?: session.stream.contentLength
          session.upstreamStatus = resp.code

          val bodyStream = resp.body?.byteStream()
          if (bodyStream == null) {
            session.failedReason = "Empty upstream media body"
            synchronized(session.lock) { session.lock.notifyAll() }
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
            synchronized(session.lock) {
              if (session.totalBytes == null || session.downloadedBytes > 0L) {
                session.totalBytes = session.downloadedBytes
              }
              session.isComplete = true
              session.lock.notifyAll()
            }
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
  fun awaitInitialReady(session: BufferSession, timeoutMs: Long = 5_000L): Boolean {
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
      if (!session.isComplete && start > session.downloadedBytes + 512L * 1024L) {
        return false
      }
      if (session.failedReason != null && session.downloadedBytes <= start) {
        return false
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

    val isPartial = range != null && total != null && effectiveEnd != null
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
    if (isPartial && total != null && effectiveEnd != null) {
      headerBuilder.append("Content-Range: bytes ").append(start).append('-').append(effectiveEnd)
        .append('/').append(total).append("\r\n")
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
