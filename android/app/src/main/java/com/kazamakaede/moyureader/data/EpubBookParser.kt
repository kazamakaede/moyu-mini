package com.kazamakaede.moyureader.data

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.net.URLDecoder
import java.util.zip.ZipInputStream

object EpubBookParser {
  private const val MAX_ENTRIES = 5000
  private const val MAX_TOTAL_BYTES = 60L * 1024 * 1024
  private const val MAX_ITEM_BYTES = 8 * 1024 * 1024
  private const val MAX_CHAPTERS = 2000

  private val containerRegex = Regex("""<rootfile\b[^>]*>""", RegexOption.IGNORE_CASE)
  private val itemRegex = Regex("""<item\b[^>]*>""", RegexOption.IGNORE_CASE)
  private val itemRefRegex = Regex("""<itemref\b[^>]*>""", RegexOption.IGNORE_CASE)
  private val referenceRegex = Regex("""<reference\b[^>]*>""", RegexOption.IGNORE_CASE)
  private val titleRegex = Regex("""<dc:title[^>]*>([\s\S]*?)</dc:title>""", RegexOption.IGNORE_CASE)
  private val creatorRegex = Regex("""<dc:creator[^>]*>([\s\S]*?)</dc:creator>""", RegexOption.IGNORE_CASE)
  private val bodyRegex = Regex("""<body\b[^>]*>([\s\S]*?)</body>""", RegexOption.IGNORE_CASE)
  private val headingRegex = Regex("""<h[1-3]\b[^>]*>([\s\S]*?)</h[1-3]>""", RegexOption.IGNORE_CASE)
  private val htmlTitleRegex = Regex("""<title\b[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
  private val leadingHeadingRegex = Regex("""^\s*<h[1-6]\b[^>]*>[\s\S]*?</h[1-6]>""", RegexOption.IGNORE_CASE)
  private val nonTextBlockRegex = Regex(
    """<(style|script|textarea|option|noscript)\b[^>]*>[\s\S]*?</\1>""",
    RegexOption.IGNORE_CASE
  )
  private val blockCloseRegex = Regex(
    """</(?:p|div|h[1-6]|blockquote|li|tr)>""",
    RegexOption.IGNORE_CASE
  )
  private val brRegex = Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE)
  private val tagRegex = Regex("""<[^>]+>""")
  private val whitespaceBeforeNewline = Regex("""[ \t]+\n""")
  private val manyNewlines = Regex("""\n{3,}""")
  private val metadataWhitespace = Regex("""\s+""")
  private val numericHexEntity = Regex("""&#x([0-9a-fA-F]+);""")
  private val numericEntity = Regex("""&#(\d+);""")
  private val nonStoryTitles = setOf(
    "简介", "内容简介", "作品简介", "目录", "版权", "版权信息", "封面"
  )

  fun parse(bytes: ByteArray, fallbackTitle: String): ParsedBook {
    val entries = readEntries(bytes)
    val lowerNames = entries.keys.associateBy { it.lowercase() }

    fun findPath(path: String): String? {
      val normalized = normalizePath(path)
      if (entries.containsKey(normalized)) return normalized
      return lowerNames[normalized.lowercase()]
    }

    fun readText(path: String): String {
      val key = findPath(path) ?: throw IllegalArgumentException("EPUB 缺少文件：$path")
      return TxtBookParser.decode(entries.getValue(key))
    }

    val container = readText("META-INF/container.xml")
    val rootfileTag = containerRegex.find(container)?.value ?: ""
    val rootfile = attr(rootfileTag, "full-path")
    if (rootfile.isBlank()) throw IllegalArgumentException("EPUB 缺少 OPF 路径")
    val opfPath = normalizePath(rootfile)
    val opf = readText(opfPath)
    val baseDir = if (opfPath.contains('/')) opfPath.substring(0, opfPath.lastIndexOf('/') + 1) else ""

    val manifest = LinkedHashMap<String, String>()
    val skipPaths = HashSet<String>()
    for (tag in itemRegex.findAll(opf).map { it.value }) {
      val id = attr(tag, "id")
      val href = attr(tag, "href")
      val media = attr(tag, "media-type")
      if (id.isBlank() || href.isBlank()) continue
      val properties = attr(tag, "properties").lowercase().split(Regex("\\s+"))
      if ("nav" in properties) {
        skipPaths.add(normalizePath(baseDir + decodePath(href.substringBefore('#'))))
      }
      if (media.isNotBlank() && !Regex("xhtml|html|xml", RegexOption.IGNORE_CASE).containsMatchIn(media)) {
        continue
      }
      manifest[id] = href
    }
    for (tag in referenceRegex.findAll(opf).map { it.value }) {
      val type = attr(tag, "type").lowercase()
      val href = attr(tag, "href")
      if (href.isBlank()) continue
      val title = attr(tag, "title").replace(Regex("\\s+"), "")
      if (type == "toc" || type == "cover" || type == "copyright" || type == "title-page" ||
        title in nonStoryTitles
      ) {
        skipPaths.add(normalizePath(baseDir + decodePath(href.substringBefore('#'))))
      }
    }
    fun isAuxiliaryChapter(title: String): Boolean =
      title.replace(Regex("\\s+"), "") in nonStoryTitles
    val order = itemRefRegex.findAll(opf)
      .map { attr(it.value, "idref") }
      .filter { it.isNotBlank() && manifest.containsKey(it) }
      .toList()
      .ifEmpty { manifest.keys.toList() }

    val title = titleRegex.find(opf)?.groupValues?.get(1)
      ?.let { decodeMetadata(it) }
      ?.takeIf { it.isNotBlank() }
      ?: fallbackTitle
    val author = creatorRegex.find(opf)?.groupValues?.get(1)?.let { decodeMetadata(it) } ?: ""

    val chapters = ArrayList<ParsedChapter>()
    for (id in order) {
      if (chapters.size >= MAX_CHAPTERS) break
      val href = manifest[id] ?: continue
      val hrefPath = decodePath(href.substringBefore('#'))
      val path = normalizePath(baseDir + hrefPath)
      if (path in skipPaths) continue
      val xhtml = runCatching { readText(path) }.getOrNull() ?: continue
      val chapter = toChapter(xhtml, chapters.size + 1) ?: continue
      if (isAuxiliaryChapter(chapter.title)) continue
      chapters.add(chapter)
    }

    if (chapters.isEmpty()) {
      val names = entries.keys
        .filter { Regex("""\.x?html?$""", RegexOption.IGNORE_CASE).containsMatchIn(it) }
        .sorted()
      for (name in names) {
        if (chapters.size >= MAX_CHAPTERS) break
        if (name in skipPaths) continue
        val xhtml = TxtBookParser.decode(entries.getValue(name))
        val chapter = toChapter(xhtml, chapters.size + 1) ?: continue
        if (isAuxiliaryChapter(chapter.title)) continue
        chapters.add(chapter)
      }
    }
    if (chapters.isEmpty()) throw IllegalArgumentException("EPUB 里没有找到可读章节")
    return ParsedBook(title.ifBlank { fallbackTitle }, author, chapters)
  }

  private fun readEntries(bytes: ByteArray): Map<String, ByteArray> {
    val entries = LinkedHashMap<String, ByteArray>()
    var total = 0L
    var count = 0
    ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
      var entry = zip.nextEntry
      while (entry != null) {
        count += 1
        if (count > MAX_ENTRIES) throw IllegalArgumentException("EPUB 文件条目过多")
        if (!entry.isDirectory) {
          val data = readCurrentEntry(zip)
          if (data.size > MAX_ITEM_BYTES) throw IllegalArgumentException("EPUB 单个文件过大")
          total += data.size
          if (total > MAX_TOTAL_BYTES) throw IllegalArgumentException("EPUB 解压后内容过大")
          entries[normalizePath(entry.name)] = data
        }
        entry = zip.nextEntry
      }
    }
    return entries
  }

