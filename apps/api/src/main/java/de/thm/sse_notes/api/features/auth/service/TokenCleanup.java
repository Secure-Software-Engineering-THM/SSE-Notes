package de.thm.sse_notes.api.features.auth.service;

import de.thm.sse_notes.api.features.auth.repository.RefreshTokenRepository;
import de.thm.sse_notes.api.features.auth.repository.TokenRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TokenCleanup {

  private final TokenRepository tokens;
  private final RefreshTokenRepository refreshTokens;

  public TokenCleanup(TokenRepository tokens, RefreshTokenRepository refreshTokens) {
    this.tokens = tokens;
    this.refreshTokens = refreshTokens;
  }

  @Scheduled(fixedDelay = 3600000)
  public void deleteExpired() {
    tokens.deleteExpired();
    refreshTokens.deleteExpired();
  }
}
