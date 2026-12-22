package com.kazamakaede.moyureader.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

const val APP_UPDATE_MANIFEST_URL =
  "https://moyu-mini-1456579384.cos.ap-guangzhou.myqcloud.com/moyu-mini/android/latest.json"

private val UpdateSha256Regex = Regex("^[0-9a-f]{64}$")

data class AppUpdateInfo(
  val versionCode: Long,
  val versionName: String,
  val url: String,
  val size: Long,
  val sha256: String,
  val notes: List<String> = emptyList()
)

fun parseAppUpdateManifest(json: String): AppUpdateInfo? {
  return try {
    val obj = JSONObject(json)
    val versionCode = obj.optLong("versionCode", -1L)
    val versionName = obj.optString("versionName").trim().take(40)
    val url = obj.optString("url").trim()
    val size = obj.optLong("size", -1L)
    val sha256 = obj.optString("sha256").trim().lowercase()
    if (versionCode <= 0 || versionName.isBlank() || size <= 0) return null
    if (!url.startsWith("https://")) return null
    val parsedUrl = url.toHttpUrlOrNull() ?: return null
    if (!UpdateSha256Regex.matches(sha256)) return null
    AppUpdateInfo(versionCode, versionName, parsedUrl.toString(), size, sha256, parseUpdateNotes(obj.optJSONArray("notes")))
  } catch (_: Exception) {
    null
  }
}

private fun parseUpdateNotes(array: JSONArray?): List<String> {
  if (array == null) return emptyList()
  val notes = mutableListOf<String>()
  for (index in 0 until array.length()) {
    val line = array.optString(index).trim().replace(Regex("\\s+"), " ")
    if (line.isNotEmpty()) notes.add(line.take(200))
    if (notes.size >= 20) break
  }
  return notes
}

fun isNewerVersion(remoteCode: Long, currentCode: Long): Boolean = remoteCode > currentCode

fun updateApkFileName(versionName: String): String {
  val safe = versionName.trim()
    .replace(Regex("[^0-9A-Za-z._-]"), "_")
    .trim('.')
    .take(40)
    .ifBlank { "update" }
  return "MOYU-Reader-$safe.apk"
}

