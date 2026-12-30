package de.thm.sse_notes.api.features.auth.token;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshCookie {

  public static final String NAME = "SSE_REFRESH";

  private final boolean secure;

  public RefreshCookie(@Value("${auth.cookie.secure}") boolean secure) {
    this.secure = secure;
  }

  public String create(String token, long seconds) {
    return ResponseCookie.from(NAME, token)
        .httpOnly(true)
        .secure(secure)
        .sameSite("Lax")
        .path("/api/auth")
        .maxAge(Duration.ofSeconds(seconds))
        .build()
        .toString();
  }

  public String clear() {
    return create("", 0);
  }
}
