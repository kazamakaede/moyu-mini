package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StoreUpdateLogicTest {
  private fun chapters(vararg titles: String): List<ParsedChapter> =
    titles.map { ParsedChapter(it, "body") }

  @Test
  fun detectsUpdateOnlyWhenLatestIsNewer() {
    assertFalse(hasStoreUpdate(latestChapters = 0, remoteChapters = 0))
    assertFalse(hasStoreUpdate(latestChapters = 120, remoteChapters = 120))
    assertFalse(hasStoreUpdate(latestChapters = 119, remoteChapters = 120))
    assertTrue(hasStoreUpdate(latestChapters = 121, remoteChapters = 120))
  }

  @Test
  fun linkHasUpdateReflectsChapterDifference() {
    val base = StoreBookLink(
      storeBookId = "1",
      localBookId = "local",
      title = "书",
      author = "作者",
      finished = false,
      remoteChapters = 100,
      latestChapters = 100,
      localChapters = 100,
      lastCheckedAt = 0L,
      updatedAt = 0L
    )
    assertFalse(base.hasUpdate)
    assertTrue(base.copy(latestChapters = 105).hasUpdate)
  }

  @Test
  fun migratesProgressByChapterTitle() {
    val newChapters = chapters("第一章 开端", "第二章 风起", "第三章 新章", "第四章 结局")
    assertEquals(1, migratedChapterIndex(1, "第二章 风起", newChapters))
    assertEquals(1, migratedChapterIndex(1, " 第二章 风起 ", newChapters))
  }

  @Test
  fun fallsBackToClampedChapterIndexWhenTitleMissing() {
    val newChapters = chapters("第一章 开端", "第二章 风起", "第三章 新章")
    assertEquals(0, migratedChapterIndex(0, "旧标题", newChapters))
    assertEquals(2, migratedChapterIndex(9, "", newChapters))
    assertEquals(0, migratedChapterIndex(3, "不存在", emptyList()))
  }
}
