package com.kazamakaede.moyureader.data

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FanqieRankSource {
  private val http = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(15, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  private data class CacheEntry(val ids: List<String>, val fetchedAt: Long)

  private val cache = ConcurrentHashMap<String, CacheEntry>()

  suspend fun rankIds(channel: Int, listType: Int): List<String> {
    val key = "${channel}_${listType}"
    val now = System.currentTimeMillis()
    cache[key]?.let { entry ->
      if (now - entry.fetchedAt < CACHE_TTL_MS && entry.ids.isNotEmpty()) return entry.ids
    }
    val request = Request.Builder()
      .url("https://fanqienovel.com/rank/$key")
      .header("User-Agent", DESKTOP_UA)
      .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
      .header("Accept-Language", "zh-CN,zh;q=0.9")
      .build()
    val html = fetchText(request)
    val ids = BOOK_LINK_REGEX.findAll(html)
      .map { it.groupValues[1] }
      .distinct()
      .take(10)
      .toList()
    if (ids.isEmpty()) throw IOException("未解析到榜单书籍，请稍后重试")
    cache[key] = CacheEntry(ids, now)
    return ids
  }

  private suspend fun fetchText(request: Request): String = suspendCancellableCoroutine { cont ->
    val call = http.newCall(request)
    cont.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (cont.isActive) cont.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        try {
          response.use { r ->
            if (!r.isSuccessful) throw IOException("榜单请求失败（HTTP ${r.code}）")
            val text = r.body?.string().orEmpty()
            if (cont.isActive) cont.resume(text)
          }
        } catch (error: Exception) {
          if (cont.isActive) cont.resumeWithException(error)
        }
      }
    })
  }

  companion object {
    private const val CACHE_TTL_MS = 10 * 60 * 1000L
    private val BOOK_LINK_REGEX = Regex("/page/(\\d{6,})")
    private const val DESKTOP_UA =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
  }
}
