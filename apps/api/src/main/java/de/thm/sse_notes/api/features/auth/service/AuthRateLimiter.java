package de.thm.sse_notes.api.features.auth.service;

import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthRateLimiter {

  private final JdbcTemplate jdbc;
  private final TokenSupport tokens;

  public AuthRateLimiter(JdbcTemplate jdbc, TokenSupport tokens) {
    this.jdbc = jdbc;
    this.tokens = tokens;
  }

  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public boolean allow(
      String action, String identifier, int perIdentifier, int global, int seconds) {
    final long now = Instant.now().getEpochSecond();
    final long window = now - now % seconds;
    if (!increment(action + ":global", window, global)) {
      return false;
    }
    return increment(action + ":identifier:" + identifier, window, perIdentifier);
  }

  private boolean increment(String key, long window, int limit) {
    final String hash = tokens.hash(key);
    jdbc.update(
        "INSERT INTO auth_rate_limits (bucket_key, window_start, attempts) VALUES (?, ?, 1)"
            + " ON DUPLICATE KEY UPDATE attempts = LEAST(attempts + 1, 1000000)",
        hash,
        window);
    final Integer attempts =
        jdbc.queryForObject(
            "SELECT attempts FROM auth_rate_limits WHERE bucket_key = ? AND window_start = ?",
            Integer.class,
            hash,
            window);
    return attempts != null && attempts <= limit;
  }

  @Scheduled(fixedDelay = 3600000)
  public void cleanUp() {
    jdbc.update(
        "DELETE FROM auth_rate_limits WHERE window_start < ?",
        Instant.now().minusSeconds(7200).getEpochSecond());
  }
}
