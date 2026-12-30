package de.thm.sse_notes.api.features.auth.token;

public record IssuedTokens(String accessToken, String refreshToken, long refreshSeconds) {

  @Override
  public String toString() {
    return "IssuedTokens[redacted]";
  }
}