fun formatUpdateSize(bytes: Long): String {
  if (bytes < 1024L * 1024L) {
    val kb = ((bytes + 1023L) / 1024L).coerceAtLeast(1L)
    return "$kb KB"
  }
  return String.format(Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
}

enum class AppUpdatePhase {
  Idle,
  Checking,
  UpToDate,
  Available,
  Downloading,
  Verifying,
  Ready,
  Installing,
  Failed
}

data class AppUpdateUiState(
  val currentVersionName: String,
  val phase: AppUpdatePhase = AppUpdatePhase.Idle,
  val info: AppUpdateInfo? = null,
  val progress: Float = 0f,
  val message: String = "",
  val installFallback: Boolean = false
)

class AppUpdater(context: Context) {
  private val appContext = context.applicationContext
  private val client = OkHttpClient.Builder()
    .connectTimeout(10, TimeUnit.SECONDS)
    .readTimeout(20, TimeUnit.SECONDS)
    .writeTimeout(10, TimeUnit.SECONDS)
    .build()
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val mutex = Mutex()
  private val mainHandler = Handler(Looper.getMainLooper())

  private val currentVersionCode: Long
  private val currentVersionName: String

  private val _state: MutableStateFlow<AppUpdateUiState>
  val state: StateFlow<AppUpdateUiState>

  private val _prompt = MutableStateFlow<AppUpdateInfo?>(null)
  val prompt: StateFlow<AppUpdateInfo?> = _prompt

  private var autoChecked = false
  private var apkFile: File? = null

  init {
    val packageInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
    currentVersionCode = versionCodeOf(packageInfo)
    currentVersionName = packageInfo.versionName?.trim().orEmpty().ifBlank { "未知" }
    _state = MutableStateFlow(AppUpdateUiState(currentVersionName = currentVersionName))
    state = _state
  }

  fun canRequestInstalls(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
      appContext.packageManager.canRequestPackageInstalls()

  fun dismissPrompt() {
    _prompt.value = null
  }

  fun checkForUpdate(manual: Boolean = true) {
    if (!manual) {
      if (autoChecked) return
      autoChecked = true
    }
    scope.launch {
      mutex.withLock {
        val current = _state.value
        if (
          current.phase == AppUpdatePhase.Checking ||
          current.phase == AppUpdatePhase.Downloading ||
          current.phase == AppUpdatePhase.Verifying ||
          current.phase == AppUpdatePhase.Installing
        ) {
          return@withLock
        }
        if (current.phase == AppUpdatePhase.Ready) return@withLock
        if (current.phase == AppUpdatePhase.Available && !manual) return@withLock

        publish(AppUpdatePhase.Checking, info = null, progress = 0f)
        try {
          val info = fetchManifest()
          if (isNewerVersion(info.versionCode, currentVersionCode)) {
            publish(AppUpdatePhase.Available, info = info, progress = 0f)
            if (!manual) _prompt.value = info
          } else {
            publish(AppUpdatePhase.UpToDate, info = null, progress = 0f)
          }
        } catch (error: Exception) {
          if (manual) {
            publish(
              AppUpdatePhase.Failed,
              info = null,
              progress = 0f,
              message = "检查更新失败：${friendlyError(error)}"
            )
          } else {
            publish(AppUpdatePhase.Idle, info = null, progress = 0f)
          }
        }
      }
    }
  }

  fun downloadUpdate() {
    scope.launch {
      mutex.withLock {
        val info = _state.value.info ?: return@withLock
        val phase = _state.value.phase
        if (
          phase == AppUpdatePhase.Downloading ||
          phase == AppUpdatePhase.Verifying ||
          phase == AppUpdatePhase.Installing
        ) {
          return@withLock
        }
        val dir = File(appContext.cacheDir, "updates").apply { mkdirs() }
        val target = File(dir, updateApkFileName(info.versionName))
        if (target.isFile && target.length() == info.size && sha256Of(target) == info.sha256) {
          apkFile = target
          publish(AppUpdatePhase.Ready, info = info, progress = 1f)
          return@withLock
        }
        if (target.exists()) target.delete()
        val part = File(dir, "${target.name}.part")
        if (part.exists()) part.delete()

        publish(AppUpdatePhase.Downloading, info = info, progress = 0f)
        try {
          val request = Request.Builder()
            .url(info.url)
            .header("Cache-Control", "no-cache")
            .build()
          client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("更新服务返回 HTTP ${response.code}")
            val body = response.body ?: throw IOException("下载内容为空")
            var downloaded = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
              FileOutputStream(part).use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                  val read = input.read(buffer)
                  if (read < 0) break
                  downloaded += read
                  if (downloaded > info.size) throw IOException("安装包大小与清单不一致")
                  output.write(buffer, 0, read)
                  val percent = ((downloaded * 100) / info.size).toInt().coerceIn(0, 100)
                  if (percent != lastPercent) {
                    lastPercent = percent
                    _state.value = _state.value.copy(
                      phase = AppUpdatePhase.Downloading,
                      progress = percent / 100f
                    )
                  }
                }
                output.fd.sync()
              }
            }
            if (downloaded != info.size) {
              throw IOException("下载不完整（$downloaded/${info.size} 字节）")
            }
          }
          publish(AppUpdatePhase.Verifying, info = info, progress = 1f)
          val actual = sha256Of(part)
          if (!actual.equals(info.sha256, ignoreCase = true)) {
            part.delete()
            throw IOException("安装包校验失败，请重试")
          }
          if (target.exists()) target.delete()
          if (!part.renameTo(target)) {
            part.copyTo(target, overwrite = true)
            part.delete()
          }
          apkFile = target
          publish(AppUpdatePhase.Ready, info = info, progress = 1f)
        } catch (error: Exception) {
          runCatching { part.delete() }
          publish(
            AppUpdatePhase.Failed,
            info = info,
            progress = 0f,
            message = "下载更新失败：${friendlyError(error)}"
          )
        }
      }
    }
  }

  fun installUpdate() {
    val info = _state.value.info ?: return
    val file = apkFile?.takeIf { it.isFile } ?: findCachedApk(info)
    if (file == null) {
      publish(
        AppUpdatePhase.Failed,
        info = info,
        progress = 0f,
        message = "安装包不存在，请重新下载"
      )
      return
    }
    apkFile = file
    if (!canRequestInstalls()) {
      publish(
        AppUpdatePhase.Ready,
        info = info,
        progress = 1f,
        message = "请允许本应用「安装未知应用」，返回后再次点击立即安装"
      )
      openInstallPermissionSettings()
      return
    }
    scope.launch {
      mutex.withLock {
        val verifyError = verifyApk(file, info)
        if (verifyError != null) {
          runCatching { file.delete() }
          apkFile = null
          publish(
            AppUpdatePhase.Failed,
            info = info,
            progress = 0f,
            message = verifyError
          )
          return@withLock
        }
        publish(AppUpdatePhase.Installing, info = info, progress = 1f)
        val error = commitInstallSession(file)
        if (error != null) {
          publish(
            AppUpdatePhase.Failed,
            info = info,
            progress = 1f,
            message = "系统安装失败：$error",
            installFallback = true
          )
        }
      }
    }
  }

  fun openWithSystemInstaller() {
    val info = _state.value.info ?: return
    val file = apkFile?.takeIf { it.isFile } ?: findCachedApk(info)
    if (file == null) {
      publish(
        AppUpdatePhase.Failed,
        info = info,
        progress = 0f,
        message = "安装包不存在，请重新下载"
      )
      return
    }
    apkFile = file
    if (!canRequestInstalls()) {
      publish(
        AppUpdatePhase.Ready,
        info = info,
        progress = 1f,
        message = "请允许本应用「安装未知应用」，返回后再次点击安装"
      )
      openInstallPermissionSettings()
      return
    }
    runOnMain {
      val result = runCatching {
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.files", file)
        val intent = Intent(Intent.ACTION_VIEW)
          .setDataAndType(uri, "application/vnd.android.package-archive")
          .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
      }
      if (result.isFailure) {
        publish(
          AppUpdatePhase.Failed,
          info = info,
          progress = 1f,
          message = "无法打开系统安装器：${result.exceptionOrNull()?.message ?: "没有可用的安装器"}",
          installFallback = true
        )
      }
    }
  }

  private fun fetchManifest(): AppUpdateInfo {
    val request = Request.Builder()
      .url(APP_UPDATE_MANIFEST_URL)
      .header("Accept", "application/json")
      .header("Cache-Control", "no-cache")
      .build()
    client.newCall(request).execute().use { response ->
      if (!response.isSuccessful) throw IOException("更新服务返回 HTTP ${response.code}")
      val body = response.body?.string() ?: throw IOException("更新清单为空")
      return parseAppUpdateManifest(body) ?: throw IOException("更新清单格式不正确")
    }
  }

  private fun verifyApk(file: File, info: AppUpdateInfo): String? {
    if (file.length() != info.size) return "安装包大小与清单不一致，请重新下载"
    if (sha256Of(file) != info.sha256) return "安装包校验失败，请重新下载"
    val archive = appContext.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
      ?: return "安装包已损坏，请重新下载"
    if (archive.packageName != appContext.packageName) return "安装包不是摸鱼阅读"
    val archiveCode = versionCodeOf(archive)
    if (archiveCode != info.versionCode) return "安装包版本与更新清单不一致"
    if (!isNewerVersion(archiveCode, currentVersionCode)) return "安装包版本不高于当前版本"
    return null
  }

  private fun commitInstallSession(file: File): String? {
    val installer = appContext.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
      setAppPackageName(appContext.packageName)
      setSize(file.length())
      setInstallReason(PackageManager.INSTALL_REASON_USER)
    }
    val sessionId = try {
      installer.createSession(params)
    } catch (error: Exception) {
      return error.message ?: "无法创建安装会话"
    }
    try {
      installer.openSession(sessionId).use { session ->
        file.inputStream().use { input ->
          session.openWrite("base.apk", 0, file.length()).use { output ->
            input.copyTo(output, 64 * 1024)
            session.fsync(output)
          }
        }
        val action = "${appContext.packageName}.UPDATE_INSTALL_STATUS.$sessionId"
        registerInstallReceiver(action, sessionId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
          (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
        val pending = PendingIntent.getBroadcast(
          appContext,
          sessionId,
          Intent(action).setPackage(appContext.packageName),
          flags
        )
        session.commit(pending.intentSender)
      }
      return null
    } catch (error: Exception) {
      runCatching { installer.abandonSession(sessionId) }
      return error.message ?: "安装会话提交失败"
    }
  }

  private fun registerInstallReceiver(action: String, sessionId: Int) {
    val receiver = object : BroadcastReceiver() {
      override fun onReceive(ctx: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val statusMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
        when (status) {
          PackageInstaller.STATUS_PENDING_USER_ACTION -> {
            val confirm = confirmIntent(intent)
            if (confirm != null) {
              runOnMain {
                runCatching {
                  appContext.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure {
                  runCatching { appContext.packageManager.packageInstaller.abandonSession(sessionId) }
                  unregisterInstallReceiver(action, this)
                  publish(
                    AppUpdatePhase.Failed,
                    message = "无法打开系统安装确认界面",
                    installFallback = true
                  )
                }
              }
            } else {
              runCatching { appContext.packageManager.packageInstaller.abandonSession(sessionId) }
              unregisterInstallReceiver(action, this)
              publish(
                AppUpdatePhase.Failed,
                message = "无法打开系统安装确认界面",
                installFallback = true
              )
            }
          }
          PackageInstaller.STATUS_SUCCESS -> {
            unregisterInstallReceiver(action, this)
            publish(AppUpdatePhase.UpToDate, info = null, progress = 0f, message = "安装完成")
          }
          else -> {
            unregisterInstallReceiver(action, this)
            val reason = when (status) {
              PackageInstaller.STATUS_FAILURE_ABORTED -> "已取消安装"
              PackageInstaller.STATUS_FAILURE_BLOCKED -> "安装被系统或安全策略拦截"
              PackageInstaller.STATUS_FAILURE_CONFLICT -> "与已安装应用冲突"
              PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "安装包与当前系统不兼容"
              PackageInstaller.STATUS_FAILURE_INVALID -> "安装包无效"
              PackageInstaller.STATUS_FAILURE_STORAGE -> "存储空间不足"
              else -> "安装未完成"
            }
            val extra = statusMessage.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
            publish(
              AppUpdatePhase.Failed,
              message = "$reason$extra",
              installFallback = true
            )
          }
        }
      }
    }
    val filter = IntentFilter(action)
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
      } else {
        appContext.registerReceiver(receiver, filter)
      }
    } catch (_: Exception) {
      // 接收器注册失败时系统仍会弹确认框，只是拿不到最终结果。
    }
  }

  private fun unregisterInstallReceiver(action: String, receiver: BroadcastReceiver) {
    runCatching { appContext.unregisterReceiver(receiver) }
  }

  private fun confirmIntent(intent: Intent): Intent? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
    } else {
      @Suppress("DEPRECATION")
      intent.getParcelableExtra(Intent.EXTRA_INTENT)
    }

  private fun openInstallPermissionSettings() {
    runOnMain {
      val intents = listOf(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}")),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${appContext.packageName}"))
      )
      for (intent in intents) {
        val opened = runCatching {
          appContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (opened) return@runOnMain
      }
      publish(
        AppUpdatePhase.Ready,
        progress = 1f,
        message = "请到系统设置 → 应用 → 摸鱼阅读中允许「安装未知应用」"
      )
    }
  }

  private fun findCachedApk(info: AppUpdateInfo): File? {
    val file = File(File(appContext.cacheDir, "updates"), updateApkFileName(info.versionName))
    return file.takeIf { it.isFile }
  }

  private fun publish(
    phase: AppUpdatePhase,
    info: AppUpdateInfo? = _state.value.info,
    progress: Float = _state.value.progress,
    message: String = "",
    installFallback: Boolean = false
  ) {
    _state.value = AppUpdateUiState(
      currentVersionName = currentVersionName,
      phase = phase,
      info = info,
      progress = progress,
      message = message,
      installFallback = installFallback
    )
  }

  private fun runOnMain(block: () -> Unit) {
    if (Looper.myLooper() == Looper.getMainLooper()) block() else mainHandler.post(block)
  }

  private fun friendlyError(error: Exception): String =
    error.message?.takeIf { it.isNotBlank() } ?: "网络异常，请稍后重试"

  private fun versionCodeOf(info: android.content.pm.PackageInfo): Long =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
      info.longVersionCode
    } else {
      @Suppress("DEPRECATION")
      info.versionCode.toLong()
    }

  private fun sha256Of(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }
}
