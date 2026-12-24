package com.kazamakaede.moyureader.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap

data class DownloadImportResult(
  val ok: Boolean,
  val message: String,
  val bookId: String? = null
)

fun detectExternalBookFormat(name: String, mime: String, bytes: ByteArray): String? {
  val lower = name.trim().lowercase()
  val m = mime.trim().lowercase()
  val isZip = bytes.size >= 4 &&
    bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() &&
    bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()
  return when {
    lower.endsWith(".epub") || m.contains("epub") -> "epub"
    lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".log") ||
      m.startsWith("text/") -> "text"
    isZip && (m.isEmpty() || m == "application/octet-stream") -> "epub"
    else -> null
  }
}

data class RankRefreshResult(
  val ids: List<String>,
  val items: List<StoreBookDetail?>
) {
  val complete: Boolean get() = ids.isNotEmpty() && items.all { it != null }
}

class ReaderRepository(context: Context) {
  private val appContext = context.applicationContext
  val db = LibraryDatabase(appContext)
  val settings = SyncSettings(appContext)
  val syncManager = SyncManager(db, settings)
  val storeCache by lazy { StoreCache(appContext) }
  val storeClient by lazy { StoreClient(settings, storeCache) }
  val fanqieRankSource by lazy { FanqieRankSource() }
  val readerFonts by lazy { ReaderFontStore(appContext) }
  val updater by lazy { AppUpdater(appContext) }
  val listenManager by lazy { ListenPlaybackManager(appContext) }
  val storeDownloadManager by lazy { StoreDownloadManager(this, storeClient) }
  private val parsedCache = ConcurrentHashMap<String, ParsedBook>()
  private val _books = MutableStateFlow<List<BookWithProgress>>(emptyList())
  val books: StateFlow<List<BookWithProgress>> = _books
  private val _storeLinks = MutableStateFlow<Map<String, StoreBookLink>>(emptyMap())
  val storeLinks: StateFlow<Map<String, StoreBookLink>> = _storeLinks
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val rankMutex = Mutex()

  init {
    refreshLibrary()
    preloadStoreData()
  }

  private fun preloadStoreData() {
    scope.launch {
      if (storeClient.isConfigured()) {
        for ((channel, listType) in StoreRankPreloadOrder) {
          if (!storeClient.isConfigured()) break
          val ok = runCatching { refreshRank(channel, listType, force = false) }.isSuccess
          if (!ok) break
        }
      }
      preloadCachedStoreCovers()
      if (storeClient.isConfigured()) {
        runCatching { checkStoreUpdates(force = false) }
      }
    }
  }

  private suspend fun preloadCachedStoreCovers() {
    val covers = LinkedHashMap<String, String>()
    for (channel in 0..1) {
      for (listType in listOf(2, 1)) {
        val cached = runCatching { storeCache.readRank(channel, listType) }.getOrNull() ?: continue
        cached.items.forEach { item ->
          val url = item.coverUrl.trim()
          if (url.isNotEmpty() && item.bookId.isNotBlank()) {
            covers[storeCoverKey(item.bookId)] = url
          }
        }
      }
    }
    for ((key, url) in covers) {
      if (StoreCoverMemory.get(key) != null) continue
      val bytes = runCatching { storeClient.cachedCoverBytes(url, key) }.getOrNull() ?: continue
      StoreCoverMemory.preload(key, bytes)
    }
  }

