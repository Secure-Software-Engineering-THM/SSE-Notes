package de.thm.sse_notes.api.features.auth.repository;

import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class TokenRepository {

  private final JdbcTemplate jdbc;

  public TokenRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public void insert(long userId, String hash, String purpose) {
    jdbc.update(
        "INSERT INTO auth_tokens (user_id, token_hash, purpose, expires_at)"
            + " VALUES (?, ?, ?, DATE_ADD(CURRENT_TIMESTAMP(6), INTERVAL 30 MINUTE))",
        userId,
        hash,
        purpose);
  }

  public Optional<Long> findUserId(String hash, String purpose) {
    return jdbc
        .queryForList(
            "SELECT user_id FROM auth_tokens WHERE token_hash = ? AND purpose = ?"
                + " AND expires_at > CURRENT_TIMESTAMP(6)",
            Long.class,
            hash,
            purpose)
        .stream()
        .findFirst();
  }

  public boolean lockValid(long userId, String hash, String purpose) {
    return !jdbc.queryForList(
            "SELECT id FROM auth_tokens WHERE user_id = ? AND token_hash = ? AND purpose = ?"
                + " AND expires_at > CURRENT_TIMESTAMP(6) FOR UPDATE",
            Long.class,
            userId,
            hash,
            purpose)
        .isEmpty();
  }

  public void deleteForUser(long userId, String purpose) {
    jdbc.update("DELETE FROM auth_tokens WHERE user_id = ? AND purpose = ?", userId, purpose);
  }

  public void deleteExpired() {
    jdbc.update("DELETE FROM auth_tokens WHERE expires_at <= CURRENT_TIMESTAMP(6)");
  }
}
