package com.kazamakaede.moyureader.data

data class StoreBookMeta(
  val storeBookId: String,
  val title: String,
  val author: String,
  val finished: Boolean,
  val chapterCount: Int
)

data class StoreBookLink(
  val storeBookId: String,
  val localBookId: String,
  val title: String,
  val author: String,
  val finished: Boolean,
  val remoteChapters: Int,
  val latestChapters: Int,
  val localChapters: Int,
  val lastCheckedAt: Long,
  val updatedAt: Long
) {
  val hasUpdate: Boolean get() = hasStoreUpdate(latestChapters, remoteChapters)
}

const val StoreUpdateCheckIntervalMs = 6 * 60 * 60 * 1000L

fun hasStoreUpdate(latestChapters: Int, remoteChapters: Int): Boolean =
  latestChapters > 0 && latestChapters > remoteChapters

fun migratedChapterIndex(
  oldChapter: Int,
  oldChapterTitle: String,
  chapters: List<ParsedChapter>
): Int {
  if (chapters.isEmpty()) return 0
  val title = oldChapterTitle.trim()
  if (title.isNotEmpty()) {
    val matched = chapters.indexOfFirst { it.title.trim() == title }
    if (matched >= 0) return matched
  }
  return oldChapter.coerceIn(0, chapters.lastIndex)
}