  suspend fun refreshRank(
    channel: Int,
    listType: Int,
    force: Boolean,
    onIds: (List<String>) -> Unit = {},
    onDetail: (String, StoreBookDetail) -> Unit = { _, _ -> }
  ): RankRefreshResult = rankMutex.withLock {
    val cached = withContext(Dispatchers.IO) {
      runCatching { storeCache.readRank(channel, listType) }.getOrNull()
    }
    val cachedItems = cached?.items.orEmpty()
    val fresh = cached != null &&
      cachedItems.isNotEmpty() &&
      System.currentTimeMillis() - cached.savedAt < StoreRankCacheTtlMs
    if (!force && fresh) {
      return@withLock RankRefreshResult(cachedItems.map { it.bookId }, cachedItems)
    }
    val ids = fanqieRankSource.rankIds(channel, listType)
    onIds(ids)
    val cachedById = cachedItems.associateBy { it.bookId }
    val idsToFetch = if (cachedItems.isNotEmpty()) ids.filter { cachedById[it] == null } else ids
    val fetched = ConcurrentHashMap<String, StoreBookDetail>()
    if (idsToFetch.isNotEmpty()) {
      val semaphore = Semaphore(2)
      coroutineScope {
        idsToFetch.forEach { id ->
          launch {
            semaphore.withPermit {
              val detail = runCatching { storeClient.preview(id) }.getOrNull() ?: return@withPermit
              fetched[id] = detail
              onDetail(id, detail)
              runCatching { observeStoreDetail(detail) }
            }
          }
        }
      }
    }
    val items = ids.map { id -> fetched[id] ?: cachedById[id] }
    if (ids.isNotEmpty() && items.all { it != null }) {
      withContext(Dispatchers.IO) {
        runCatching { storeCache.writeRank(channel, listType, items.mapNotNull { it }) }
      }
    }
    RankRefreshResult(ids, items)
  }

  fun refreshLibrary() {
    scope.launch { reloadLibrary() }
  }

  suspend fun reloadLibrary() = withContext(Dispatchers.IO) {
    refreshLibraryLocked()
  }

  private fun refreshLibraryLocked() {
    val list = db.listBooks().map { book ->
      BookWithProgress(book, db.getProgress(book.bookId))
    }
    _books.value = list
    refreshStoreLinksLocked()
  }

  private fun refreshStoreLinksLocked() {
    _storeLinks.value = runCatching {
      db.listStoreLinks().associateBy { it.localBookId }
    }.getOrDefault(emptyMap())
  }

  suspend fun checkStoreUpdates(force: Boolean = false) {
    if (!storeClient.isConfigured()) return
    val now = System.currentTimeMillis()
    val links = withContext(Dispatchers.IO) {
      runCatching { db.listStoreLinks() }.getOrDefault(emptyList())
    }
    val targets = links.filter { link ->
      !link.finished && (force || now - link.lastCheckedAt >= StoreUpdateCheckIntervalMs)
    }
    if (targets.isEmpty()) return
    val semaphore = Semaphore(2)
    coroutineScope {
      targets.forEach { link ->
        launch {
          semaphore.withPermit {
            val detail = runCatching {
              storeClient.preview(link.storeBookId, forceRefresh = true)
            }.getOrNull() ?: return@withPermit
            withContext(Dispatchers.IO) {
              mergePreviewIntoLink(link.storeBookId, detail, fresh = true)
            }
          }
        }
      }
    }
    withContext(Dispatchers.IO) { refreshStoreLinksLocked() }
  }

  suspend fun observeStoreDetail(detail: StoreBookDetail, fresh: Boolean = false) {
    if (detail.bookId.isBlank()) return
    withContext(Dispatchers.IO) {
      val changed = mergePreviewIntoLink(detail.bookId, detail, fresh)
      if (changed) refreshStoreLinksLocked()
    }
  }

  private fun mergePreviewIntoLink(
    storeBookId: String,
    detail: StoreBookDetail,
    fresh: Boolean
  ): Boolean {
    val link = db.findStoreLinkByStoreId(storeBookId) ?: return false
    val chapters = if (detail.chapterCount > 0) detail.chapterCount else link.latestChapters
    val now = System.currentTimeMillis()
    val updated = link.copy(
      title = detail.title.trim().ifBlank { link.title },
      author = detail.author.trim().ifBlank { link.author },
      finished = link.finished || detail.finished,
      latestChapters = maxOf(link.latestChapters, chapters),
      lastCheckedAt = if (fresh) now else link.lastCheckedAt,
      updatedAt = if (fresh) now else link.updatedAt
    )
    if (updated == link) return false
    db.upsertStoreLink(updated)
    return true
  }

