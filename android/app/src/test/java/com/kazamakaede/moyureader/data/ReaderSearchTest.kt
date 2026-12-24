package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderSearchTest {
  private val chapters = listOf(
    ParsedChapter("第1章 开端", "这是第一段，墨鱼测试。\n这里也有墨鱼，还有墨鱼干。"),
    ParsedChapter("第2章 继续", "Another line with MOYU and moyu."),
    ParsedChapter("第3章 空", "")
  )

  @Test
  fun blankQueryReturnsEmpty() {
    assertEquals(0, searchReaderChapters(chapters, "   ").totalCount)
    assertEquals(0, searchReaderChapters(emptyList(), "墨鱼").totalCount)
  }

  @Test
  fun findsMatchesAcrossChaptersWithCorrectOffsets() {
    val outcome = searchReaderChapters(chapters, "墨鱼")
    assertEquals(3, outcome.totalCount)
    assertEquals(3, outcome.matches.size)
    assertEquals(listOf(0, 0, 0), outcome.matches.map { it.chapterIndex })
    for (match in outcome.matches) {
      val text = chapters[match.chapterIndex].text
      assertEquals("墨鱼", text.substring(match.start, match.end))
      assertEquals("墨鱼", match.snippet.substring(match.highlightStart, match.highlightEnd))
    }
  }

  @Test
  fun matchesCaseInsensitively() {
    val outcome = searchReaderChapters(chapters, "moyu")
    assertEquals(2, outcome.totalCount)
    assertEquals(listOf(1, 1), outcome.matches.map { it.chapterIndex })
    assertEquals(2, outcome.matches.size)
  }

  @Test
  fun limitCapsListButKeepsTotalCount() {
    val outcome = searchReaderChapters(chapters, "墨鱼", limit = 1)
    assertEquals(1, outcome.matches.size)
    assertEquals(3, outcome.totalCount)
  }
}
