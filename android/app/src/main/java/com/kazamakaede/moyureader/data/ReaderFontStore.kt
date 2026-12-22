package com.kazamakaede.moyureader.data

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

const val FONT_SYSTEM_SERIF = "system:serif"
const val FONT_SYSTEM_SANS = "system:sans"
const val READER_FONT_CATALOG_URL =
  "https://moyu.liaoym.cloud/fonts/index.json"
const val MAX_FONT_FILE_BYTES = 30L * 1024 * 1024

data class RemoteFontInfo(
  val id: String,
  val name: String,
  val author: String,
  val license: String,
  val file: String,
  val size: Long,
  val sha256: String,
  val previewFile: String
)

data class FontCatalogResult(
  val fonts: List<RemoteFontInfo>,
  val error: String? = null
)

data class ReaderFontImportResult(
  val ok: Boolean,
  val message: String,
  val fontId: String? = null
)

data class LocalFontInfo(
  val id: String,
  val label: String,
  val fileName: String,
  val size: Long
)

data class ReaderFont(
  val id: String,
  val label: String,
  val family: FontFamily,
  val cacheKey: String,
  val isCustom: Boolean
)

fun fontExtensionOf(fileName: String): String? {
  val ext = fileName.substringAfterLast('.', "").lowercase()
  return when (ext) {
    "ttf", "otf", "ttc" -> ext
    else -> null
  }
}

fun isSupportedFontFileName(fileName: String): Boolean = fontExtensionOf(fileName) != null

fun fontDisplayNameOf(fileName: String): String =
  fileName.substringBeforeLast('.').trim().ifBlank { "自定义字体" }

fun sanitizeFontBaseName(raw: String): String {
  val cleaned = raw.map { ch ->
    if (
      ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' || ch == '"' ||
      ch == '<' || ch == '>' || ch == '|' || ch.code < 0x20
    ) {
      '_'
    } else {
      ch
    }
  }.joinToString("").trim().trimEnd('.', ' ').take(60)
  return cleaned.ifBlank { "font" }
}

class ReaderFontStore(context: Context) {
  private val appContext = context.applicationContext
  private val fontsDir = File(appContext.filesDir, "fonts").apply { mkdirs() }
  private val previewsDir = File(fontsDir, "previews").apply { mkdirs() }
  private val catalogFile = File(fontsDir, "catalog.json")
  private val installedFile = File(fontsDir, "installed.json")

  private val http = OkHttpClient.Builder()
    .connectTimeout(8, TimeUnit.SECONDS)
    .readTimeout(25, TimeUnit.SECONDS)
    .followRedirects(true)
    .build()

  private val mainHandler = Handler(Looper.getMainLooper())
  private val familyCache = ConcurrentHashMap<String, FontFamily>()
  private val installedLock = Any()
  private var installed: MutableMap<String, InstalledRemoteFont> = loadInstalled()
  private var cachedCatalogMemory: List<RemoteFontInfo> = readCatalogFromDisk()

  private data class InstalledRemoteFont(
    val id: String,
    val name: String,
    val fileName: String,
    val size: Long
  )

  fun cachedCatalog(): List<RemoteFontInfo> = cachedCatalogMemory

  fun systemFonts(): List<Pair<String, String>> =
    listOf(FONT_SYSTEM_SERIF to "宋体", FONT_SYSTEM_SANS to "黑体")

  fun localFonts(): List<LocalFontInfo> {
    val files = fontsDir.listFiles().orEmpty()
      .filter { it.isFile && it.name.startsWith("local_") && isSupportedFontFileName(it.name) }
      .sortedBy { it.name.lowercase() }
    return files.map { file ->
      LocalFontInfo(
        id = "local:${file.name}",
        label = fontDisplayNameOf(file.name.removePrefix("local_")),
        fileName = file.name,
        size = file.length()
      )
    }
  }

