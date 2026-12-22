package com.kazamakaede.moyureader.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

fun storeCoverKey(bookId: String): String = "book:${bookId.trim()}"

data class StoreStatus(
  val version: String,
  val saveDir: String,
  val locked: Boolean
)

data class StoreSearchItem(
  val bookId: String,
  val title: String,
  val author: String,
  val abstract: String,
  val category: String,
  val tags: List<String>,
  val coverUrl: String,
  val wordCount: Int,
  val score: Double?,
  val readCountText: String
)

data class StoreBookDetail(
  val bookId: String,
  val title: String,
  val originalTitle: String,
  val author: String,
  val description: String,
  val tags: List<String>,
  val coverUrl: String,
  val finished: Boolean,
  val chapterCount: Int,
  val wordCount: Int,
  val category: String,
  val readCountText: String,
  val score: Double?
)

data class StoreJob(
  val id: String,
  val bookId: String,
  val state: String,
  val title: String,
  val message: String,
  val groupDone: Int,
  val groupTotal: Int,
  val savedChapters: Int,
  val chapterTotal: Int
)

data class StoreLibraryRow(
  val kind: String,
  val name: String,
  val relPath: String,
  val ext: String,
  val size: Long,
  val modifiedMs: Long?
)

data class StoreLibraryPage(
  val root: String,
  val path: String,
  val items: List<StoreLibraryRow>,
  val running: Boolean
)

class StoreException(message: String) : Exception(message)

fun storeErrorMessage(error: Throwable): String = when (error) {
  is StoreException -> error.message ?: "书城请求失败"
  is UnknownHostException -> "无法连接书城服务，请检查网络或服务地址"
  is SocketTimeoutException -> "书城服务响应超时，请稍后重试"
  is IOException -> "无法连接书城服务：${error.message ?: "网络错误"}"
  else -> error.message ?: "书城请求失败"
}

