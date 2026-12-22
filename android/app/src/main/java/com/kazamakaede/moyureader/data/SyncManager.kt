package com.kazamakaede.moyureader.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class SyncManager(
  private val db: LibraryDatabase,
  private val settings: SyncSettings
) {
  private val client = OkHttpClient.Builder()
    .connectTimeout(4, TimeUnit.SECONDS)
    .readTimeout(8, TimeUnit.SECONDS)
    .writeTimeout(8, TimeUnit.SECONDS)
    .build()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mutex = Mutex()
  private val jsonType = "application/json; charset=utf-8".toMediaType()
  private var pushJob: Job? = null
  private var status = "idle"
  private var message = ""
  private val _state = MutableStateFlow(buildState())
  val state: StateFlow<SyncUiState> = _state

  fun refreshState() {
    _state.value = buildState()
  }

  fun getSyncCode(): String = settings.syncCode

  fun onLocalProgressChanged(bookId: String) {
    if (bookId.isBlank() || settings.syncCode.isBlank()) return
    settings.addPendingId(bookId)
    pushJob?.cancel()
    pushJob = scope.launch {
      delay(1500)
      syncNow()
    }
  }

  fun triggerSync() {
    scope.launch { syncNow() }
  }

  suspend fun syncBeforeOpen(): SyncActionResult? {
    if (settings.syncCode.isBlank()) return null
    return withTimeoutOrNull(1500) { syncNow() }
  }

  suspend fun syncNow(): SyncActionResult {
    return withContext(Dispatchers.IO) {
      mutex.withLock { runSyncLocked() }
    }
  }

  suspend fun saveSettings(
    serverUrlRaw: String,
    deviceNameRaw: String,
    syncCodeRaw: String?
  ): SyncActionResult = withContext(Dispatchers.IO) {
    val server = normalizeServerUrl(serverUrlRaw)
      ?: return@withContext SyncActionResult(false, "同步服务地址必须是 http(s) 链接")
    val name = deviceNameRaw.trim().take(100)
    if (name.isBlank()) return@withContext SyncActionResult(false, "请输入设备名称")
    val code = syncCodeRaw?.trim()?.take(512) ?: ""
    val codeChanged = code.isNotEmpty() && code != settings.syncCode
    val urlChanged = server != settings.serverUrl
    settings.serverUrl = server
    settings.deviceName = name
    if (code.isNotEmpty()) settings.syncCode = code
    if (codeChanged || urlChanged) {
      settings.lastSyncRevision = 0
      settings.lastSyncAt = 0
      settings.setPendingIds(db.allProgressIds())
    }
    setStatus("idle", "")
    SyncActionResult(true, "同步设置已保存")
  }

  suspend fun createSpace(serverUrlRaw: String, deviceNameRaw: String): SyncActionResult =
    withContext(Dispatchers.IO) {
      val server = normalizeServerUrl(serverUrlRaw)
        ?: return@withContext SyncActionResult(false, "同步服务地址必须是 http(s) 链接")
      val name = deviceNameRaw.trim().take(100)
      if (name.isBlank()) return@withContext SyncActionResult(false, "请输入设备名称")
      try {
        val request = Request.Builder()
          .url("$server/api/v1/spaces")
          .post("{}".toRequestBody(jsonType))
          .build()
        val json = JSONObject(execute(request))
        val code = json.optString("syncCode").trim()
        if (!code.startsWith("ms1.")) throw IOException("服务端返回的同步码无效")
        settings.serverUrl = server
        settings.syncCode = code
        settings.deviceName = name
        settings.lastSyncRevision = 0
        settings.lastSyncAt = 0
        settings.setPendingIds(db.allProgressIds())
        val msg = "已生成同步码，请在另一端填写同一个同步码"
        setStatus("idle", msg)
        SyncActionResult(true, msg, code)
      } catch (error: Exception) {
        val msg = "生成同步码失败：${formatError(error)}"
        setStatus("error", msg)
        SyncActionResult(false, msg)
      }
    }

  private suspend fun runSyncLocked(): SyncActionResult {
    val code = settings.syncCode.trim()
    if (code.isEmpty()) return SyncActionResult(false, "请先填写同步码")
    val server = normalizeServerUrl(settings.serverUrl)
      ?: return SyncActionResult(false, "同步服务地址无效")
    setStatus("syncing", "正在同步…")
    return try {
      var applied = 0
      val since = settings.lastSyncRevision
      val pullRequest = Request.Builder()
        .url("$server/api/v1/progress?since=$since")
        .header("Authorization", "Bearer $code")
        .get()
        .build()
      val pullJson = JSONObject(execute(pullRequest))
      val revision = pullJson.optLong("revision", since)
      val records = pullJson.optJSONArray("records") ?: JSONArray()
      for (index in 0 until records.length()) {
        val record = parseRecord(records.optJSONObject(index)) ?: continue
        if (db.applyRemoteProgress(record)) applied += 1
      }
      if (revision > settings.lastSyncRevision) settings.lastSyncRevision = revision

      val pending = settings.pendingIds()
      val remaining = ArrayList<String>()
      var pushError: Exception? = null
      for ((index, bookId) in pending.withIndex()) {
        val record = db.getProgress(bookId)
        if (record == null) continue
        try {
          val body = JSONObject().apply {
            put("bookId", record.bookId)
            put("title", record.title)
            put("chapter", record.chapter)
            put("chapterTitle", record.chapterTitle)
            put("ratio", record.ratio)
            put("totalChapters", record.totalChapters)
            put("updatedAt", record.updatedAt)
            put("deviceId", record.deviceId)
            put("deviceName", record.deviceName)
          }.toString()
          val request = Request.Builder()
            .url("$server/api/v1/progress/${encodeSegment(bookId)}")
            .header("Authorization", "Bearer $code")
            .put(body.toRequestBody(jsonType))
            .build()
          val response = JSONObject(execute(request))
          val responseRevision = response.optLong("revision", settings.lastSyncRevision)
          if (responseRevision > settings.lastSyncRevision) {
            settings.lastSyncRevision = responseRevision
          }
          if (response.has("accepted") && !response.optBoolean("accepted", true)) {
            parseRecord(response.optJSONObject("record"))?.let { db.applyRemoteProgress(it) }
          }
        } catch (error: Exception) {
          pushError = error
          remaining.addAll(pending.subList(index, pending.size))
          break
        }
      }
      settings.setPendingIds(remaining)
      if (pushError != null) {
        val msg = "同步失败：${formatError(pushError)}"
        setStatus("error", msg)
        return SyncActionResult(false, msg)
      }
      settings.lastSyncAt = System.currentTimeMillis()
      val msg = when {
        applied > 0 -> "已同步，更新了 $applied 条进度"
        else -> "进度已是最新"
      }
      setStatus("ok", msg)
      SyncActionResult(true, msg)
    } catch (error: Exception) {
      val msg = "同步失败：${formatError(error)}"
      setStatus("error", msg)
      SyncActionResult(false, msg)
    }
  }

  private suspend fun execute(request: Request): String = suspendCancellableCoroutine { continuation ->
    val call = client.newCall(request)
    continuation.invokeOnCancellation { runCatching { call.cancel() } }
    call.enqueue(object : Callback {
      override fun onFailure(call: Call, error: IOException) {
        if (continuation.isActive) continuation.resumeWithException(error)
      }

      override fun onResponse(call: Call, response: Response) {
        val body: String
        val result: Result<String> = runCatching {
          response.use {
            val text = it.body?.string().orEmpty()
            if (!it.isSuccessful) {
              throw IOException("HTTP ${it.code} ${text.replace(Regex("\\s+"), " ").trim().take(120)}")
            }
            text
          }
        }
        result.fold(
          onSuccess = { bodyValue -> if (continuation.isActive) continuation.resume(bodyValue) },
          onFailure = { error -> if (continuation.isActive) continuation.resumeWithException(error) }
        )
      }
    })
  }

  private fun setStatus(newStatus: String, newMessage: String) {
    status = newStatus
    message = newMessage
    refreshState()
  }

  private fun buildState(): SyncUiState = SyncUiState(
    serverUrl = settings.serverUrl,
    deviceName = settings.deviceName,
    configured = settings.syncCode.isNotBlank(),
    status = status,
    message = message,
    lastSyncAt = settings.lastSyncAt.takeIf { it > 0 }
  )

  private fun parseRecord(json: JSONObject?): ReadingProgress? {
    if (json == null) return null
    val bookId = json.optString("bookId").trim()
    if (bookId.isEmpty()) return null
    val chapter = json.optInt("chapter", -1)
    val updatedAt = json.optLong("updatedAt", -1L)
    if (chapter < 0 || updatedAt < 0) return null
    val ratio = json.optDouble("ratio", 0.0).let { if (it.isFinite()) it.coerceIn(0.0, 1.0) else 0.0 }
    return ReadingProgress(
      bookId = bookId.take(256),
      title = json.optString("title").trim().take(300),
      chapter = chapter,
      chapterTitle = json.optString("chapterTitle").trim().take(200),
      ratio = ratio,
      totalChapters = json.optInt("totalChapters", 0).coerceAtLeast(0),
      updatedAt = updatedAt,
      deviceId = json.optString("deviceId").trim().take(128),
      deviceName = json.optString("deviceName").trim().take(100)
    )
  }

  private fun normalizeServerUrl(raw: String): String? {
    val trimmed = raw.trim().ifBlank { SyncSettings.DEFAULT_SERVER_URL }
    val url = trimmed.toHttpUrlOrNull() ?: return null
    if (url.scheme != "http" && url.scheme != "https") return null
    return url.toString().trimEnd('/')
  }

  private fun encodeSegment(value: String): String =
    URLEncoder.encode(value, "UTF-8").replace("+", "%20")

  private fun formatError(error: Throwable): String {
    return when (error) {
      is SocketTimeoutException -> "请求超时"
      is UnknownHostException -> "无法连接同步服务"
      is IOException -> {
        val msg = error.message?.trim().orEmpty()
        if (msg.isBlank() || msg == "Canceled" || msg == "timeout") "网络错误" else msg.take(160)
      }
      else -> error.message?.take(160) ?: "未知错误"
    }
  }
}
