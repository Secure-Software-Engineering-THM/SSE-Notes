package de.thm.sse_notes.api.features.auth.repository;

import de.thm.sse_notes.api.features.auth.model.Account;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {

  private static final String COLUMNS = "id, email, password_hash, status, security_version";
  private static final RowMapper<Account> MAPPER =
      (row, index) ->
          new Account(
              row.getLong("id"),
              row.getString("email"),
              row.getString("password_hash"),
              row.getString("status"),
              row.getLong("security_version"));

  private final JdbcTemplate jdbc;

  public AccountRepository(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public Optional<Account> findByEmail(String email) {
    return jdbc.query("SELECT " + COLUMNS + " FROM users WHERE email = ?", MAPPER, email).stream()
        .findFirst();
  }

  public Optional<Account> findById(long id) {
    return jdbc.query("SELECT " + COLUMNS + " FROM users WHERE id = ?", MAPPER, id).stream()
        .findFirst();
  }

  public Optional<Account> lockByEmail(String email) {
    return jdbc
        .query("SELECT " + COLUMNS + " FROM users WHERE email = ? FOR UPDATE", MAPPER, email)
        .stream()
        .findFirst();
  }

  public Optional<Account> lockById(long id) {
    return jdbc
        .query("SELECT " + COLUMNS + " FROM users WHERE id = ? FOR UPDATE", MAPPER, id)
        .stream()
        .findFirst();
  }

  public void createPending(String email) {
    jdbc.update(
        "INSERT INTO users (email, status) VALUES (?, 'PENDING') ON DUPLICATE KEY UPDATE id = id",
        email);
  }

  public void activate(long id, String passwordHash) {
    jdbc.update(
        "UPDATE users SET password_hash = ?, status = 'ACTIVE',"
            + " email_verified_at = CURRENT_TIMESTAMP(6) WHERE id = ? AND status = 'PENDING'",
        passwordHash,
        id);
  }

  public void changePassword(long id, String passwordHash) {
    jdbc.update(
        "UPDATE users SET password_hash = ?, security_version = security_version + 1"
            + " WHERE id = ? AND status = 'ACTIVE'",
        passwordHash,
        id);
  }

  public boolean isCurrent(long id, long securityVersion) {
    final List<Integer> matches =
        jdbc.queryForList(
            "SELECT 1 FROM users WHERE id = ? AND security_version = ? AND status = 'ACTIVE'",
            Integer.class,
            id,
            securityVersion);
    return !matches.isEmpty();
  }
}
