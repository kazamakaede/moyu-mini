package com.kazamakaede.moyureader.data

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class StoreDownloadPhase { Idle, Starting, Downloading, Importing, Done, Failed }

data class StoreDownloadState(
  val phase: StoreDownloadPhase = StoreDownloadPhase.Idle,
  val bookId: String = "",
  val title: String = "",
  val author: String = "",
  val progress: Float = 0f,
  val message: String = "",
  val error: String = "",
  val importedBookId: String? = null,
  val isUpdate: Boolean = false,
  val localBookId: String? = null
)

class StoreDownloadManager(
  private val repo: ReaderRepository,
  private val client: StoreClient
) {
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val _state = MutableStateFlow(StoreDownloadState())
  val state: StateFlow<StoreDownloadState> = _state
  private var job: Job? = null
  @Volatile private var activeJobId: String? = null

  fun start(meta: StoreBookMeta) = startInternal(meta, updateOfLocalBookId = null)

  fun startUpdate(link: StoreBookLink, latestChapters: Int = link.latestChapters) = startInternal(
    meta = StoreBookMeta(
      storeBookId = link.storeBookId,
      title = link.title,
      author = link.author,
      finished = link.finished,
      chapterCount = maxOf(latestChapters, link.latestChapters)
    ),
    updateOfLocalBookId = link.localBookId
  )

  private fun startInternal(meta: StoreBookMeta, updateOfLocalBookId: String?) {
    if (job?.isActive == true) return
    val isUpdate = updateOfLocalBookId != null
    if (!client.isConfigured()) {
      val msg = "请先在书城设置中填写访问密码"
      _state.value = StoreDownloadState(
        phase = StoreDownloadPhase.Failed,
        bookId = meta.storeBookId,
        title = meta.title,
        author = meta.author,
        message = msg,
        error = msg,
        isUpdate = isUpdate,
        localBookId = updateOfLocalBookId
      )
      return
    }
    _state.value = StoreDownloadState(
      phase = StoreDownloadPhase.Starting,
      bookId = meta.storeBookId,
      title = meta.title,
      author = meta.author,
      message = "正在连接书城…",
      isUpdate = isUpdate,
      localBookId = updateOfLocalBookId
    )
    job = scope.launch {
      try {
        runDownload(meta, updateOfLocalBookId)
      } catch (cancel: CancellationException) {
        throw cancel
      } catch (error: Exception) {
        val message = storeErrorMessage(error)
        activeJobId = null
        _state.value = StoreDownloadState(
          phase = StoreDownloadPhase.Failed,
          bookId = meta.storeBookId,
          title = meta.title,
          author = meta.author,
          message = message,
          error = message,
          isUpdate = isUpdate,
          localBookId = updateOfLocalBookId
        )
      }
    }
  }

  fun cancel() {
    val id = activeJobId
    val previous = _state.value
    job?.cancel()
    job = null
    activeJobId = null
    _state.value = StoreDownloadState(
      phase = StoreDownloadPhase.Idle,
      message = if (previous.isUpdate) "已取消更新" else "已取消下载"
    )
    if (!id.isNullOrBlank()) {
      scope.launch { runCatching { client.cancelJob(id) } }
    }
  }

  fun clearResult() {
    val phase = _state.value.phase
    if (phase == StoreDownloadPhase.Done || phase == StoreDownloadPhase.Failed) {
      _state.value = StoreDownloadState()
    }
  }

  private suspend fun runDownload(meta: StoreBookMeta, updateOfLocalBookId: String?) {
    val isUpdate = updateOfLocalBookId != null
    val bookId = meta.storeBookId
    val title = meta.title
    val author = meta.author
    client.setNovelFormat("epub")
    val before = runCatching { listAllBookFiles() }.getOrDefault(emptySet())
    val created = client.createJob(bookId)
    activeJobId = created.id
    publish(
      StoreDownloadPhase.Downloading,
      meta,
      updateOfLocalBookId,
      0f,
      if (isUpdate) "已加入更新队列" else "已加入下载队列"
    )

    var finalTitle = title
    var missingPolls = 0
    while (true) {
      delay(1000)
      val job = runCatching { client.getJob(created.id) }.getOrNull()
      if (job == null) {
        missingPolls++
        if (missingPolls > 20) throw StoreException("无法获取下载进度，请稍后重试")
        continue
      }
      missingPolls = 0
      if (job.title.isNotBlank()) finalTitle = job.title
      when (job.state) {
        "done" -> {
          publish(
            StoreDownloadPhase.Importing,
            meta,
            updateOfLocalBookId,
            1f,
            if (isUpdate) "下载完成，正在更新本地文件…" else "下载完成，正在整理文件…"
          )
          break
        }
        "failed" -> throw StoreException(job.message.ifBlank { "下载失败" })
        "canceled", "cancelled" -> {
          activeJobId = null
          _state.value = StoreDownloadState(
            phase = StoreDownloadPhase.Idle,
            message = if (isUpdate) "已取消更新" else "下载已取消"
          )
          return
        }
        else -> {
          publish(
            StoreDownloadPhase.Downloading,
            meta,
            updateOfLocalBookId,
            jobProgress(job),
            job.message.ifBlank { progressMessage(job) }
          )
        }
      }
    }

    val file = findDownloadedFile(before, finalTitle, title)
      ?: throw StoreException("下载完成，但没有找到生成的文件")
    val bytes = client.downloadFile(file.relPath)
    val displayTitle = finalTitle.ifBlank { title }
    publish(
      StoreDownloadPhase.Importing,
      meta,
      updateOfLocalBookId,
      1f,
      if (isUpdate) "正在更新到书架…" else "正在导入到书架…"
    )
    val imported = if (updateOfLocalBookId != null) {
      repo.updateDownloadedBook(updateOfLocalBookId, meta, displayTitle, bytes)
    } else {
      repo.importDownloadedBook(displayTitle, bytes, meta)
    }
    if (!imported.ok) throw StoreException(imported.message)
    activeJobId = null
    _state.value = StoreDownloadState(
      phase = StoreDownloadPhase.Done,
      bookId = bookId,
      title = displayTitle,
      author = author,
      progress = 1f,
      message = imported.message,
      importedBookId = imported.bookId,
      isUpdate = isUpdate,
      localBookId = updateOfLocalBookId
    )
  }

  private fun publish(
    phase: StoreDownloadPhase,
    meta: StoreBookMeta,
    updateOfLocalBookId: String?,
    progress: Float,
    message: String
  ) {
    _state.value = StoreDownloadState(
      phase = phase,
      bookId = meta.storeBookId,
      title = meta.title,
      author = meta.author,
      progress = progress.coerceIn(0f, 1f),
      message = message,
      isUpdate = updateOfLocalBookId != null,
      localBookId = updateOfLocalBookId
    )
  }

  private suspend fun loadLibraryPage(path: String, start: Boolean): StoreLibraryPage {
    var page = client.library(path = path, start = start)
    var attempts = 0
    while (page.running && attempts < 20) {
      delay(350)
      page = client.library(path = path, start = false)
      attempts++
    }
    return page
  }

  private suspend fun listBookRows(): List<StoreLibraryRow> {
    val out = ArrayList<StoreLibraryRow>()
    val root = loadLibraryPage("", true)
    for (row in root.items) {
      if (row.kind == "file") {
        if (row.ext == "epub" || row.ext == "txt") out.add(row)
      } else if (row.kind == "dir") {
        val sub = runCatching { loadLibraryPage(row.relPath, true) }.getOrNull() ?: continue
        for (child in sub.items) {
          if (child.kind == "file" && (child.ext == "epub" || child.ext == "txt")) out.add(child)
        }
      }
    }
    return out
  }

  private suspend fun listAllBookFiles(): Set<String> =
    listBookRows().map { it.relPath }.toSet()

  private suspend fun findDownloadedFile(
    before: Set<String>,
    remoteTitle: String,
    fallbackTitle: String
  ): StoreLibraryRow? {
    var fallbackMatch: List<StoreLibraryRow> = emptyList()
    for (attempt in 0 until 20) {
      delay(if (attempt == 0) 700 else 500)
      val files = runCatching { listBookRows() }.getOrNull() ?: continue
      val fresh = files.filter { it.relPath !in before && it.ext == "epub" && it.size > 0 }
      if (fresh.isNotEmpty()) {
        return fresh.firstOrNull { titleMatches(it.name, remoteTitle, fallbackTitle) }
          ?: fresh.maxByOrNull { it.modifiedMs ?: 0L }
      }
      if (fallbackMatch.isEmpty()) {
        fallbackMatch = files.filter {
          it.ext == "epub" && it.size > 0 && titleMatches(it.name, remoteTitle, fallbackTitle)
        }
      }
      if (fallbackMatch.isNotEmpty() && attempt >= 2) {
        return fallbackMatch.maxByOrNull { it.modifiedMs ?: 0L }
      }
    }
    return fallbackMatch.maxByOrNull { it.modifiedMs ?: 0L }
  }

  private fun titleMatches(name: String, vararg titles: String): Boolean {
    val base = name.substringBeforeLast('.').lowercase().trim()
    if (base.isEmpty()) return false
    return titles.any { title ->
      val target = title.lowercase().trim()
      target.length >= 2 && (base.contains(target) || target.contains(base))
    }
  }

  private fun jobProgress(job: StoreJob): Float {
    if (job.groupTotal > 0) return (job.groupDone.toFloat() / job.groupTotal).coerceIn(0f, 1f)
    if (job.chapterTotal > 0) return (job.savedChapters.toFloat() / job.chapterTotal).coerceIn(0f, 1f)
    return if (job.state == "running") 0.05f else 0f
  }

  private fun progressMessage(job: StoreJob): String = when {
    job.chapterTotal > 0 -> "已保存 ${job.savedChapters}/${job.chapterTotal} 章"
    job.groupTotal > 0 -> "已处理 ${job.groupDone}/${job.groupTotal} 组"
    else -> "正在下载…"
  }
}
