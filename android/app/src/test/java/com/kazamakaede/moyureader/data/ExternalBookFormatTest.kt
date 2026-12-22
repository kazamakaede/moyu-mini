package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExternalBookFormatTest {
  private val zipBytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x00)
  private val textBytes = "hello".toByteArray()

  @Test
  fun detectsFormatFromExtensionAndMime() {
    assertEquals("text", detectExternalBookFormat("novel.txt", "application/octet-stream", textBytes))
    assertEquals("text", detectExternalBookFormat("readme.md", "", textBytes))
    assertEquals("text", detectExternalBookFormat("content-1", "text/plain", textBytes))
    assertEquals("epub", detectExternalBookFormat("book.epub", "application/octet-stream", zipBytes))
    assertEquals("epub", detectExternalBookFormat("content-2", "application/epub+zip", zipBytes))
  }

  @Test
  fun sniffsZipAsEpubWhenMimeIsUnknown() {
    assertEquals("epub", detectExternalBookFormat("content-3", "application/octet-stream", zipBytes))
    assertEquals("epub", detectExternalBookFormat("content-4", "", zipBytes))
  }

  @Test
  fun rejectsUnknownOrUnsupportedFiles() {
    assertNull(detectExternalBookFormat("photo.png", "image/png", textBytes))
    assertNull(detectExternalBookFormat("archive.zip", "application/zip", textBytes))
    assertNull(detectExternalBookFormat("content", "application/octet-stream", textBytes))
  }
}
