package com.moyu.sync;

import com.moyu.sync.SyncModels.ProgressInput;
import com.moyu.sync.SyncModels.PullResponse;
import com.moyu.sync.SyncModels.PushResponse;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
public class SyncController {
  private static final long RATE_WINDOW_MS = 10 * 60 * 1000L;
  private static final int RATE_LIMIT = 20;

  private final SyncService sync;
  private final Map<String, Deque<Long>> spaceCreations = new ConcurrentHashMap<>();

  public SyncController(SyncService sync) {
    this.sync = sync;
  }

  @PostMapping("/api/v1/spaces")
  public Map<String, String> createSpace(HttpServletRequest request) {
    checkRateLimit(clientKey(request));
    return Map.of("syncCode", sync.createSpace());
  }

  @GetMapping("/api/v1/progress")
  public PullResponse pull(
      @RequestHeader(value = "Authorization", required = false) String authorization,
      @RequestParam(value = "since", defaultValue = "0") long since) {
    String spaceId = sync.authenticate(authorization);
    return sync.pull(spaceId, since);
  }

  @PutMapping("/api/v1/progress/{bookId}")
  public PushResponse push(
      @RequestHeader(value = "Authorization", required = false) String authorization,
      @PathVariable("bookId") String bookId,
      @RequestBody(required = false) ProgressInput input) {
    String spaceId = sync.authenticate(authorization);
    return sync.push(spaceId, bookId, input);
  }

  @GetMapping("/health")
  public Map<String, String> health() {
    return Map.of("status", "ok");
  }

  private String clientKey(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      return forwarded.split(",")[0].trim();
    }
    return request.getRemoteAddr();
  }

  private void checkRateLimit(String key) {
    long now = System.currentTimeMillis();
    Deque<Long> attempts = spaceCreations.computeIfAbsent(key, ignored -> new ArrayDeque<>());
    synchronized (attempts) {
      while (!attempts.isEmpty() && now - attempts.peekFirst() > RATE_WINDOW_MS) {
        attempts.removeFirst();
      }
      if (attempts.size() >= RATE_LIMIT) {
        throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "too many requests");
      }
      attempts.addLast(now);
    }
  }
}
