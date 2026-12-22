package com.kazamakaede.moyureader.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncLogicTest {
  private fun progress(updatedAt: Long, deviceId: String) = ReadingProgress(
    bookId = "sha256:test",
    title = "书",
    chapter = 1,
    chapterTitle = "第二章",
    ratio = 0.5,
    totalChapters = 10,
    updatedAt = updatedAt,
    deviceId = deviceId,
    deviceName = deviceId
  )

  @Test
  fun newerTimestampWins() {
    assertTrue(isProgressNewer(progress(2000, "a"), progress(1000, "z")))
    assertFalse(isProgressNewer(progress(1000, "z"), progress(2000, "a")))
  }

  @Test
  fun sameTimestampTieBreaksByDeviceId() {
    assertTrue(isProgressNewer(progress(1000, "b"), progress(1000, "a")))
    assertFalse(isProgressNewer(progress(1000, "a"), progress(1000, "b")))
  }
}