class StoreClient(
  private val settings: SyncSettings,
  private val cache: StoreCache? = null
) {
  private val http = OkHttpClient.Builder()
    .connectTimeout(6, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

  private val downloadHttp = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(180, TimeUnit.SECONDS)
    .writeTimeout(15, TimeUnit.SECONDS)
    .build()

  private val jsonType = "application/json; charset=utf-8".toMediaType()
  private val previewCache = ConcurrentHashMap<String, StoreBookDetail>()

  fun isConfigured(): Boolean = settings.storePassword.isNotBlank()

  suspend fun getStatus(): StoreStatus {
    val result = executeText(http, request(buildUrl(listOf("api", "status"))).get().build())
    val json = parseJson(ensureOk(result))
    return StoreStatus(
      version = json.text("version"),
      saveDir = json.text("save_dir"),
      locked = json.optBoolean("locked")
    )
  }

  suspend fun search(query: String): List<StoreSearchItem> {
    val url = buildUrl(listOf("api", "search"), mapOf("q" to query))
    val result = executeText(http, request(url).get().build())
    val json = parseJson(ensureOk(result))
    val items = json.optJSONArray("items") ?: JSONArray()
    val out = ArrayList<StoreSearchItem>(items.length())
    for (i in 0 until items.length()) {
      val item = items.optJSONObject(i) ?: continue
      val bookId = item.text("book_id").trim()
      if (bookId.isEmpty()) continue
      val raw = item.optJSONObject("raw") ?: JSONObject()
      out.add(
        StoreSearchItem(
          bookId = bookId,
          title = item.text("title").ifBlank { raw.text("book_name") }.trim(),
          author = item.text("author").ifBlank { raw.text("author") }.trim(),
          abstract = raw.text("abstract").ifBlank { raw.text("book_abstract_v2") }.trim(),
          category = raw.text("category").trim(),
          tags = parseTags(raw.opt("tags")),
          coverUrl = raw.text("thumb_url")
            .ifBlank { raw.text("detail_page_thumb_url") }
            .ifBlank { raw.text("expand_thumb_url") }
            .trim(),
          wordCount = optIntLoose(raw, "word_number"),
          score = optDoubleLoose(raw, "score"),
          readCountText = raw.text("read_cnt_text").trim()
        )
      )
    }
    return out
  }

  suspend fun preview(bookId: String, forceRefresh: Boolean = false): StoreBookDetail {
    if (!forceRefresh) previewCache[bookId]?.let { return it }
    val url = buildUrl(listOf("api", "preview", bookId))
    val result = executeText(http, request(url).get().build())
    val json = parseJson(ensureOk(result))
    val detail = StoreBookDetail(
      bookId = json.text("book_id").ifBlank { bookId },
      title = json.text("book_name").trim().ifBlank { json.text("original_book_name").trim() },
      originalTitle = json.text("original_book_name").trim(),
      author = json.text("author").trim(),
      description = json.text("description").trim(),
      tags = parseTags(json.opt("tags")),
      coverUrl = json.text("cover_url").ifBlank { json.text("detail_cover_url") }.trim(),
      finished = json.optBoolean("finished", false),
      chapterCount = optIntLoose(json, "chapter_count"),
      wordCount = optIntLoose(json, "word_count"),
      category = json.text("category").trim(),
      readCountText = json.text("read_count_text").trim(),
      score = optDoubleLoose(json, "score")
    )
    previewCache[bookId] = detail
    return detail
  }

  suspend fun setNovelFormat(format: String = "epub") {
    val payload = JSONObject()
      .put("novel_format", format)
      .put("ask_format_after_download", false)
    val result = executeText(
      http,
      request(buildUrl(listOf("api", "config")))
        .post(payload.toString().toRequestBody(jsonType))
        .build()
    )
    ensureOk(result)
  }

  suspend fun createJob(bookId: String): StoreJob {
    val payload = JSONObject().put("book_id", bookId)
    val result = executeText(
      http,
      request(buildUrl(listOf("api", "jobs")))
        .post(payload.toString().toRequestBody(jsonType))
        .build()
    )
    return parseJob(parseJson(ensureOk(result)))
  }

  suspend fun getJob(id: String): StoreJob? {
    val url = buildUrl(listOf("api", "jobs"), mapOf("id" to id))
    val result = executeText(http, request(url).get().build())
    val json = parseJson(ensureOk(result))
    val items = json.optJSONArray("items") ?: return null
    var fallback: JSONObject? = null
    for (i in 0 until items.length()) {
      val obj = items.optJSONObject(i) ?: continue
      if (fallback == null) fallback = obj
      if (obj.text("id") == id) return parseJob(obj)
    }
    return fallback?.let { parseJob(it) }
  }

  suspend fun cancelJob(id: String) {
    val result = executeText(
      http,
      request(buildUrl(listOf("api", "jobs", id, "cancel")))
        .post("{}".toRequestBody(jsonType))
        .build()
    )
    ensureOk(result)
  }

  suspend fun library(
    path: String = "",
    name: String = "",
    start: Boolean = true
  ): StoreLibraryPage {
    val query = LinkedHashMap<String, String?>()
    if (path.isNotBlank()) query["path"] = path
    if (name.isNotBlank()) query["name"] = name
    query["start"] = if (start) "true" else "false"
    val result = executeText(
      http,
      request(buildUrl(listOf("api", "library"), query)).get().build()
    )
    val json = parseJson(ensureOk(result))
    val itemsJson = json.optJSONArray("items") ?: JSONArray()
    val items = ArrayList<StoreLibraryRow>(itemsJson.length())
    for (i in 0 until itemsJson.length()) {
      val item = itemsJson.optJSONObject(i) ?: continue
      items.add(
        StoreLibraryRow(
          kind = item.text("kind"),
          name = item.text("name"),
          relPath = item.text("rel_path"),
          ext = item.text("ext").lowercase(),
          size = item.optLong("size"),
          modifiedMs = if (item.has("modified_ms") && !item.isNull("modified_ms")) {
            item.optLong("modified_ms")
          } else {
            null
          }
        )
      )
    }
    return StoreLibraryPage(
      root = json.text("root"),
      path = json.text("path"),
      items = items,
      running = json.optBoolean("running", false)
    )
  }

  suspend fun downloadFile(relPath: String): ByteArray {
    val url = buildUrl(listOf("download", relPath))
    val bytes = executeBytes(downloadHttp, request(url).get().build(), MAX_DOWNLOAD_BYTES)
    if (bytes.isEmpty()) throw StoreException("下载到的文件为空")
    return bytes
  }

  fun cachedCoverBytes(url: String, cacheKey: String = url.trim()): ByteArray? {
    val storeCache = cache ?: return null
    val key = cacheKey.trim().ifEmpty { url.trim() }
    if (key.isEmpty()) return null
    storeCache.readCover(key)?.let { return it }
    val rawUrl = url.trim()
    if (rawUrl.isNotEmpty() && rawUrl != key) {
      storeCache.readCover(rawUrl)?.let { bytes ->
        storeCache.writeCover(key, bytes)
        return bytes
      }
    }
    val resolved = resolveExternalUrl(rawUrl) ?: return null
    val legacyKey = resolved.toString()
    if (legacyKey == key || legacyKey == rawUrl) return null
    val legacy = storeCache.readCover(legacyKey) ?: return null
    storeCache.writeCover(key, legacy)
    return legacy
  }

  suspend fun fetchImage(url: String, cacheKey: String = url.trim()): ByteArray {
    val resolved = resolveExternalUrl(url) ?: throw StoreException("封面地址无效")
    val key = cacheKey.trim().ifEmpty { url.trim() }
    cache?.let { storeCache ->
      val cached = withContext(Dispatchers.IO) { cachedCoverBytes(url, key) }
      if (cached != null && cached.isNotEmpty()) return cached
    }
    val builder = Request.Builder().url(resolved)
    if (isUnderStoreBase(resolved)) {
      val password = settings.storePassword.trim()
      if (password.isNotEmpty()) builder.header("x-tomato-password", password)
    }
    val bytes = executeBytes(http, builder.get().build(), MAX_IMAGE_BYTES)
    cache?.let { storeCache ->
      withContext(Dispatchers.IO) { storeCache.writeCover(key, bytes) }
    }
    return bytes
  }

  private fun baseUrl(): HttpUrl {
    val raw = settings.storeServerUrl.trim().trimEnd('/')
    if (!raw.startsWith("http://") && !raw.startsWith("https://")) {
      throw StoreException("书城服务地址必须是 http(s) 链接")
    }
    return raw.toHttpUrlOrNull() ?: throw StoreException("书城服务地址无效，请检查设置")
  }

  private fun buildUrl(
    pathSegments: List<String>,
    query: Map<String, String?> = emptyMap()
  ): HttpUrl {
    val builder = baseUrl().newBuilder()
    pathSegments.forEach { segment ->
      segment.split('/').forEach { part -> if (part.isNotEmpty()) builder.addPathSegment(part) }
    }
    query.forEach { (key, value) -> if (value != null) builder.addQueryParameter(key, value) }
    return builder.build()
  }

  private fun resolveExternalUrl(raw: String): HttpUrl? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
      return trimmed.toHttpUrlOrNull()
    }
    val base = runCatching { baseUrl() }.getOrNull() ?: return null
    val basePath = base.encodedPath.trimEnd('/')
    val normalized = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
    val fullPath = if (basePath.isNotEmpty() && !normalized.startsWith("$basePath/")) {
      basePath + normalized
    } else {
      normalized
    }
    return base.newBuilder().encodedPath(fullPath).build()
  }

  private fun isUnderStoreBase(url: HttpUrl): Boolean {
    val base = runCatching { baseUrl() }.getOrNull() ?: return false
    if (url.host != base.host || url.port != base.port || url.scheme != base.scheme) return false
    val basePath = base.encodedPath.trimEnd('/')
    return basePath.isEmpty() || url.encodedPath == basePath || url.encodedPath.startsWith("$basePath/")
  }

  private fun request(url: HttpUrl): Request.Builder {
    val builder = Request.Builder().url(url).header("Accept", "application/json, */*")
    val password = settings.storePassword.trim()
    if (password.isNotEmpty()) builder.header("x-tomato-password", password)
    return builder
  }

  private suspend fun executeText(client: OkHttpClient, request: Request): HttpResult =
    suspendCancellableCoroutine { cont ->
      val call = client.newCall(request)
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
          if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
          try {
            response.use { r ->
              val text = r.body?.string().orEmpty()
              if (cont.isActive) cont.resume(HttpResult(r.code, text))
            }
          } catch (error: Exception) {
            if (cont.isActive) cont.resumeWithException(error)
          }
        }
      })
    }

  private suspend fun executeBytes(
    client: OkHttpClient,
    request: Request,
    maxBytes: Int
  ): ByteArray = suspendCancellableCoroutine { cont ->
    val call = client.newCall(request)
    cont.invokeOnCancellation { call.cancel() }
    call.enqueue(object : Callback {
      override fun onFailure(call: Call, e: IOException) {
        if (cont.isActive) cont.resumeWithException(e)
      }

      override fun onResponse(call: Call, response: Response) {
        try {
          response.use { r ->
            if (!r.isSuccessful) {
              val text = r.body?.string().orEmpty()
              if (cont.isActive) {
                cont.resumeWithException(StoreException(mapError(r.code, text)))
              }
              return
            }
            val body = r.body ?: throw StoreException("书城返回了空内容")
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            body.byteStream().use { stream ->
              while (true) {
                if (!cont.isActive) return
                val read = stream.read(buffer)
                if (read < 0) break
                if (out.size() + read > maxBytes) {
                  throw StoreException("文件超过大小限制")
                }
                out.write(buffer, 0, read)
              }
            }
            if (cont.isActive) cont.resume(out.toByteArray())
          }
        } catch (error: Exception) {
          if (cont.isActive) cont.resumeWithException(error)
        }
      }
    })
  }

  private fun ensureOk(result: HttpResult): String {
    if (result.code !in 200..299) throw StoreException(mapError(result.code, result.text))
    return result.text
  }

  private fun mapError(code: Int, raw: String): String {
    val detail = runCatching {
      val obj = JSONObject(raw)
      obj.text("error").ifBlank {
        obj.text("message").ifBlank { obj.text("detail") }
      }
    }.getOrDefault("").ifBlank { raw.trim().take(200) }
    return when (code) {
      401 -> "书城访问密码不正确"
      403 -> "书城服务拒绝访问，请检查服务地址"
      404 -> detail.ifBlank { "书城接口不存在" }
      429 -> detail.ifBlank { "书城已有下载任务在进行，请稍候" }
      else -> detail.ifBlank { "书城请求失败（HTTP $code）" }
    }
  }

  private fun parseJson(text: String): JSONObject = try {
    JSONObject(text)
  } catch (_: Exception) {
    throw StoreException("书城返回了无法解析的数据")
  }

  private fun JSONObject.text(key: String): String {
    if (!has(key) || isNull(key)) return ""
    val value = opt(key) ?: return ""
    val result = value.toString().trim()
    return if (result == "null") "" else result
  }

  private fun JSONArray.text(index: Int): String {
    if (index < 0 || index >= length() || isNull(index)) return ""
    val value = opt(index) ?: return ""
    val result = value.toString().trim()
    return if (result == "null") "" else result
  }

  private fun parseJob(obj: JSONObject): StoreJob {
    val progress = obj.optJSONObject("progress") ?: JSONObject()
    return StoreJob(
      id = obj.text("id"),
      bookId = obj.text("book_id"),
      state = obj.text("state").lowercase(),
      title = obj.text("title").ifBlank { obj.text("book_name") }.trim(),
      message = obj.text("message").trim(),
      groupDone = optIntLoose(progress, "group_done"),
      groupTotal = optIntLoose(progress, "group_total"),
      savedChapters = optIntLoose(progress, "saved_chapters"),
      chapterTotal = optIntLoose(progress, "chapter_total")
    )
  }

  private fun parseTags(value: Any?): List<String> = when (value) {
    is JSONArray -> (0 until value.length())
      .mapNotNull { index -> value.text(index).trim().takeIf { it.isNotEmpty() } }
    is String -> value.split(',', '，', '|')
      .map { it.trim() }
      .filter { it.isNotEmpty() }
    else -> emptyList()
  }

  private fun optIntLoose(json: JSONObject, key: String): Int {
    if (!json.has(key) || json.isNull(key)) return 0
    return when (val value = json.opt(key)) {
      is Number -> value.toInt()
      is String -> value.trim().toDoubleOrNull()?.toInt() ?: 0
      else -> 0
    }
  }

  private fun optDoubleLoose(json: JSONObject, key: String): Double? {
    if (!json.has(key) || json.isNull(key)) return null
    return when (val value = json.opt(key)) {
      is Number -> value.toDouble()
      is String -> value.trim().toDoubleOrNull()
      else -> null
    }
  }

  private data class HttpResult(val code: Int, val text: String)

  companion object {
    private const val MAX_DOWNLOAD_BYTES = 80 * 1024 * 1024
    private const val MAX_IMAGE_BYTES = 8 * 1024 * 1024
  }
}
