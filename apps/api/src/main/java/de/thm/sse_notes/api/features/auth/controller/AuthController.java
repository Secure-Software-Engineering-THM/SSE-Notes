package de.thm.sse_notes.api.features.auth.controller;

import de.thm.sse_notes.api.features.auth.model.Account;
import de.thm.sse_notes.api.features.auth.model.AccountPrincipal;
import de.thm.sse_notes.api.features.auth.repository.AccountRepository;
import de.thm.sse_notes.api.features.auth.service.AuthFailure;
import de.thm.sse_notes.api.features.auth.service.AuthRateLimiter;
import de.thm.sse_notes.api.features.auth.service.AuthenticationService;
import de.thm.sse_notes.api.features.auth.service.EmailAddress;
import de.thm.sse_notes.api.features.auth.token.AccessTokenService;
import de.thm.sse_notes.api.features.auth.token.IssuedTokens;
import de.thm.sse_notes.api.features.auth.token.RefreshCookie;
import de.thm.sse_notes.api.features.auth.token.RefreshTokenService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

  private final AuthenticationService authentication;
  private final AuthenticationManager authenticationManager;
  private final AuthRateLimiter limiter;
  private final RefreshTokenService refreshTokens;
  private final RefreshCookie cookie;
  private final AccountRepository accounts;
  private final CsrfTokenRepository csrfTokens;

  public AuthController(
      AuthenticationService authentication,
      AuthenticationManager authenticationManager,
      AuthRateLimiter limiter,
      RefreshTokenService refreshTokens,
      RefreshCookie cookie,
      AccountRepository accounts,
      CsrfTokenRepository csrfTokens) {
    this.authentication = authentication;
    this.authenticationManager = authenticationManager;
    this.limiter = limiter;
    this.refreshTokens = refreshTokens;
    this.cookie = cookie;
    this.accounts = accounts;
    this.csrfTokens = csrfTokens;
  }

  @GetMapping("/csrf")
  public ResponseEntity<CsrfResponse> csrf(CsrfToken token) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new CsrfResponse(token.getHeaderName(), token.getToken()));
  }

  @GetMapping("/me")
  public CurrentUser me(@AuthenticationPrincipal Jwt jwt) {
    final long id = Long.parseLong(jwt.getSubject());
    final Account account =
        accounts
            .findById(id)
            .filter(value -> "ACTIVE".equals(value.status()))
            .orElseThrow(() -> new AuthFailure(HttpStatus.UNAUTHORIZED, "invalid_account"));
    return new CurrentUser(account.id(), account.email());
  }

  @PostMapping(value = "/login", consumes = MediaType.APPLICATION_JSON_VALUE)
  public ResponseEntity<TokenResponse> login(
      @RequestBody LoginRequest credentials,
      HttpServletRequest request,
      HttpServletResponse response) {
    // Reject query parameters even when a valid JSON body is supplied.
    if (request.getQueryString() != null) {
      throw new AuthFailure(HttpStatus.BAD_REQUEST, "query_parameters_not_allowed");
    }
    final String email = credentials.email();
    final String password = credentials.password();
    final String normalized = EmailAddress.normalize(email);
    if (normalized.length() > 254 || password == null || password.length() > 256) {
      throw invalidCredentials();
    }
    limit("login", normalized, 10, 300, 60);
    final Authentication result;
    try {
      result =
          authenticationManager.authenticate(
              UsernamePasswordAuthenticationToken.unauthenticated(normalized, password));
    } catch (AuthenticationException exception) {
      throw invalidCredentials();
    }
    if (!(result.getPrincipal() instanceof AccountPrincipal principal)) {
      throw invalidCredentials();
    }
    final IssuedTokens tokens = refreshTokens.start(principal);
    csrfTokens.saveToken(null, request, response);
    response.addHeader(
        HttpHeaders.SET_COOKIE, cookie.create(tokens.refreshToken(), tokens.refreshSeconds()));
    return tokenResponse(tokens);
  }

  @PostMapping("/refresh")
  public ResponseEntity<TokenResponse> refresh(
      @CookieValue(name = RefreshCookie.NAME, required = false) String token) {
    limit("refresh", token == null ? "missing" : token, 60, 3000, 60);
    final var result = refreshTokens.rotate(token);
    if (result.isEmpty()) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
          .header(HttpHeaders.SET_COOKIE, cookie.clear())
          .cacheControl(CacheControl.noStore())
          .build();
    }
    return withTokens(result.get());
  }

  @PostMapping("/logout")
  public ResponseEntity<Void> logout(
      @CookieValue(name = RefreshCookie.NAME, required = false) String token,
      HttpServletRequest request,
      HttpServletResponse response) {
    refreshTokens.revoke(token);
    csrfTokens.saveToken(null, request, response);
    response.addHeader(HttpHeaders.SET_COOKIE, cookie.clear());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/register")
  public ResponseEntity<Void> register(@Valid @RequestBody EmailRequest request) {
    limit("register", EmailAddress.normalize(request.email()), 5, 300, 900);
    authentication.requestRegistration(request.email());
    return ResponseEntity.accepted().build();
  }

  @PostMapping("/register/confirm")
  public ResponseEntity<Void> confirm(@Valid @RequestBody TokenPasswordRequest request) {
    limit("confirm", request.token(), 10, 300, 900);
    authentication.confirmRegistration(request.token(), request.password());
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/password/forgot")
  public ResponseEntity<Void> forgot(@Valid @RequestBody EmailRequest request) {
    limit("forgot", EmailAddress.normalize(request.email()), 5, 300, 900);
    authentication.requestPasswordReset(request.email());
    return ResponseEntity.accepted().build();
  }

  @PostMapping("/password/reset")
  public ResponseEntity<Void> reset(@Valid @RequestBody TokenPasswordRequest request) {
    limit("reset", request.token(), 10, 300, 900);
    authentication.resetPassword(request.token(), request.password());
    return ResponseEntity.noContent().build();
  }

  private ResponseEntity<TokenResponse> withTokens(IssuedTokens tokens) {
    return ResponseEntity.ok()
        .header(
            HttpHeaders.SET_COOKIE, cookie.create(tokens.refreshToken(), tokens.refreshSeconds()))
        .cacheControl(CacheControl.noStore())
        .body(tokenBody(tokens));
  }

  private ResponseEntity<TokenResponse> tokenResponse(IssuedTokens tokens) {
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(tokenBody(tokens));
  }

  private TokenResponse tokenBody(IssuedTokens tokens) {
    return new TokenResponse(
        tokens.accessToken(), "Bearer", AccessTokenService.LIFETIME.toSeconds());
  }

  private AuthFailure invalidCredentials() {
    return new AuthFailure(HttpStatus.UNAUTHORIZED, "invalid_credentials");
  }

  private void limit(String action, String identifier, int perIdentifier, int global, int seconds) {
    if (!limiter.allow(action, identifier, perIdentifier, global, seconds)) {
      throw new AuthFailure(HttpStatus.TOO_MANY_REQUESTS, "rate_limited");
    }
  }

  public record CsrfResponse(String headerName, String token) {

    @Override
    public String toString() {
      return "CsrfResponse[redacted]";
    }
  }

  public record LoginRequest(String email, String password) {

    @Override
    public String toString() {
      return "LoginRequest[redacted]";
    }
  }

  public record CurrentUser(long id, String email) {}

  public record TokenResponse(String accessToken, String tokenType, long expiresIn) {

    @Override
    public String toString() {
      return "TokenResponse[redacted]";
    }
  }

  public record EmailRequest(
      @NotBlank @Email @Size(max = 254) @Pattern(regexp = "[^\\r\\n]+") String email) {}

  public record TokenPasswordRequest(
      @NotBlank @Size(max = 43) String token, @NotNull @Size(max = 256) String password) {

    @Override
    public String toString() {
      return "TokenPasswordRequest[redacted]";
    }
  }
}
