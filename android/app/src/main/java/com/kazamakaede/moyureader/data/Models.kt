package com.kazamakaede.moyureader.data

data class ParsedChapter(
  val title: String,
  val text: String
)

data class ParsedBook(
  val title: String,
  val author: String,
  val chapters: List<ParsedChapter>
)

data class BookRecord(
  val bookId: String,
  val uri: String,
  val title: String,
  val author: String,
  val format: String,
  val totalChapters: Int,
  val lastOpenedAt: Long
)

data class ReadingProgress(
  val bookId: String,
  val title: String,
  val chapter: Int,
  val chapterTitle: String,
  val ratio: Double,
  val totalChapters: Int,
  val updatedAt: Long,
  val deviceId: String,
  val deviceName: String
)

data class BookWithProgress(
  val book: BookRecord,
  val progress: ReadingProgress?
)

data class OpenBookData(
  val book: BookRecord,
  val parsed: ParsedBook,
  val progress: ReadingProgress?
)

data class SyncUiState(
  val serverUrl: String,
  val deviceName: String,
  val configured: Boolean,
  val status: String,
  val message: String,
  val lastSyncAt: Long?
)

data class SyncActionResult(
  val ok: Boolean,
  val message: String,
  val syncCode: String? = null
)

data class ImportResult(
  val ok: Boolean,
  val message: String,
  val bookId: String? = null
)

fun isProgressNewer(candidate: ReadingProgress, existing: ReadingProgress): Boolean {
  if (candidate.updatedAt != existing.updatedAt) return candidate.updatedAt > existing.updatedAt
  return candidate.deviceId > existing.deviceId
}
