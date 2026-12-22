package com.kazamakaede.moyureader.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdaterTest {
  private val validSha = "a".repeat(64)

  private fun manifestJson(
    versionCode: Long = 6,
    versionName: String = "0.3.2",
    url: String = "https://example.cos.ap-guangzhou.myqcloud.com/moyu-mini/android/0.3.2/MOYU-Reader-0.3.2.apk",
    size: Long = 7585046,
    sha256: String = validSha
  ): String =
    """{"versionCode":$versionCode,"versionName":"$versionName","url":"$url","size":$size,"sha256":"$sha256"}"""

  @Test
  fun parsesValidManifest() {
    val info = parseAppUpdateManifest(manifestJson())
    assertNotNull(info)
    assertEquals(6L, info!!.versionCode)
    assertEquals("0.3.2", info.versionName)
    assertEquals(7585046L, info.size)
    assertEquals(validSha, info.sha256)
  }

  @Test
  fun rejectsInvalidManifests() {
    assertNull(parseAppUpdateManifest("not json"))
    assertNull(parseAppUpdateManifest(manifestJson(versionCode = 0)))
    assertNull(parseAppUpdateManifest(manifestJson(versionName = " ")))
    assertNull(parseAppUpdateManifest(manifestJson(size = 0)))
    assertNull(parseAppUpdateManifest(manifestJson(url = "http://example.com/app.apk")))
    assertNull(parseAppUpdateManifest(manifestJson(sha256 = "abc")))
    assertNull(parseAppUpdateManifest(manifestJson(sha256 = "g".repeat(64))))
  }

  @Test
  fun parsesUpdateNotes() {
    val info = parseAppUpdateManifest(
      """{"versionCode":6,"versionName":"0.3.2","url":"https://example.com/app.bin","size":10,"sha256":"$validSha","notes":[" 修复  bug ", "", "新增功能"]}"""
    )
    assertNotNull(info)
    assertEquals(listOf("修复 bug", "新增功能"), info!!.notes)
    assertEquals(emptyList<String>(), parseAppUpdateManifest(manifestJson())!!.notes)
  }

  @Test
  fun comparesVersionCodes() {
    assertTrue(isNewerVersion(6, 5))
    assertFalse(isNewerVersion(5, 5))
    assertFalse(isNewerVersion(4, 5))
  }

  @Test
  fun sanitizesApkFileName() {
    assertEquals("MOYU-Reader-0.3.2.apk", updateApkFileName("0.3.2"))
    assertEquals("MOYU-Reader-_a_b_c.apk", updateApkFileName("../a b/c"))
    assertEquals("MOYU-Reader-update.apk", updateApkFileName("..."))
  }

  @Test
  fun formatsUpdateSize() {
    assertEquals("7.2 MB", formatUpdateSize(7585046))
    assertEquals("512 KB", formatUpdateSize(512 * 1024))
  }
}
