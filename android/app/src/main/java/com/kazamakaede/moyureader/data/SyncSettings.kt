package com.kazamakaede.moyureader.data

import android.content.Context
import android.os.Build
import org.json.JSONArray
import java.util.UUID

class SyncSettings(context: Context) {
  private val prefs = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

  var serverUrl: String
    get() = prefs.getString("sync_server_url", DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
    set(value) = prefs.edit().putString("sync_server_url", value).apply()

  var syncCode: String
    get() = prefs.getString("sync_code", "") ?: ""
    set(value) = prefs.edit().putString("sync_code", value).apply()

  var deviceName: String
    get() = prefs.getString("device_name", defaultDeviceName()) ?: defaultDeviceName()
    set(value) = prefs.edit().putString("device_name", value).apply()

  val deviceId: String
    get() {
      val existing = prefs.getString("device_id", "") ?: ""
      if (existing.isNotBlank()) return existing
      val generated = UUID.randomUUID().toString()
      prefs.edit().putString("device_id", generated).apply()
      return generated
    }

  var lastSyncRevision: Long
    get() = prefs.getLong("last_sync_revision", 0L)
    set(value) = prefs.edit().putLong("last_sync_revision", value).apply()

  var lastSyncAt: Long
    get() = prefs.getLong("sync_last_at", 0L)
    set(value) = prefs.edit().putLong("sync_last_at", value).apply()

  var fontSize: Int
    get() = prefs.getInt("reader_font_size", 18)
    set(value) = prefs.edit().putInt("reader_font_size", value.coerceIn(12, 32)).apply()

  var lineHeight: Float
    get() = prefs.getFloat("reader_line_height", 1.8f)
    set(value) = prefs.edit().putFloat("reader_line_height", value.coerceIn(1.2f, 2.4f)).apply()

  var readerFontId: String
    get() = prefs.getString("reader_font_id", FONT_SYSTEM_SERIF) ?: FONT_SYSTEM_SERIF
    set(value) = prefs.edit()
      .putString("reader_font_id", value.trim().ifBlank { FONT_SYSTEM_SERIF })
      .apply()

  var readerTtsRate: Float
    get() = prefs.getFloat("reader_tts_rate", 1.0f).coerceIn(0.5f, 2.0f)
    set(value) = prefs.edit().putFloat("reader_tts_rate", value.coerceIn(0.5f, 2.0f)).apply()

  var readerAutoReadSeconds: Int
    get() = prefs.getInt("reader_auto_read_seconds", 15).coerceIn(5, 60)
    set(value) = prefs.edit().putInt("reader_auto_read_seconds", value.coerceIn(5, 60)).apply()

  var themeMode: String
    get() = prefs.getString("theme_mode", "system") ?: "system"
    set(value) = prefs.edit().putString("theme_mode", value).apply()

  var storeServerUrl: String
    get() = prefs.getString("store_server_url", DEFAULT_STORE_URL) ?: DEFAULT_STORE_URL
    set(value) = prefs.edit().putString("store_server_url", value).apply()

  var storePassword: String
    get() = prefs.getString("store_password", "") ?: ""
    set(value) = prefs.edit().putString("store_password", value).apply()

  fun pendingIds(): List<String> {
    val raw = prefs.getString("sync_pending", "[]") ?: "[]"
    return try {
      val array = JSONArray(raw)
      (0 until array.length()).mapNotNull { index ->
        array.optString(index).takeIf { it.isNotBlank() }
      }
    } catch (_: Exception) {
      emptyList()
    }
  }

  fun setPendingIds(ids: List<String>) {
    val array = JSONArray()
    ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(500).forEach { array.put(it) }
    prefs.edit().putString("sync_pending", array.toString()).apply()
  }

  fun addPendingId(id: String) {
    val current = pendingIds().toMutableList()
    if (!current.contains(id)) {
      current.add(id)
      setPendingIds(current)
    }
  }

  private fun defaultDeviceName(): String {
    val model = Build.MODEL?.trim().orEmpty()
    return if (model.isEmpty()) "Android" else "Android $model"
  }

  companion object {
    const val DEFAULT_SERVER_URL = "https://moyu.liaoym.cloud"
    const val DEFAULT_STORE_URL = "https://moyu.liaoym.cloud/tomato"
  }
}
