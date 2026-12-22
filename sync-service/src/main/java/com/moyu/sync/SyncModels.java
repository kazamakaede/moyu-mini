package com.moyu.sync;

import java.util.List;

public final class SyncModels {
  private SyncModels() {}

  public record ProgressRecord(
      String bookId,
      String title,
      int chapter,
      String chapterTitle,
      double ratio,
      int totalChapters,
      long updatedAt,
      String deviceId,
      String deviceName,
      long serverRevision) {}

  public record ProgressInput(
      String bookId,
      String title,
      Integer chapter,
      String chapterTitle,
      Double ratio,
      Integer totalChapters,
      Long updatedAt,
      String deviceId,
      String deviceName) {}

  public record PullResponse(long revision, List<ProgressRecord> records) {}

  public record PushResponse(boolean accepted, long revision, ProgressRecord record) {}
}
