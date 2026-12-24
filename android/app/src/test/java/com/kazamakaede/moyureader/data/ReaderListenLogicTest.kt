package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderListenLogicTest {
  @Test
  fun joinsPageTextsAndPrependsChapterTitleOnChapterStart() {
    val text = buildReaderSpeechText(
      pageTexts = listOf("  东京市某处。 ", "", "几只纸鹤自巷道中飞出。"),
      isChapterStart = true,
      chapterTitle = "第683章 风祭家"
    )
    assertEquals("第683章 风祭家\n东京市某处。\n几只纸鹤自巷道中飞出。", text)
  }

  @Test
  fun skipsTitleWhenPageTextAlreadyStartsWithItOrNotChapterStart() {
    assertEquals(
      "第683章 风祭家\n正文",
      buildReaderSpeechText(listOf("第683章 风祭家", "正文"), isChapterStart = true, chapterTitle = "第683章 风祭家")
    )
    assertEquals(
      "正文",
      buildReaderSpeechText(listOf("正文"), isChapterStart = false, chapterTitle = "第683章 风祭家")
    )
    assertEquals("", buildReaderSpeechText(emptyList(), isChapterStart = true, chapterTitle = ""))
  }
}
