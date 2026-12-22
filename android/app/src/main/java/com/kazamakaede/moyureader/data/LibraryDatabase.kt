package com.kazamakaede.moyureader.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class LibraryDatabase(context: Context) :
  SQLiteOpenHelper(context.applicationContext, "library.db", null, 2) {

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE books (
        book_id TEXT PRIMARY KEY,
        uri TEXT NOT NULL,
        title TEXT NOT NULL,
        author TEXT NOT NULL,
        format TEXT NOT NULL,
        total_chapters INTEGER NOT NULL,
        last_opened_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
    db.execSQL(
      """
      CREATE TABLE progress (
        book_id TEXT PRIMARY KEY,
        title TEXT NOT NULL,
        chapter INTEGER NOT NULL,
        chapter_title TEXT NOT NULL,
        ratio REAL NOT NULL,
        total_chapters INTEGER NOT NULL,
        updated_at INTEGER NOT NULL,
        device_id TEXT NOT NULL,
        device_name TEXT NOT NULL
      )
      """.trimIndent()
    )
    createStoreBooksTable(db)
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    if (oldVersion < 2) createStoreBooksTable(db)
  }

  private fun createStoreBooksTable(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE IF NOT EXISTS store_books (
        store_book_id TEXT PRIMARY KEY,
        local_book_id TEXT NOT NULL,
        title TEXT NOT NULL,
        author TEXT NOT NULL,
        finished INTEGER NOT NULL,
        remote_chapters INTEGER NOT NULL,
        latest_chapters INTEGER NOT NULL,
        local_chapters INTEGER NOT NULL,
        last_checked_at INTEGER NOT NULL,
        updated_at INTEGER NOT NULL
      )
      """.trimIndent()
    )
  }

  @Synchronized
  fun upsertBook(book: BookRecord) {
    writableDatabase.execSQL(
      """
      INSERT INTO books (book_id, uri, title, author, format, total_chapters, last_opened_at)
      VALUES (?, ?, ?, ?, ?, ?, ?)
      ON CONFLICT(book_id) DO UPDATE SET
        uri = excluded.uri,
        title = excluded.title,
        author = excluded.author,
        format = excluded.format,
        total_chapters = excluded.total_chapters,
        last_opened_at = MAX(books.last_opened_at, excluded.last_opened_at)
      """.trimIndent(),
      arrayOf(
        book.bookId,
        book.uri,
        book.title,
        book.author,
        book.format,
        book.totalChapters,
        book.lastOpenedAt
      )
    )
  }

  @Synchronized
  fun findBook(bookId: String): BookRecord? {
    readableDatabase.rawQuery(
      "SELECT book_id, uri, title, author, format, total_chapters, last_opened_at FROM books WHERE book_id = ?",
      arrayOf(bookId)
    ).use { cursor ->
      if (!cursor.moveToFirst()) return null
      return cursor.toBook()
    }
  }

  @Synchronized
  fun listBooks(): List<BookRecord> {
    val out = ArrayList<BookRecord>()
    readableDatabase.rawQuery(
      "SELECT book_id, uri, title, author, format, total_chapters, last_opened_at FROM books ORDER BY last_opened_at DESC, title COLLATE NOCASE ASC",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) out.add(cursor.toBook())
    }
    return out
  }

  @Synchronized
  fun touchBook(bookId: String, openedAt: Long) {
    writableDatabase.execSQL(
      "UPDATE books SET last_opened_at = ? WHERE book_id = ?",
      arrayOf(openedAt, bookId)
    )
  }

  @Synchronized
  fun getProgress(bookId: String): ReadingProgress? {
    readableDatabase.rawQuery(
      "SELECT book_id, title, chapter, chapter_title, ratio, total_chapters, updated_at, device_id, device_name FROM progress WHERE book_id = ?",
      arrayOf(bookId)
    ).use { cursor ->
      if (!cursor.moveToFirst()) return null
      return cursor.toProgress()
    }
  }

  @Synchronized
  fun saveProgress(record: ReadingProgress) {
    val values = ContentValues().apply {
      put("book_id", record.bookId)
      put("title", record.title)
      put("chapter", record.chapter)
      put("chapter_title", record.chapterTitle)
      put("ratio", record.ratio)
      put("total_chapters", record.totalChapters)
      put("updated_at", record.updatedAt)
      put("device_id", record.deviceId)
      put("device_name", record.deviceName)
    }
    writableDatabase.insertWithOnConflict("progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
  }

  @Synchronized
  fun applyRemoteProgress(record: ReadingProgress): Boolean {
    val local = getProgress(record.bookId)
    if (local != null && !isProgressNewer(record, local)) return false
    saveProgress(record)
    return true
  }

  @Synchronized
  fun allProgressIds(): List<String> {
    val out = ArrayList<String>()
    readableDatabase.rawQuery("SELECT book_id FROM progress", null).use { cursor ->
      while (cursor.moveToNext()) out.add(cursor.getString(0))
    }
    return out
  }

  @Synchronized
  fun upsertStoreLink(link: StoreBookLink) {
    writableDatabase.insertWithOnConflict(
      "store_books",
      null,
      storeLinkValues(link),
      SQLiteDatabase.CONFLICT_REPLACE
    )
  }

  @Synchronized
  fun findStoreLinkByStoreId(storeBookId: String): StoreBookLink? {
    readableDatabase.rawQuery(
      "SELECT store_book_id, local_book_id, title, author, finished, remote_chapters, latest_chapters, local_chapters, last_checked_at, updated_at FROM store_books WHERE store_book_id = ?",
      arrayOf(storeBookId)
    ).use { cursor ->
      if (!cursor.moveToFirst()) return null
      return cursor.toStoreLink()
    }
  }

  @Synchronized
  fun findStoreLinkByLocalId(localBookId: String): StoreBookLink? {
    readableDatabase.rawQuery(
      "SELECT store_book_id, local_book_id, title, author, finished, remote_chapters, latest_chapters, local_chapters, last_checked_at, updated_at FROM store_books WHERE local_book_id = ? LIMIT 1",
      arrayOf(localBookId)
    ).use { cursor ->
      if (!cursor.moveToFirst()) return null
      return cursor.toStoreLink()
    }
  }

  @Synchronized
  fun listStoreLinks(): List<StoreBookLink> {
    val out = ArrayList<StoreBookLink>()
    readableDatabase.rawQuery(
      "SELECT store_book_id, local_book_id, title, author, finished, remote_chapters, latest_chapters, local_chapters, last_checked_at, updated_at FROM store_books",
      null
    ).use { cursor ->
      while (cursor.moveToNext()) out.add(cursor.toStoreLink())
    }
    return out
  }

  @Synchronized
  fun replaceBookAndProgress(
    oldBookId: String,
    newBook: BookRecord,
    newProgress: ReadingProgress?,
    link: StoreBookLink
  ) {
    val db = writableDatabase
    db.beginTransaction()
    try {
      db.delete("progress", "book_id = ?", arrayOf(oldBookId))
      db.delete("books", "book_id = ?", arrayOf(oldBookId))
      upsertBook(newBook)
      if (newProgress != null) saveProgress(newProgress)
      upsertStoreLink(link)
      db.setTransactionSuccessful()
    } finally {
      db.endTransaction()
    }
  }

  private fun storeLinkValues(link: StoreBookLink): ContentValues = ContentValues().apply {
    put("store_book_id", link.storeBookId)
    put("local_book_id", link.localBookId)
    put("title", link.title)
    put("author", link.author)
    put("finished", if (link.finished) 1 else 0)
    put("remote_chapters", link.remoteChapters)
    put("latest_chapters", link.latestChapters)
    put("local_chapters", link.localChapters)
    put("last_checked_at", link.lastCheckedAt)
    put("updated_at", link.updatedAt)
  }

  private fun Cursor.toStoreLink(): StoreBookLink = StoreBookLink(
    storeBookId = getString(0),
    localBookId = getString(1),
    title = getString(2),
    author = getString(3),
    finished = getInt(4) != 0,
    remoteChapters = getInt(5),
    latestChapters = getInt(6),
    localChapters = getInt(7),
    lastCheckedAt = getLong(8),
    updatedAt = getLong(9)
  )

  private fun Cursor.toBook(): BookRecord = BookRecord(
    bookId = getString(0),
    uri = getString(1),
    title = getString(2),
    author = getString(3),
    format = getString(4),
    totalChapters = getInt(5),
    lastOpenedAt = getLong(6)
  )

  private fun Cursor.toProgress(): ReadingProgress = ReadingProgress(
    bookId = getString(0),
    title = getString(1),
    chapter = getInt(2),
    chapterTitle = getString(3),
    ratio = getDouble(4),
    totalChapters = getInt(5),
    updatedAt = getLong(6),
    deviceId = getString(7),
    deviceName = getString(8)
  )
}
