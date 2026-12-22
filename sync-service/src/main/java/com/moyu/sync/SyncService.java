package com.moyu.sync;

import com.moyu.sync.SyncModels.ProgressInput;
import com.moyu.sync.SyncModels.ProgressRecord;
import com.moyu.sync.SyncModels.PullResponse;
import com.moyu.sync.SyncModels.PushResponse;
import jakarta.annotation.PostConstruct;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SyncService {
  private static final SecureRandom RANDOM = new SecureRandom();
  private static final String CODE_PREFIX = "ms1";

  private final JdbcTemplate jdbc;

  public SyncService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  @PostConstruct
  void initSchema() {
    jdbc.execute("PRAGMA journal_mode=WAL");
    jdbc.execute("PRAGMA busy_timeout=5000");
    jdbc.execute(
        """
        CREATE TABLE IF NOT EXISTS spaces (
          id TEXT PRIMARY KEY,
          key_hash TEXT NOT NULL,
          created_at INTEGER NOT NULL
        )
        """);
    jdbc.execute(
        """
        CREATE TABLE IF NOT EXISTS space_meta (
          space_id TEXT PRIMARY KEY,
          next_rev INTEGER NOT NULL
        )
        """);
    jdbc.execute(
        """
        CREATE TABLE IF NOT EXISTS progress (
          space_id TEXT NOT NULL,
          book_id TEXT NOT NULL,
          title TEXT NOT NULL,
          chapter INTEGER NOT NULL,
          chapter_title TEXT NOT NULL,
          ratio REAL NOT NULL,
          total_chapters INTEGER NOT NULL,
          updated_at INTEGER NOT NULL,
          device_id TEXT NOT NULL,
          device_name TEXT NOT NULL,
          server_rev INTEGER NOT NULL,
          PRIMARY KEY (space_id, book_id)
        )
        """);
  }

  @Transactional
  public String createSpace() {
    String spaceId = randomHex(8);
    String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(24));
    String syncCode = CODE_PREFIX + "." + spaceId + "." + secret;
    jdbc.update(
        "INSERT INTO spaces (id, key_hash, created_at) VALUES (?, ?, ?)",
        spaceId,
        sha256Hex(syncCode),
        System.currentTimeMillis());
    jdbc.update("INSERT INTO space_meta (space_id, next_rev) VALUES (?, 0)", spaceId);
    return syncCode;
  }

  public String authenticate(String authorization) {
    if (authorization == null || !authorization.startsWith("Bearer ")) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "missing sync code");
    }
    String code = authorization.substring("Bearer ".length()).trim();
    String[] parts = code.split("\\.", -1);
    if (parts.length != 3 || !CODE_PREFIX.equals(parts[0]) || parts[1].isBlank() || parts[2].isBlank()) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid sync code");
    }
    String spaceId = parts[1];
    String storedHash;
    try {
      storedHash = jdbc.queryForObject(
          "SELECT key_hash FROM spaces WHERE id = ?", String.class, spaceId);
    } catch (EmptyResultDataAccessException error) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid sync code");
    }
    byte[] actual = sha256Hex(code).getBytes(StandardCharsets.UTF_8);
    byte[] expected = storedHash.getBytes(StandardCharsets.UTF_8);
    if (!MessageDigest.isEqual(actual, expected)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "invalid sync code");
    }
    return spaceId;
  }

  public PullResponse pull(String spaceId, long since) {
    long revision = currentRevision(spaceId);
    long threshold = Math.max(0, since);
    List<ProgressRecord> records = jdbc.query(
        """
        SELECT book_id, title, chapter, chapter_title, ratio, total_chapters,
               updated_at, device_id, device_name, server_rev
        FROM progress
        WHERE space_id = ? AND server_rev > ?
        ORDER BY server_rev ASC
        """,
        (rs, rowNum) -> new ProgressRecord(
            rs.getString("book_id"),
            rs.getString("title"),
            rs.getInt("chapter"),
            rs.getString("chapter_title"),
            rs.getDouble("ratio"),
            rs.getInt("total_chapters"),
            rs.getLong("updated_at"),
            rs.getString("device_id"),
            rs.getString("device_name"),
            rs.getLong("server_rev")),
        spaceId,
        threshold);
    return new PullResponse(revision, records);
  }

  @Transactional
  public PushResponse push(String spaceId, String pathBookId, ProgressInput input) {
    if (input == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "missing body");
    }
    String bookId = cleanRequired(pathBookId, 256, "bookId");
    if (input.bookId() != null && !input.bookId().isBlank() && !bookId.equals(input.bookId().trim())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "bookId mismatch");
    }
    if (input.chapter() == null || input.chapter() < 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid chapter");
    }
    if (input.ratio() == null || !Double.isFinite(input.ratio())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid ratio");
    }
    if (input.totalChapters() == null || input.totalChapters() < 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid totalChapters");
    }
    if (input.updatedAt() == null || input.updatedAt() < 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid updatedAt");
    }
    String deviceId = cleanRequired(input.deviceId(), 128, "deviceId");
    ProgressInput cleaned = new ProgressInput(
        bookId,
        cleanOptional(input.title(), 300),
        input.chapter(),
        cleanOptional(input.chapterTitle(), 200),
        Math.min(1.0, Math.max(0.0, input.ratio())),
        input.totalChapters(),
        input.updatedAt(),
        deviceId,
        cleanOptional(input.deviceName(), 100));

    long currentRevision = currentRevision(spaceId);
    ProgressRecord existing = findProgress(spaceId, bookId);
    if (existing != null && !isNewer(cleaned, existing)) {
      return new PushResponse(false, currentRevision, existing);
    }

    long nextRevision = currentRevision + 1;
    jdbc.update(
        "UPDATE space_meta SET next_rev = ? WHERE space_id = ?",
        nextRevision,
        spaceId);
    jdbc.update(
        """
        INSERT INTO progress (
          space_id, book_id, title, chapter, chapter_title, ratio,
          total_chapters, updated_at, device_id, device_name, server_rev
        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(space_id, book_id) DO UPDATE SET
          title = excluded.title,
          chapter = excluded.chapter,
          chapter_title = excluded.chapter_title,
          ratio = excluded.ratio,
          total_chapters = excluded.total_chapters,
          updated_at = excluded.updated_at,
          device_id = excluded.device_id,
          device_name = excluded.device_name,
          server_rev = excluded.server_rev
        """,
        spaceId,
        bookId,
        cleaned.title(),
        cleaned.chapter(),
        cleaned.chapterTitle(),
        cleaned.ratio(),
        cleaned.totalChapters(),
        cleaned.updatedAt(),
        cleaned.deviceId(),
        cleaned.deviceName(),
        nextRevision);
    ProgressRecord saved = new ProgressRecord(
        bookId,
        cleaned.title(),
        cleaned.chapter(),
        cleaned.chapterTitle(),
        cleaned.ratio(),
        cleaned.totalChapters(),
        cleaned.updatedAt(),
        cleaned.deviceId(),
        cleaned.deviceName(),
        nextRevision);
    return new PushResponse(true, nextRevision, saved);
  }

  private long currentRevision(String spaceId) {
    Long revision = jdbc.queryForObject(
        "SELECT next_rev FROM space_meta WHERE space_id = ?", Long.class, spaceId);
    return revision == null ? 0 : revision;
  }

  private ProgressRecord findProgress(String spaceId, String bookId) {
    List<ProgressRecord> rows = jdbc.query(
        """
        SELECT book_id, title, chapter, chapter_title, ratio, total_chapters,
               updated_at, device_id, device_name, server_rev
        FROM progress
        WHERE space_id = ? AND book_id = ?
        """,
        (rs, rowNum) -> new ProgressRecord(
            rs.getString("book_id"),
            rs.getString("title"),
            rs.getInt("chapter"),
            rs.getString("chapter_title"),
            rs.getDouble("ratio"),
            rs.getInt("total_chapters"),
            rs.getLong("updated_at"),
            rs.getString("device_id"),
            rs.getString("device_name"),
            rs.getLong("server_rev")),
        spaceId,
        bookId);
    return rows.isEmpty() ? null : rows.get(0);
  }

  private static boolean isNewer(ProgressInput incoming, ProgressRecord existing) {
    if (incoming.updatedAt() != existing.updatedAt()) {
      return incoming.updatedAt() > existing.updatedAt();
    }
    return incoming.deviceId().compareTo(existing.deviceId()) > 0;
  }

  private static String cleanRequired(String value, int maxLength, String field) {
    if (value == null || value.isBlank()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "missing " + field);
    }
    String trimmed = value.trim();
    if (trimmed.length() > maxLength) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " too long");
    }
    return trimmed;
  }

  private static String cleanOptional(String value, int maxLength) {
    if (value == null) return "";
    String trimmed = value.trim();
    return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
  }

  private static byte[] randomBytes(int length) {
    byte[] bytes = new byte[length];
    RANDOM.nextBytes(bytes);
    return bytes;
  }

  private static String randomHex(int length) {
    return HexFormat.of().formatHex(randomBytes(length));
  }

  private static String sha256Hex(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException error) {
      throw new IllegalStateException(error);
    }
  }
}