  fun resolve(fontId: String): ReaderFont {
    val id = fontId.trim()
    if (id == FONT_SYSTEM_SANS) {
      return ReaderFont(
        id = FONT_SYSTEM_SANS,
        label = "黑体",
        family = FontFamily.SansSerif,
        cacheKey = FONT_SYSTEM_SANS,
        isCustom = false
      )
    }
    if (id.startsWith("remote:")) {
      val remoteId = id.removePrefix("remote:")
      val file = findRemoteFile(remoteId)
      if (file != null) {
        val label = installedLabel(remoteId) ?: cachedCatalogMemory
          .firstOrNull { it.id == remoteId }?.name
          ?: remoteId
        familyFor(file)?.let { family ->
          return ReaderFont(
            id = id,
            label = label,
            family = family,
            cacheKey = cacheKeyFor(file),
            isCustom = true
          )
        }
      }
    } else if (id.startsWith("local:")) {
      val fileName = id.removePrefix("local:")
      val file = File(fontsDir, fileName)
      if (file.isFile && isSupportedFontFileName(file.name)) {
        familyFor(file)?.let { family ->
          return ReaderFont(
            id = id,
            label = fontDisplayNameOf(file.name.removePrefix("local_")),
            family = family,
            cacheKey = cacheKeyFor(file),
            isCustom = true
          )
        }
      }
    }
    return ReaderFont(
      id = FONT_SYSTEM_SERIF,
      label = "宋体",
      family = FontFamily.Serif,
      cacheKey = FONT_SYSTEM_SERIF,
      isCustom = false
    )
  }

  suspend fun fetchCatalog(): FontCatalogResult {
    val url = READER_FONT_CATALOG_URL
    return try {
      val request = Request.Builder().url(url).header("Accept", "application/json").build()
      val text = withContext(Dispatchers.IO) { fetchText(request) }
      val fonts = parseCatalog(JSONObject(text))
      if (fonts.isEmpty()) throw IOException("字体库为空")
      withContext(Dispatchers.IO) {
        runCatching {
          val tmp = File(fontsDir, "catalog.json.tmp")
          tmp.writeText(text)
          if (catalogFile.exists()) catalogFile.delete()
          if (!tmp.renameTo(catalogFile)) {
            tmp.copyTo(catalogFile, overwrite = true)
            tmp.delete()
          }
        }
      }
      cachedCatalogMemory = fonts
      FontCatalogResult(fonts)
    } catch (error: Exception) {
      val cached = readCatalogFromDisk()
      cachedCatalogMemory = cached
      FontCatalogResult(cached, fontErrorMessage(error))
    }
  }

  fun isRemoteDownloaded(info: RemoteFontInfo): Boolean {
    val file = remoteTargetFile(info)
    return file.isFile && file.length() > 0
  }

  fun remoteFile(info: RemoteFontInfo): File? {
    val file = remoteTargetFile(info)
    return file.takeIf { it.isFile && it.length() > 0 }
  }

  fun cachedPreviewFile(info: RemoteFontInfo): File? {
    val ext = fontExtensionOf(info.previewFile) ?: return null
    val file = File(previewsDir, "preview_${safeId(info.id)}.$ext")
    return file.takeIf { it.isFile && it.length() > 0 }
  }

