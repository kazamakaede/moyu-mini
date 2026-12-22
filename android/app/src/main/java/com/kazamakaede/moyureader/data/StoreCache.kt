package com.kazamakaede.moyureader.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

const val StoreRankCacheTtlMs = 30 * 60 * 1000L
val StoreRankPreloadOrder = listOf(1 to 2, 1 to 1, 0 to 2, 0 to 1)

object StoreCoverMemory {
  private val cache = object : LruCache<String, ImageBitmap>(32 * 1024) {
    override fun sizeOf(key: String, value: ImageBitmap): Int =
      (runCatching { value.asAndroidBitmap().byteCount / 1024 }.getOrDefault(256)).coerceAtLeast(1)
  }

  fun get(url: String): ImageBitmap? = cache.get(url)

  fun put(url: String, bitmap: ImageBitmap) {
    cache.put(url, bitmap)
  }

  fun preload(url: String, bytes: ByteArray) {
    if (url.isEmpty() || bytes.isEmpty() || cache.get(url) != null) return
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return
    cache.put(url, bitmap.asImageBitmap())
  }
}

class StoreCache(context: Context) {
  data class RankCache(val savedAt: Long, val items: List<StoreBookDetail>)

  private val root = File(context.applicationContext.filesDir, "store_cache").apply { mkdirs() }
  private val ranksDir = File(root, "ranks").apply { mkdirs() }
  private val coversDir = File(root, "covers").apply { mkdirs() }
  private val rankMemory = ConcurrentHashMap<String, RankCache>()

  fun readRank(channel: Int, listType: Int): RankCache? {
    val key = rankKey(channel, listType)
    rankMemory[key]?.let { return it }
    val file = File(ranksDir, "$key.json")
    if (!file.exists()) return null
    return runCatching {
      val json = JSONObject(file.readText())
      val savedAt = json.optLong("savedAt", 0L)
      val array = json.optJSONArray("items") ?: JSONArray()
      val items = ArrayList<StoreBookDetail>(array.length())
      for (i in 0 until array.length()) {
        val obj = array.optJSONObject(i) ?: continue
        items.add(parseDetail(obj))
      }
      if (items.isEmpty()) {
        null
      } else {
        RankCache(savedAt, items).also { rankMemory[key] = it }
      }
    }.getOrNull()
  }

  fun writeRank(channel: Int, listType: Int, items: List<StoreBookDetail>) {
    if (items.isEmpty()) return
    saveRank(rankKey(channel, listType), System.currentTimeMillis(), items)
  }

  fun updateRankDetail(channel: Int, listType: Int, detail: StoreBookDetail) {
    val current = readRank(channel, listType) ?: return
    if (current.items.none { it.bookId == detail.bookId }) return
    val updated = current.items.map { item ->
      if (item.bookId == detail.bookId) detail else item
    }
    if (updated == current.items) return
    saveRank(rankKey(channel, listType), current.savedAt, updated)
  }

  private fun saveRank(key: String, savedAt: Long, items: List<StoreBookDetail>) {
    val array = JSONArray()
    items.forEach { array.put(detailJson(it)) }
    val payload = JSONObject().put("savedAt", savedAt).put("items", array)
    val file = File(ranksDir, "$key.json")
    val tmp = File(ranksDir, "$key.json.tmp")
    runCatching {
      tmp.writeText(payload.toString())
      if (file.exists()) file.delete()
      if (!tmp.renameTo(file)) {
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
      }
      rankMemory[key] = RankCache(savedAt, items)
    }
  }

  fun readCover(url: String): ByteArray? {
    val file = File(coversDir, "${hash(url)}.img")
    if (!file.exists() || file.length() <= 0L) return null
    return runCatching { file.readBytes() }.getOrNull()
  }

  fun writeCover(url: String, bytes: ByteArray) {
    if (bytes.isEmpty()) return
    runCatching {
      val name = hash(url)
      val file = File(coversDir, "$name.img")
      val tmp = File(coversDir, "$name.img.tmp")
      tmp.writeBytes(bytes)
      if (file.exists()) file.delete()
      if (!tmp.renameTo(file)) {
        tmp.copyTo(file, overwrite = true)
        tmp.delete()
      }
    }
  }

  private fun rankKey(channel: Int, listType: Int) = "${channel}_${listType}"

  private fun hash(value: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
    return digest.joinToString("") { "%02x".format(it) }.take(40)
  }

  private fun detailJson(item: StoreBookDetail): JSONObject {
    val tags = JSONArray()
    item.tags.forEach { tags.put(it) }
    val json = JSONObject()
      .put("bookId", item.bookId)
      .put("title", item.title)
      .put("originalTitle", item.originalTitle)
      .put("author", item.author)
      .put("description", item.description)
      .put("tags", tags)
      .put("coverUrl", item.coverUrl)
      .put("finished", item.finished)
      .put("chapterCount", item.chapterCount)
      .put("wordCount", item.wordCount)
      .put("category", item.category)
      .put("readCountText", item.readCountText)
    val score = item.score
    if (score != null) json.put("score", score) else json.put("score", JSONObject.NULL)
    return json
  }

  private fun parseDetail(obj: JSONObject): StoreBookDetail {
    val tags = ArrayList<String>()
    obj.optJSONArray("tags")?.let { array ->
      for (i in 0 until array.length()) {
        val value = array.optString(i).trim()
        if (value.isNotEmpty()) tags.add(value)
      }
    }
    val score = if (obj.has("score") && !obj.isNull("score")) {
      obj.optDouble("score").takeIf { !it.isNaN() }
    } else {
      null
    }
    return StoreBookDetail(
      bookId = obj.optString("bookId"),
      title = obj.optString("title"),
      originalTitle = obj.optString("originalTitle"),
      author = obj.optString("author"),
      description = obj.optString("description"),
      tags = tags,
      coverUrl = obj.optString("coverUrl"),
      finished = obj.optBoolean("finished"),
      chapterCount = obj.optInt("chapterCount"),
      wordCount = obj.optInt("wordCount"),
      category = obj.optString("category"),
      readCountText = obj.optString("readCountText"),
      score = score
    )
  }
}
