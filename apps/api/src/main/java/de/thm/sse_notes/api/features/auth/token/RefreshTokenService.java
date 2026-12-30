package de.thm.sse_notes.api.features.auth.token;

import de.thm.sse_notes.api.features.auth.model.Account;
import de.thm.sse_notes.api.features.auth.model.AccountPrincipal;
import de.thm.sse_notes.api.features.auth.model.RefreshToken;
import de.thm.sse_notes.api.features.auth.repository.AccountRepository;
import de.thm.sse_notes.api.features.auth.repository.RefreshTokenRepository;
import de.thm.sse_notes.api.features.auth.service.AuthFailure;
import de.thm.sse_notes.api.features.auth.service.TokenSupport;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

  private static final long FAMILY_LIFETIME_SECONDS = 7 * 24 * 60 * 60;

  private final AccountRepository accounts;
  private final RefreshTokenRepository tokens;
  private final TokenSupport random;
  private final AccessTokenService access;

  public RefreshTokenService(
      AccountRepository accounts,
      RefreshTokenRepository tokens,
      TokenSupport random,
      AccessTokenService access) {
    this.accounts = accounts;
    this.tokens = tokens;
    this.random = random;
    this.access = access;
  }

  @Transactional
  public IssuedTokens start(AccountPrincipal principal) {
    final Account account =
        accounts
            .lockById(principal.accountId())
            .filter(value ->
                "ACTIVE".equals(value.status())
                    && value.securityVersion() == principal.securityVersion())
            .orElseThrow(() -> new AuthFailure(HttpStatus.UNAUTHORIZED, "invalid_credentials"));
    final String token = random.generate();
    tokens.insert(
        account.id(), UUID.randomUUID().toString(), random.hash(token), account.securityVersion());
    return new IssuedTokens(access.issue(account.id()), token, FAMILY_LIFETIME_SECONDS);
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public Optional<IssuedTokens> rotate(String token) {
    if (!random.isValidToken(token)) {
      return Optional.empty();
    }
    final String hash = random.hash(token);
    final Optional<RefreshToken> candidate = tokens.find(hash);
    if (candidate.isEmpty()) {
      return Optional.empty();
    }
    final Optional<Account> account = accounts.lockById(candidate.get().userId());
    final Optional<RefreshToken> locked = tokens.lock(hash);
    if (account.isEmpty() || locked.isEmpty()) {
      return Optional.empty();
    }
    final Account user = account.get();
    final RefreshToken current = locked.get();
    if (current.used()
        || current.revoked()
        || current.secondsRemaining() <= 0
        || !"ACTIVE".equals(user.status())
        || user.securityVersion() != current.securityVersion()) {
      // Return normally so the family revocation commits.
      tokens.revokeFamily(current.familyId());
      return Optional.empty();
    }
    final String successor = random.generate();
    tokens.markUsed(current.id());
    tokens.insertSuccessor(current.id(), random.hash(successor));
    return Optional.of(
        new IssuedTokens(access.issue(user.id()), successor, current.secondsRemaining()));
  }

  @Transactional(isolation = Isolation.READ_COMMITTED)
  public void revoke(String token) {
    if (!random.isValidToken(token)) {
      return;
    }
    final String hash = random.hash(token);
    final Optional<RefreshToken> candidate = tokens.find(hash);
    if (candidate.isEmpty()) {
      return;
    }
    // Use the same lock order as rotation and password reset.
    accounts.lockById(candidate.get().userId());
    tokens.lock(hash).ifPresent(current -> tokens.revokeFamily(current.familyId()));
  }
}
