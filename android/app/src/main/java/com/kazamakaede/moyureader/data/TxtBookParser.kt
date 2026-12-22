package com.kazamakaede.moyureader.data

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

object TxtBookParser {
  private val chapterPattern = Regex(
    """^\s*(?:第[0-9零〇一二三四五六七八九十百千万两]+[章节回卷集部篇]|(?:序章|序言|楔子|前言|引子|后记|尾声|终章|番外)|Chapter\s+\d+)""",
    RegexOption.IGNORE_CASE
  )
  private val newlinePattern = Regex("\\r\\n?")

  fun decode(bytes: ByteArray): String {
    decodeStrict(bytes, Charsets.UTF_8)?.let { return it }
    for (name in listOf("GB18030", "GBK")) {
      val charset = runCatching { Charset.forName(name) }.getOrNull() ?: continue
      return String(bytes, charset)
    }
    return String(bytes, Charsets.UTF_8)
  }

  fun splitChapters(text: String): List<ParsedChapter> {
    val normalized = text.replace(newlinePattern, "\n")
    val lines = normalized.split("\n")
    val starts = ArrayList<Int>()
    val titles = ArrayList<String>()
    for ((index, raw) in lines.withIndex()) {
      val line = raw.trim()
      if (line.isNotEmpty() && line.length <= 80 && chapterPattern.containsMatchIn(line)) {
        starts.add(index)
        titles.add(line)
      }
    }
    if (starts.isEmpty()) {
      return listOf(ParsedChapter("全文", normalized.trim().ifEmpty { "（空文件）" }))
    }
    val chapters = ArrayList<ParsedChapter>()
    val preface = lines.subList(0, starts[0]).joinToString("\n").trim()
    if (preface.isNotEmpty()) chapters.add(ParsedChapter("前言", preface))
    for (index in starts.indices) {
      val start = starts[index]
      val end = if (index + 1 < starts.size) starts[index + 1] else lines.size
      val content = lines.subList(start + 1, end).joinToString("\n").trim()
      chapters.add(
        ParsedChapter(
          titles[index].take(60),
          content.ifEmpty { "（本章为空）" }
        )
      )
    }
    return chapters
  }

  private fun decodeStrict(bytes: ByteArray, charset: Charset): String? {
    return try {
      charset.newDecoder()
        .onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT)
        .decode(ByteBuffer.wrap(bytes))
        .toString()
    } catch (_: Exception) {
      null
    }
  }
}