  private fun readCurrentEntry(zip: ZipInputStream): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
      val read = zip.read(buffer)
      if (read <= 0) break
      out.write(buffer, 0, read)
      if (out.size() > MAX_ITEM_BYTES) throw IllegalArgumentException("EPUB 单个文件过大")
    }
    return out.toByteArray()
  }

  private fun toChapter(xhtml: String, index: Int): ParsedChapter? {
    val body = bodyRegex.find(xhtml)?.groupValues?.get(1) ?: xhtml
    val heading = headingRegex.find(body)?.groupValues?.get(1)
      ?.let { htmlToText(it) }
      ?.takeIf { it.isNotBlank() }
      ?: htmlTitleRegex.find(xhtml)?.groupValues?.get(1)
        ?.let { htmlToText(it) }
        ?.takeIf { it.isNotBlank() }
      ?: ""
    val cleaned = body.replaceFirst(leadingHeadingRegex, "")
    val text = htmlToText(cleaned)
    if (text.isBlank()) return null
    return ParsedChapter(
      (heading.ifBlank { "第 $index 章" }).take(120),
      text
    )
  }

  private fun htmlToText(html: String): String {
    var value = html.replace(nonTextBlockRegex, "")
    value = blockCloseRegex.replace(value, "\n")
    value = brRegex.replace(value, "\n")
    value = tagRegex.replace(value, "")
    value = decodeHtmlEntities(value)
    return value
      .replace('\u00a0', ' ')
      .replace(whitespaceBeforeNewline, "\n")
      .replace(manyNewlines, "\n\n")
      .trim()
  }

  private fun attr(tag: String, name: String): String {
    val regex = Regex("""${Regex.escape(name)}\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
    val match = regex.find(tag) ?: return ""
    return decodeMetadata(match.groupValues[1].ifEmpty { match.groupValues[2] })
  }

  private fun decodeMetadata(value: String): String {
    return decodeHtmlEntities(value).replace(metadataWhitespace, " ").trim()
  }

  private fun decodeHtmlEntities(value: String): String {
    var result = value
      .replace("&lt;", "<")
      .replace("&gt;", ">")
      .replace("&quot;", "\"")
      .replace("&apos;", "'")
      .replace("&nbsp;", "\u00a0")
    result = numericHexEntity.replace(result) { match ->
      val code = match.groupValues[1].toIntOrNull(16)
      if (code == null || code !in 0..0x10ffff) match.value else String(Character.toChars(code))
    }
    result = numericEntity.replace(result) { match ->
      val code = match.groupValues[1].toIntOrNull()
      if (code == null || code !in 0..0x10ffff) match.value else String(Character.toChars(code))
    }
    return result.replace("&amp;", "&")
  }

  private fun decodePath(value: String): String {
    return runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
  }

  private fun normalizePath(path: String): String {
    val parts = path.replace('\\', '/').split('/')
    val out = ArrayList<String>()
    for (part in parts) {
      when {
        part.isEmpty() || part == "." -> Unit
        part == ".." -> if (out.isNotEmpty()) out.removeAt(out.size - 1)
        else -> out.add(part)
      }
    }
    return out.joinToString("/")
  }
}