  suspend fun adoptLegacyDownload(detail: StoreBookDetail): StoreBookLink? =
    withContext(Dispatchers.IO) {
      if (detail.bookId.isBlank() || detail.chapterCount <= 0) return@withContext null
      db.findStoreLinkByStoreId(detail.bookId)?.let { return@withContext it }
      val title = detail.title.trim()
      if (title.isEmpty()) return@withContext null
      val author = detail.author.trim()
      val book = db.listBooks().firstOrNull { item ->
        item.format == "epub" &&
          item.title.trim() == title &&
          (author.isEmpty() || item.author.trim() == author) &&
          item.uri.contains("/files/downloads/")
      } ?: return@withContext null
      val now = System.currentTimeMillis()
      val link = StoreBookLink(
        storeBookId = detail.bookId,
        localBookId = book.bookId,
        title = title,
        author = author,
        finished = detail.finished,
        remoteChapters = detail.chapterCount,
        latestChapters = detail.chapterCount,
        localChapters = book.totalChapters,
        lastCheckedAt = now,
        updatedAt = now
      )
      db.upsertStoreLink(link)
      refreshStoreLinksLocked()
      link
    }

  suspend fun importBook(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
    try {
      val name = displayName(uri)
      val lower = name.lowercase()
      val mime = appContext.contentResolver.getType(uri).orEmpty().lowercase()
      val format = when {
        lower.endsWith(".epub") || mime.contains("epub") -> "epub"
        lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".log") ||
          mime.startsWith("text/") -> "text"
        else -> return@withContext ImportResult(false, "只支持 TXT / MD / LOG / EPUB 文件")
      }
      val bytes = readUriBytes(uri)
      val fallbackTitle = name.substringBeforeLast('.').ifBlank { "未命名书籍" }
      val bookId = BookIdentity.bookIdForBytes(bytes)
      val parsed = parseBookBytes(bytes, format, fallbackTitle)
      val record = BookRecord(
        bookId = bookId,
        uri = uri.toString(),
        title = parsed.title.ifBlank { fallbackTitle },
        author = parsed.author,
        format = format,
        totalChapters = parsed.chapters.size,
        lastOpenedAt = System.currentTimeMillis()
      )
      db.upsertBook(record)
      parsedCache[bookId] = parsed
      refreshLibraryLocked()
      ImportResult(true, "已导入《${record.title}》", bookId)
    } catch (error: Exception) {
      ImportResult(false, "导入失败：${error.message ?: "无法读取文件"}")
    }
  }

  suspend fun importExternalBook(uri: Uri): ImportResult = withContext(Dispatchers.IO) {
    try {
      val bytes = readUriBytes(uri)
      if (bytes.isEmpty()) return@withContext ImportResult(false, "文件为空")
      val name = displayName(uri)
      val mime = appContext.contentResolver.getType(uri).orEmpty()
      val format = detectExternalBookFormat(name, mime, bytes)
        ?: return@withContext ImportResult(false, "只支持 TXT / MD / LOG / EPUB 文件")
      val ext = if (format == "epub") "epub" else "txt"
      val fallbackTitle = name.substringBeforeLast('.').ifBlank { "未命名书籍" }
      val dir = File(appContext.filesDir, "imported").apply { mkdirs() }
      val fileName = "${safeFileName(fallbackTitle)}.$ext"
      val target = File(dir, fileName)
      val tmp = File(dir, "$fileName.tmp")
      tmp.writeBytes(bytes)
      if (target.exists()) target.delete()
      if (!tmp.renameTo(target)) {
        tmp.copyTo(target, overwrite = true)
        tmp.delete()
      }
      val bookId = BookIdentity.bookIdForBytes(bytes)
      val parsed = parseBookBytes(bytes, format, fallbackTitle)
      val title = parsed.title.ifBlank { fallbackTitle }
      val record = BookRecord(
        bookId = bookId,
        uri = Uri.fromFile(target).toString(),
        title = title,
        author = parsed.author,
        format = format,
        totalChapters = parsed.chapters.size,
        lastOpenedAt = System.currentTimeMillis()
      )
      db.upsertBook(record)
      parsedCache[bookId] = parsed.copy(title = title)
      refreshLibraryLocked()
      ImportResult(true, "已导入《$title》", bookId)
    } catch (error: Exception) {
      ImportResult(false, "导入失败：${error.message ?: "无法读取文件"}")
    }
  }

  suspend fun importDownloadedBook(
    displayTitle: String,
    bytes: ByteArray,
    meta: StoreBookMeta? = null
  ): DownloadImportResult = withContext(Dispatchers.IO) {
    try {
      val cleanTitle = displayTitle.trim().ifBlank { "番茄小说" }
      val newBookId = BookIdentity.bookIdForBytes(bytes)
      val existingLink = meta?.storeBookId?.takeIf { it.isNotBlank() }?.let {
        db.findStoreLinkByStoreId(it)
      }
      val existingBook = existingLink?.localBookId?.let { db.findBook(it) }
      if (existingLink != null && existingBook != null) {
        performDownloadUpdate(existingBook, meta!!, cleanTitle, newBookId, bytes)
      } else {
        performDownloadImport(cleanTitle, newBookId, bytes, meta)
      }
    } catch (error: Exception) {
      DownloadImportResult(false, "导入失败：${error.message ?: "无法保存文件"}")
    }
  }

  suspend fun updateDownloadedBook(
    oldLocalBookId: String,
    meta: StoreBookMeta,
    displayTitle: String,
    bytes: ByteArray
  ): DownloadImportResult = withContext(Dispatchers.IO) {
    try {
      val oldBook = db.findBook(oldLocalBookId)
      if (oldBook == null) {
        val newBookId = BookIdentity.bookIdForBytes(bytes)
        performDownloadImport(
          displayTitle.trim().ifBlank { meta.title.trim().ifBlank { "番茄小说" } },
          newBookId,
          bytes,
          meta
        )
      } else {
        val newBookId = BookIdentity.bookIdForBytes(bytes)
        performDownloadUpdate(oldBook, meta, displayTitle, newBookId, bytes)
      }
    } catch (error: Exception) {
      DownloadImportResult(false, "更新失败：${error.message ?: "无法保存文件"}")
    }
  }

  private fun performDownloadImport(
    cleanTitle: String,
    bookId: String,
    bytes: ByteArray,
    meta: StoreBookMeta?
  ): DownloadImportResult {
    val format = bookFormat(bytes)
    val ext = if (format == "epub") "epub" else "txt"
    val target = writeDownloadFile(cleanTitle, ext, bytes)
    val parsed = parseBookBytes(bytes, format, cleanTitle)
    val now = System.currentTimeMillis()
    val record = BookRecord(
      bookId = bookId,
      uri = Uri.fromFile(target).toString(),
      title = cleanTitle,
      author = parsed.author,
      format = format,
      totalChapters = parsed.chapters.size,
      lastOpenedAt = now
    )
    db.upsertBook(record)
    parsedCache[bookId] = parsed.copy(title = cleanTitle)
    if (meta != null && meta.storeBookId.isNotBlank()) {
      val remote = if (meta.chapterCount > 0) meta.chapterCount else parsed.chapters.size
      db.upsertStoreLink(
        StoreBookLink(
          storeBookId = meta.storeBookId,
          localBookId = bookId,
          title = meta.title.trim().ifBlank { cleanTitle },
          author = meta.author.trim().ifBlank { parsed.author },
          finished = meta.finished,
          remoteChapters = remote,
          latestChapters = remote,
          localChapters = parsed.chapters.size,
          lastCheckedAt = now,
          updatedAt = now
        )
      )
    }
    refreshLibraryLocked()
    return DownloadImportResult(true, "已加入书架《$cleanTitle》", bookId)
  }

  private fun performDownloadUpdate(
    oldBook: BookRecord,
    meta: StoreBookMeta,
    displayTitle: String,
    newBookId: String,
    bytes: ByteArray
  ): DownloadImportResult {
    val titleToUse = oldBook.title.trim()
      .ifBlank { displayTitle.trim() }
      .ifBlank { meta.title.trim() }
      .ifBlank { "番茄小说" }
    val format = bookFormat(bytes)
    val ext = if (format == "epub") "epub" else "txt"
    val target = writeDownloadFile(titleToUse, ext, bytes)
    val parsed = parseBookBytes(bytes, format, titleToUse)
    val now = System.currentTimeMillis()
    val existingLink = db.findStoreLinkByStoreId(meta.storeBookId)
      ?: db.findStoreLinkByLocalId(oldBook.bookId)
    val linkTitle = meta.title.trim().ifBlank { existingLink?.title.orEmpty() }.ifBlank { titleToUse }
    val linkAuthor = meta.author.trim().ifBlank { existingLink?.author.orEmpty() }
      .ifBlank { parsed.author }
    val knownRemote = maxOf(
      existingLink?.remoteChapters ?: 0,
      existingLink?.latestChapters ?: 0
    )
    val remoteCandidate = maxOf(meta.chapterCount, knownRemote)
    val remote = if (remoteCandidate > 0) remoteCandidate else parsed.chapters.size
    val finished = meta.finished || (existingLink?.finished == true)
    val link = StoreBookLink(
      storeBookId = meta.storeBookId,
      localBookId = newBookId,
      title = linkTitle,
      author = linkAuthor,
      finished = finished,
      remoteChapters = remote,
      latestChapters = remote,
      localChapters = parsed.chapters.size,
      lastCheckedAt = now,
      updatedAt = now
    )
    if (newBookId == oldBook.bookId) {
      if (meta.storeBookId.isNotBlank()) db.upsertStoreLink(link)
      parsedCache[newBookId] = parsed.copy(title = titleToUse)
      refreshLibraryLocked()
      return DownloadImportResult(true, "《$titleToUse》已是最新", newBookId)
    }
    val oldProgress = db.getProgress(oldBook.bookId)
    val newProgress = oldProgress?.let { old ->
      val chapter = migratedChapterIndex(old.chapter, old.chapterTitle, parsed.chapters)
      ReadingProgress(
        bookId = newBookId,
        title = titleToUse,
        chapter = chapter,
        chapterTitle = parsed.chapters.getOrNull(chapter)?.title.orEmpty(),
        ratio = old.ratio,
        totalChapters = parsed.chapters.size,
        updatedAt = now,
        deviceId = settings.deviceId,
        deviceName = settings.deviceName
      )
    }
    val newBook = BookRecord(
      bookId = newBookId,
      uri = Uri.fromFile(target).toString(),
      title = titleToUse,
      author = parsed.author.ifBlank { oldBook.author },
      format = format,
      totalChapters = parsed.chapters.size,
      lastOpenedAt = oldBook.lastOpenedAt
    )
    db.replaceBookAndProgress(oldBook.bookId, newBook, newProgress, link)
    parsedCache.remove(oldBook.bookId)
    parsedCache[newBookId] = parsed.copy(title = titleToUse)
    refreshLibraryLocked()
    if (newProgress != null) syncManager.onLocalProgressChanged(newBookId)
    return DownloadImportResult(true, "已更新《$titleToUse》", newBookId)
  }

  private fun bookFormat(bytes: ByteArray): String =
    if (bytes.size >= 2 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) "epub" else "text"

  private fun writeDownloadFile(cleanTitle: String, ext: String, bytes: ByteArray): File {
    val dir = File(appContext.filesDir, "downloads").apply { mkdirs() }
    val fileName = "${safeFileName(cleanTitle)}.$ext"
    val target = File(dir, fileName)
    val tmp = File(dir, "$fileName.tmp")
    tmp.writeBytes(bytes)
    if (target.exists()) target.delete()
    if (!tmp.renameTo(target)) {
      tmp.copyTo(target, overwrite = true)
      tmp.delete()
    }
    return target
  }

  suspend fun openBook(bookId: String): OpenBookData = withContext(Dispatchers.IO) {
    syncManager.syncBeforeOpen()
    val record = db.findBook(bookId) ?: throw IllegalArgumentException("找不到这本书")
    val parsed = parsedCache[bookId] ?: run {
      val bytes = readUriBytes(Uri.parse(record.uri))
      val fallbackTitle = record.title.ifBlank { "未命名书籍" }
      val result = parseBookBytes(bytes, record.format, fallbackTitle)
      parsedCache[bookId] = result
      result
    }
    var updatedRecord = record
    var libraryChanged = false
    if (record.totalChapters != parsed.chapters.size) {
      updatedRecord = record.copy(totalChapters = parsed.chapters.size)
      db.upsertBook(updatedRecord)
      libraryChanged = true
    }
    val link = db.findStoreLinkByLocalId(bookId)
    if (link != null && link.localChapters != parsed.chapters.size) {
      db.upsertStoreLink(link.copy(localChapters = parsed.chapters.size))
      libraryChanged = true
    }
    if (libraryChanged) refreshLibraryLocked()
    db.touchBook(bookId, System.currentTimeMillis())
    val progress = db.getProgress(bookId)
    OpenBookData(updatedRecord, parsed, progress)
  }

  fun saveProgress(
    bookId: String,
    title: String,
    chapter: Int,
    chapterTitle: String,
    ratio: Double,
    totalChapters: Int
  ) {
    val record = ReadingProgress(
      bookId = bookId,
      title = title.take(300),
      chapter = chapter.coerceAtLeast(0),
      chapterTitle = chapterTitle.take(200),
      ratio = ratio.coerceIn(0.0, 1.0),
      totalChapters = totalChapters.coerceAtLeast(0),
      updatedAt = System.currentTimeMillis(),
      deviceId = settings.deviceId,
      deviceName = settings.deviceName
    )
    db.saveProgress(record)
    syncManager.onLocalProgressChanged(bookId)
  }

  fun syncOnLaunch() {
    if (settings.syncCode.isBlank()) return
    scope.launch {
      syncManager.syncNow()
      refreshLibraryLocked()
    }
  }

  suspend fun syncNow(): SyncActionResult = withContext(Dispatchers.IO) {
    val result = syncManager.syncNow()
    refreshLibraryLocked()
    result
  }

  suspend fun createSyncSpace(serverUrl: String, deviceName: String): SyncActionResult =
    withContext(Dispatchers.IO) {
      val result = syncManager.createSpace(serverUrl, deviceName)
      refreshLibraryLocked()
      result
    }

  suspend fun saveSyncSettings(
    serverUrl: String,
    deviceName: String,
    syncCode: String?
  ): SyncActionResult = withContext(Dispatchers.IO) {
    syncManager.saveSettings(serverUrl, deviceName, syncCode)
  }

  private fun parseBookBytes(bytes: ByteArray, format: String, fallbackTitle: String): ParsedBook {
    return if (format == "epub") {
      EpubBookParser.parse(bytes, fallbackTitle)
    } else {
      ParsedBook(
        title = fallbackTitle,
        author = "",
        chapters = TxtBookParser.splitChapters(TxtBookParser.decode(bytes))
      )
    }
  }

  private fun readUriBytes(uri: Uri): ByteArray {
    val input = appContext.contentResolver.openInputStream(uri)
      ?: throw FileNotFoundException("无法打开文件")
    return input.use { stream ->
      var total = 0
      val chunks = ArrayList<ByteArray>()
      val buffer = ByteArray(64 * 1024)
      while (true) {
        val read = stream.read(buffer)
        if (read < 0) break
        total += read
        if (total > 80 * 1024 * 1024) throw IllegalArgumentException("文件超过 80MB")
        chunks.add(buffer.copyOf(read))
      }
      val out = ByteArray(total)
      var offset = 0
      for (chunk in chunks) {
        System.arraycopy(chunk, 0, out, offset, chunk.size)
        offset += chunk.size
      }
      out
    }
  }

  private fun displayName(uri: Uri): String {
    runCatching {
      appContext.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
      )?.use { cursor ->
        if (cursor.moveToFirst()) {
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index >= 0) {
            val name = cursor.getString(index)
            if (!name.isNullOrBlank()) return name
          }
        }
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: "未命名书籍"
  }

  private fun safeFileName(value: String): String {
    val cleaned = value.map { ch ->
      if (
        ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' || ch == '"' ||
        ch == '<' || ch == '>' || ch == '|' || ch.code < 0x20
      ) {
        '_'
      } else {
        ch
      }
    }.joinToString("").trim().trimEnd('.', ' ').take(80)
    return cleaned.ifBlank { "番茄小说" }
  }
}
