package com.kazamakaede.moyureader.data

const val READER_SEARCH_LIMIT = 200

data class ReaderSearchMatch(
  val chapterIndex: Int,
  val chapterTitle: String,
  val start: Int,
  val end: Int,
  val snippet: String,
  val highlightStart: Int,
  val highlightEnd: Int
)

data class ReaderSearchOutcome(
  val matches: List<ReaderSearchMatch>,
  val totalCount: Int
)

fun searchReaderChapters(
  chapters: List<ParsedChapter>,
  rawQuery: String,
  limit: Int = READER_SEARCH_LIMIT
): ReaderSearchOutcome {
  val query = rawQuery.trim()
  if (query.isEmpty() || limit <= 0) return ReaderSearchOutcome(emptyList(), 0)
  val matches = ArrayList<ReaderSearchMatch>(minOf(limit, 64))
  var total = 0
  for ((chapterIndex, chapter) in chapters.withIndex()) {
    val text = chapter.text
    var from = 0
    while (from <= text.length - query.length) {
      val found = text.indexOf(query, from, ignoreCase = true)
      if (found < 0) break
      total += 1
      if (matches.size < limit) {
        matches.add(buildSearchMatch(chapterIndex, chapter.title, text, found, found + query.length))
      }
      from = found + query.length
    }
  }
  return ReaderSearchOutcome(matches, total)
}

private fun buildSearchMatch(
  chapterIndex: Int,
  chapterTitle: String,
  text: String,
  start: Int,
  end: Int
): ReaderSearchMatch {
  val snippetStart = (start - 18).coerceAtLeast(0)
  val snippetEnd = (end + 42).coerceAtMost(text.length)
  val raw = text.substring(snippetStart, snippetEnd).replace('\n', ' ').replace('\r', ' ')
  val prefix = if (snippetStart > 0) "…" else ""
  val suffix = if (snippetEnd < text.length) "…" else ""
  val highlightStart = prefix.length + (start - snippetStart)
  return ReaderSearchMatch(
    chapterIndex = chapterIndex,
    chapterTitle = chapterTitle,
    start = start,
    end = end,
    snippet = prefix + raw + suffix,
    highlightStart = highlightStart,
    highlightEnd = highlightStart + (end - start)
  )
}