  suspend fun loadPreviewFont(info: RemoteFontInfo): File? {
    val ext = fontExtensionOf(info.previewFile) ?: return null
    val target = File(previewsDir, "preview_${safeId(info.id)}.$ext")
    if (target.isFile && target.length() > 0) return target
    return try {
      val url = baseUrl() + info.previewFile.trimStart('/')
      val bytes = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).build()
        executeBytes(request, MAX_PREVIEW_BYTES)
      }
      if (bytes.isEmpty()) return null
      withContext(Dispatchers.IO) {
        val tmp = File(previewsDir, "${target.name}.tmp")
        tmp.writeBytes(bytes)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
          tmp.copyTo(target, overwrite = true)
          tmp.delete()
        }
      }
      target
    } catch (_: Exception) {
      null
    }
  }

  suspend fun downloadRemoteFont(
    info: RemoteFontInfo,
    onProgress: (Float) -> Unit
  ): ReaderFontImportResult = withContext(Dispatchers.IO) {
    if (!isSupportedFontFileName(info.file)) {
      return@withContext ReaderFontImportResult(false, "字体文件格式不支持")
    }
    val target = remoteTargetFile(info)
    if (target.isFile && target.length() > 0 && (info.size <= 0 || target.length() == info.size)) {
      registerInstalled(info, target)
      return@withContext ReaderFontImportResult(true, "已下载完成", "remote:${info.id}")
    }
    val tmp = File(fontsDir, "${target.name}.tmp")
    try {
      val url = baseUrl() + info.file.trimStart('/')
      val request = Request.Builder().url(url).build()
      val call = http.newCall(request)
      coroutineContext.ensureActive()
      val bytes = suspendCancellableCoroutine<ByteArray> { cont ->
        cont.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
          override fun onFailure(call: Call, e: IOException) {
            if (cont.isActive) cont.resumeWithException(e)
          }

          override fun onResponse(call: Call, response: Response) {
            try {
              response.use { r ->
                if (!r.isSuccessful) throw IOException("字体下载失败（HTTP ${r.code}）")
                val body = r.body ?: throw IOException("字体下载失败")
                val total = body.contentLength().takeIf { it > 0 } ?: info.size
                if (total > MAX_FONT_FILE_BYTES) throw IOException("字体文件过大")
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(64 * 1024)
                var readTotal = 0L
                var lastPercent = -1
                val source = body.byteStream()
                source.use { input ->
                  while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    readTotal += read
                    if (readTotal > MAX_FONT_FILE_BYTES) throw IOException("字体文件过大")
                    out.write(buffer, 0, read)
                    if (total > 0) {
                      val pct = ((readTotal * 100) / total).toInt().coerceIn(0, 100)
                      if (pct != lastPercent) {
                        lastPercent = pct
                        postProgress(onProgress, pct / 100f)
                      }
                    }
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
      if (bytes.isEmpty()) throw IOException("字体文件为空")
      if (info.size > 0 && bytes.size.toLong() != info.size) {
        throw IOException("字体文件大小不匹配")
      }
      if (info.sha256.isNotBlank() && !info.sha256.equals(sha256Hex(bytes), ignoreCase = true)) {
        throw IOException("字体文件校验失败")
      }
      validateTypefaceBytes(bytes, tmp)
      if (target.exists()) target.delete()
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      registerInstalled(info, target)
      postProgress(onProgress, 1f)
      ReaderFontImportResult(true, "已下载《${info.name}》", "remote:${info.id}")
    } catch (error: Exception) {
      tmp.delete()
      ReaderFontImportResult(false, fontErrorMessage(error))
    }
  }

  suspend fun importLocalFont(uri: Uri): ReaderFontImportResult = withContext(Dispatchers.IO) {
    val tmp = File(fontsDir, "local_import.tmp")
    try {
      val displayName = queryDisplayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "自定义字体.ttf"
      val ext = fontExtensionOf(displayName)
        ?: return@withContext ReaderFontImportResult(false, "只支持 TTF / OTF / TTC 字体文件")
      val bytes = readUriBytesLimited(uri, MAX_FONT_FILE_BYTES)
      if (bytes.isEmpty()) return@withContext ReaderFontImportResult(false, "字体文件为空")
      validateTypefaceBytes(bytes, tmp)
      val base = sanitizeFontBaseName(displayName.substringBeforeLast('.'))
      val target = File(fontsDir, "local_$base.$ext")
      if (target.exists()) target.delete()
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      ReaderFontImportResult(true, "已导入字体《$base》", "local:${target.name}")
    } catch (error: Exception) {
      tmp.delete()
      ReaderFontImportResult(false, fontErrorMessage(error))
    }
  }

  fun deleteLocalFont(fontId: String) {
    if (!fontId.startsWith("local:")) return
    val file = File(fontsDir, fontId.removePrefix("local:"))
    if (file.isFile) file.delete()
  }

  private fun remoteTargetFile(info: RemoteFontInfo): File {
    val ext = fontExtensionOf(info.file) ?: "ttf"
    return File(fontsDir, "remote_${safeId(info.id)}.$ext")
  }

  private fun findRemoteFile(remoteId: String): File? {
    val safe = safeId(remoteId)
    installed[remoteId]?.let { meta ->
      val file = File(fontsDir, meta.fileName)
      if (file.isFile && file.length() > 0) return file
    }
    return fontsDir.listFiles().orEmpty().firstOrNull { file ->
      file.isFile && file.name.startsWith("remote_$safe.") && isSupportedFontFileName(file.name)
    }
  }

  private fun installedLabel(remoteId: String): String? = installed[remoteId]?.name

  private fun registerInstalled(info: RemoteFontInfo, target: File) {
    synchronized(installedLock) {
      installed[info.id] = InstalledRemoteFont(
        id = info.id,
        name = info.name,
        fileName = target.name,
        size = target.length()
      )
      saveInstalledLocked()
    }
  }

  private fun loadInstalled(): MutableMap<String, InstalledRemoteFont> {
    val out = LinkedHashMap<String, InstalledRemoteFont>()
    runCatching {
      if (installedFile.isFile) {
        val json = JSONObject(installedFile.readText())
        val keys = json.keys()
        while (keys.hasNext()) {
          val id = keys.next()
          val obj = json.optJSONObject(id) ?: continue
          out[id] = InstalledRemoteFont(
            id = id,
            name = obj.optString("name").ifBlank { id },
            fileName = obj.optString("fileName"),
            size = obj.optLong("size", 0L)
          )
        }
      }
    }
    return out
  }

  private fun saveInstalledLocked() {
    runCatching {
      val json = JSONObject()
      installed.values.forEach { meta ->
        json.put(
          meta.id,
          JSONObject()
            .put("name", meta.name)
            .put("fileName", meta.fileName)
            .put("size", meta.size)
        )
      }
      val tmp = File(fontsDir, "installed.json.tmp")
      tmp.writeText(json.toString())
      if (installedFile.exists()) installedFile.delete()
      if (!tmp.renameTo(installedFile)) {
        tmp.copyTo(installedFile, overwrite = true)
        tmp.delete()
      }
    }
  }

  private fun parseCatalog(json: JSONObject): List<RemoteFontInfo> {
    val array = json.optJSONArray("fonts") ?: JSONArray()
    val out = ArrayList<RemoteFontInfo>()
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      val id = obj.optString("id").trim()
      val name = obj.optString("name").trim()
      val file = obj.optString("file").trim()
      if (id.isEmpty() || name.isEmpty() || file.isEmpty()) continue
      if (id.any { !it.isLetterOrDigit() && it != '-' && it != '_' }) continue
      if (file.startsWith("/") || file.contains("..")) continue
      if (!isSupportedFontFileName(file)) continue
      val preview = obj.optString("previewFile").trim()
      out.add(
        RemoteFontInfo(
          id = id,
          name = name,
          author = obj.optString("author").trim(),
          license = obj.optString("license").trim(),
          file = file,
          size = obj.optLong("size", 0L),
          sha256 = obj.optString("sha256").trim(),
          previewFile = if (preview.contains("..") || preview.startsWith("/")) "" else preview
        )
      )
    }
    return out
  }

  private fun readCatalogFromDisk(): List<RemoteFontInfo> {
    return runCatching {
      if (!catalogFile.isFile) return emptyList()
      parseCatalog(JSONObject(catalogFile.readText()))
    }.getOrDefault(emptyList())
  }

  private fun familyFor(file: File): FontFamily? {
    val key = cacheKeyFor(file)
    familyCache[key]?.let { return it }
    return runCatching {
      val family = FontFamily(
        Font(
          file = file,
          weight = FontWeight.Normal,
          style = FontStyle.Normal
        )
      )
      familyCache[key] = family
      family
    }.getOrNull()
  }

  private fun cacheKeyFor(file: File): String =
    "file:${file.absolutePath}:${file.lastModified()}:${file.length()}"

  private fun baseUrl(): String =
    READER_FONT_CATALOG_URL.substringBeforeLast('/') + "/"

  private fun safeId(id: String): String = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }

  private fun validateTypefaceBytes(bytes: ByteArray, tmp: File) {
    if (!hasFontMagic(bytes)) {
      throw IOException("不是有效的字体文件，请选择 TTF / OTF / TTC 字体")
    }
    tmp.writeBytes(bytes)
    try {
      Typeface.createFromFile(tmp)
    } catch (error: Exception) {
      tmp.delete()
      throw IOException("无法解析字体文件，请确认是有效的 TTF / OTF / TTC 字体")
    }
  }

  private fun hasFontMagic(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF
    val b2 = bytes[2].toInt() and 0xFF
    val b3 = bytes[3].toInt() and 0xFF
    if (b0 == 0 && b1 == 1 && b2 == 0 && b3 == 0) return true
    val tag = String(byteArrayOf(bytes[0], bytes[1], bytes[2], bytes[3]), Charsets.ISO_8859_1)
    return tag == "OTTO" || tag == "ttcf" || tag == "true" || tag == "typ1"
  }

  private fun postProgress(onProgress: (Float) -> Unit, value: Float) {
    mainHandler.post { onProgress(value) }
  }

  private fun readUriBytesLimited(uri: Uri, limit: Long): ByteArray {
    val input = appContext.contentResolver.openInputStream(uri)
      ?: throw IOException("无法读取字体文件")
    input.use { stream ->
      val out = java.io.ByteArrayOutputStream()
      val buffer = ByteArray(64 * 1024)
      var total = 0L
      while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > limit) throw IOException("字体文件超过 30MB")
        out.write(buffer, 0, read)
      }
      return out.toByteArray()
    }
  }

  private fun queryDisplayName(uri: Uri): String? {
    return runCatching {
      appContext.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index >= 0) cursor.getString(index)?.takeIf { it.isNotBlank() } else null
        } else {
          null
        }
      }
    }.getOrNull()
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private suspend fun fetchText(request: Request): String =
    suspendCancellableCoroutine { cont ->
      val call = http.newCall(request)
      cont.invokeOnCancellation { call.cancel() }
      call.enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
          if (cont.isActive) cont.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
          try {
            response.use { r ->
              if (!r.isSuccessful) throw IOException("字体库请求失败（HTTP ${r.code}）")
              val text = r.body?.string().orEmpty()
              if (cont.isActive) cont.resume(text)
            }
          } catch (error: Exception) {
            if (cont.isActive) cont.resumeWithException(error)
          }
        }
      })
    }

  private fun executeBytes(request: Request, limit: Long): ByteArray {
    http.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("下载失败（HTTP ${response.code}）")
      val body = response.body ?: throw IOException("下载失败")
      val out = java.io.ByteArrayOutputStream()
      val buffer = ByteArray(32 * 1024)
      var total = 0L
      body.byteStream().use { input ->
        while (true) {
          val read = input.read(buffer)
          if (read < 0) break
          total += read
          if (total > limit) throw IOException("文件过大")
          out.write(buffer, 0, read)
        }
      }
      return out.toByteArray()
    }
  }

  private fun fontErrorMessage(error: Throwable): String = when (error) {
    is UnknownHostException -> "无法连接字体服务，请检查网络"
    is SocketTimeoutException -> "字体服务响应超时，请稍后重试"
    is IOException -> error.message ?: "字体下载失败"
    else -> error.message ?: "字体处理失败"
  }

  companion object {
    private const val MAX_PREVIEW_BYTES = 512L * 1024
  }
}
