package de.thm.sse_notes.api.features.auth.service;

import de.thm.sse_notes.api.features.auth.model.Account;
import de.thm.sse_notes.api.features.auth.repository.AccountRepository;
import de.thm.sse_notes.api.features.auth.repository.RefreshTokenRepository;
import de.thm.sse_notes.api.features.auth.repository.TokenRepository;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthenticationService {

  private static final String VERIFICATION = "EMAIL_VERIFICATION";
  private static final String RESET = "PASSWORD_RESET";

  private final AccountRepository accounts;
  private final TokenRepository tokens;
  private final RefreshTokenRepository refreshTokens;
  private final TokenSupport tokenSupport;
  private final PasswordPolicy passwords;
  private final PasswordEncoder encoder;
  private final ApplicationEventPublisher events;

  public AuthenticationService(
      AccountRepository accounts,
      TokenRepository tokens,
      RefreshTokenRepository refreshTokens,
      TokenSupport tokenSupport,
      PasswordPolicy passwords,
      PasswordEncoder encoder,
      ApplicationEventPublisher events) {
    this.accounts = accounts;
    this.tokens = tokens;
    this.refreshTokens = refreshTokens;
    this.tokenSupport = tokenSupport;
    this.passwords = passwords;
    this.encoder = encoder;
    this.events = events;
  }

  @Transactional
  public void requestRegistration(String email) {
    final String normalized = EmailAddress.normalize(email);
    accounts.createPending(normalized);
    final Account account = accounts.lockByEmail(normalized).orElseThrow();
    if ("PENDING".equals(account.status())) {
      issue(account, VERIFICATION);
    }
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void requestPasswordReset(String email) {
    final Optional<Account> candidate = accounts.findByEmail(EmailAddress.normalize(email));
    candidate
        .flatMap(value -> accounts.lockById(value.id()))
        .filter(value -> "ACTIVE".equals(value.status()))
        .ifPresent(value -> issue(value, RESET));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void confirmRegistration(String token, String password) {
    final Account account = consumeCandidate(token, VERIFICATION, "PENDING");
    passwords.validate(password);
    accounts.activate(account.id(), encoder.encode(password));
    tokens.deleteForUser(account.id(), VERIFICATION);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void resetPassword(String token, String password) {
    final Account account = consumeCandidate(token, RESET, "ACTIVE");
    passwords.validate(password);
    accounts.changePassword(account.id(), encoder.encode(password));
    refreshTokens.revokeAll(account.id());
    tokens.deleteForUser(account.id(), RESET);
  }

  private Account consumeCandidate(String token, String purpose, String requiredStatus) {
    if (!tokenSupport.isValidToken(token)) {
      throw invalidToken();
    }
    final String hash = tokenSupport.hash(token);
    final long userId = tokens.findUserId(hash, purpose).orElseThrow(this::invalidToken);
    final Account account = accounts.lockById(userId).orElseThrow(this::invalidToken);
    if (!requiredStatus.equals(account.status()) || !tokens.lockValid(userId, hash, purpose)) {
      throw invalidToken();
    }
    return account;
  }

  private void issue(Account account, String purpose) {
    final String token = tokenSupport.generate();
    tokens.insert(account.id(), tokenSupport.hash(token), purpose);
    events.publishEvent(new AuthMail(account.email(), purpose, token));
  }

  private AuthFailure invalidToken() {
    return new AuthFailure(HttpStatus.BAD_REQUEST, "invalid_or_expired_token");
  }
}
