package de.thm.sse_notes.api.features.auth.repository;

import de.thm.sse_notes.api.features.auth.model.RefreshToken;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class RefreshTokenRepository {

  private static final String SELECT =
      "SELECT id, user_id, family_id, security_version, used_at, revoked_at,"
          + " TIMESTAMPDIFF(SECOND, CURRENT_TIMESTAMP(6), expires_at) AS seconds_remaining"
          + " FROM auth_refresh_tokens WHERE token_hash = ? AND expires_at > CURRENT_TIMESTAMP(6)";
  private static final RowMapper<RefreshToken> MAPPER =
      (row, index) ->
          new RefreshToken(
              row.getLong("id"),
              row.getLong("user_id"),
              row.getString("family_id"),
              row.getLong("security_version"),
              row.getTimestamp("used_at") != null,
              row.getTimestamp("revoked_at") != null,
              row.getLong("seconds_remaining"));

  private final JdbcTemplate jdbc;

  public RefreshTokenRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<RefreshToken> find(String hash) {
    return jdbc.query(SELECT, MAPPER, hash).stream().findFirst();
  }

  public Optional<RefreshToken> lock(String hash) {
    return jdbc.query(SELECT + " FOR UPDATE", MAPPER, hash).stream().findFirst();
  }

  public void insert(long userId, String family, String hash, long version) {
    jdbc.update(
        "INSERT INTO auth_refresh_tokens"
            + " (user_id, family_id, token_hash, security_version, expires_at)"
            + " VALUES (?, ?, ?, ?, DATE_ADD(CURRENT_TIMESTAMP(6), INTERVAL 7 DAY))",
        userId,
        family,
        hash,
        version);
  }

  public void insertSuccessor(long previousId, String hash) {
    jdbc.update(
        "INSERT INTO auth_refresh_tokens"
            + " (user_id, family_id, token_hash, security_version, expires_at)"
            + " SELECT user_id, family_id, ?, security_version, expires_at"
            + " FROM auth_refresh_tokens WHERE id = ?",
        hash,
        previousId);
  }

  public void markUsed(long id) {
    jdbc.update("UPDATE auth_refresh_tokens SET used_at = CURRENT_TIMESTAMP(6) WHERE id = ?", id);
  }

  public void revokeFamily(String family) {
    jdbc.update(
        "UPDATE auth_refresh_tokens SET revoked_at = COALESCE(revoked_at, CURRENT_TIMESTAMP(6))"
            + " WHERE family_id = ?",
        family);
  }

  public void revokeAll(long userId) {
    jdbc.update(
        "UPDATE auth_refresh_tokens SET revoked_at = COALESCE(revoked_at, CURRENT_TIMESTAMP(6))"
            + " WHERE user_id = ?",
        userId);
  }

  public void deleteExpired() {
    jdbc.update("DELETE FROM auth_refresh_tokens WHERE expires_at <= CURRENT_TIMESTAMP(6)");
  }
}
