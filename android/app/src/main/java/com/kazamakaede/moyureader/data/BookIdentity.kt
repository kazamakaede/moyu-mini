package com.kazamakaede.moyureader.data

import java.security.MessageDigest

object BookIdentity {
  fun bookIdForBytes(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    val hex = buildString(digest.size * 2) {
      for (byte in digest) {
        val value = byte.toInt() and 0xff
        append("0123456789abcdef"[value ushr 4])
        append("0123456789abcdef"[value and 0x0f])
      }
    }
    return "sha256:$hex"
  }
}
