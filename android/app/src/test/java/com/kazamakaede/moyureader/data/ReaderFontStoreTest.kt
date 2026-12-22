package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderFontStoreTest {
  @Test
  fun recognizesSupportedFontExtensions() {
    assertEquals("ttf", fontExtensionOf("LXGWWenKai-Regular.TTF"))
    assertEquals("otf", fontExtensionOf("NotoSerifSC.otf"))
    assertEquals("ttc", fontExtensionOf("font.ttc"))
    assertNull(fontExtensionOf("font.woff2"))
    assertNull(fontExtensionOf("font"))
    assertTrue(isSupportedFontFileName("a.ttf"))
    assertFalse(isSupportedFontFileName("a.txt"))
  }

  @Test
  fun extractsDisplayNameFromFileName() {
    assertEquals("霞鹜文楷", fontDisplayNameOf("霞鹜文楷.ttf"))
    assertEquals("MiSans-Regular", fontDisplayNameOf("MiSans-Regular.otf"))
    assertEquals("自定义字体", fontDisplayNameOf(".ttf"))
  }

  @Test
  fun sanitizesUnsafeFontNames() {
    assertEquals("a_b_c", sanitizeFontBaseName("a/b:c"))
    assertEquals("font", sanitizeFontBaseName("   "))
    assertEquals(60, sanitizeFontBaseName("x".repeat(80)).length)
  }
}
