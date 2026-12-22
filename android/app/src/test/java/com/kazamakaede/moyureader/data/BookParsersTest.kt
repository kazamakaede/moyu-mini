package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BookParsersTest {
  @Test
  fun bookIdMatchesDesktopSha256Vector() {
    assertEquals(
      "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
      BookIdentity.bookIdForBytes("abc".toByteArray(Charsets.UTF_8))
    )
  }

  @Test
  fun txtDecodesUtf8AndGb18030() {
    val text = "第一章 开始\n\n中文正文"
    val utf8 = TxtBookParser.decode(text.toByteArray(Charsets.UTF_8))
    assertEquals(text, utf8)
    val gb = text.toByteArray(Charset.forName("GB18030"))
    assertEquals(text, TxtBookParser.decode(gb))
  }

  @Test
  fun txtChapterSplitMatchesDesktopRules() {
    val text = "这是前言内容\n第一章 开始\n正文一\n第二章 继续\n正文二\nChapter 3\nEnglish body"
    val chapters = TxtBookParser.splitChapters(text)
    assertEquals(listOf("前言", "第一章 开始", "第二章 继续", "Chapter 3"), chapters.map { it.title })
    assertEquals("正文一", chapters[1].text)
    assertEquals("English body", chapters[3].text)
  }

  @Test
  fun epubParsesMetadataAndSpineChapters() {
    val bytes = buildEpub()
    val book = EpubBookParser.parse(bytes, "fallback")
    assertEquals("测试书", book.title)
    assertEquals("作者甲", book.author)
    assertEquals(listOf("第一章 开始", "第二章 继续"), book.chapters.map { it.title })
    assertTrue(book.chapters[0].text.contains("这是第一章正文。"))
    assertTrue(book.chapters[0].text.contains("第二段。"))
    assertTrue(book.chapters[1].text.contains("第二章正文。"))
  }

  private fun buildEpub(): ByteArray {
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      fun put(name: String, content: String) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(content.toByteArray(Charsets.UTF_8))
        zip.closeEntry()
      }
      put("mimetype", "application/epub+zip")
      put(
        "META-INF/container.xml",
        """<?xml version="1.0"?><container><rootfiles><rootfile full-path="OEBPS/content.opf"/></rootfiles></container>"""
      )
      put(
        "OEBPS/content.opf",
        """<?xml version="1.0"?>
          <package xmlns:dc="http://purl.org/dc/elements/1.1/">
            <metadata><dc:title>测试书</dc:title><dc:creator>作者甲</dc:creator></metadata>
            <manifest>
              <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
              <item id="aux" href="aux_00000.xhtml" media-type="application/xhtml+xml"/>
              <item id="toc" href="table-of-contents.html" media-type="application/xhtml+xml"/>
              <item id="c1" href="ch1.xhtml" media-type="application/xhtml+xml"/>
              <item id="c2" href="ch2.xhtml" media-type="application/xhtml+xml"/>
            </manifest>
            <spine>
              <itemref idref="aux"/><itemref idref="toc"/><itemref idref="c1"/><itemref idref="c2"/>
            </spine>
            <guide>
              <reference type="toc" title="目录" href="nav.xhtml"/>
              <reference type="text" title="简介" href="aux_00000.xhtml"/>
              <reference type="text" title="目录" href="table-of-contents.html"/>
            </guide>
          </package>"""
      )
      put("OEBPS/nav.xhtml", """<html><body><h1>目录</h1><p>导航</p></body></html>""")
      put("OEBPS/aux_00000.xhtml", """<html><body><h1>简介</h1><p>这是简介。</p></body></html>""")
      put("OEBPS/table-of-contents.html", """<html><body><p>目录页</p></body></html>""")
      put(
        "OEBPS/ch1.xhtml",
        """<html><head><title>一</title></head><body>
          <h1>第一章 开始</h1><p>这是第一章正文。</p><p>第二段。</p>
          </body></html>"""
      )
      put(
        "OEBPS/ch2.xhtml",
        """<html><body><h2>第二章 继续</h2><p>第二章正文。</p></body></html>"""
      )
    }
    return out.toByteArray()
  }
}
