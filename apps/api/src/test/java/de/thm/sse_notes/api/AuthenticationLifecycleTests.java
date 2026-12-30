package de.thm.sse_notes.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

import de.thm.sse_notes.api.core.security.JwtConfiguration;
import de.thm.sse_notes.api.features.auth.model.AccountPrincipal;
import de.thm.sse_notes.api.features.auth.repository.AccountRepository;
import de.thm.sse_notes.api.features.auth.token.IssuedTokens;
import de.thm.sse_notes.api.features.auth.token.RefreshTokenService;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AuthenticationLifecycleTests {

  @Value("${local.server.port}")
  private int port;

  @MockitoBean private JavaMailSender mailSender;

  @Autowired private JwtEncoder encoder;

  @Autowired private AccountRepository accounts;

  @Autowired private PasswordEncoder passwords;

  @Autowired private RefreshTokenService refreshTokens;

  @DynamicPropertySource
  static void databaseProperties(DynamicPropertyRegistry registry) {
    TestDatabase.register(registry);
    registry.add(
        "auth.jwt.secret",
        () ->
            Base64.getEncoder()
                .encodeToString(
                    "test-only-key-with-32-bytes-minimum".getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void registrationLoginRotationReplayAndReset() throws Exception {
    final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
    String csrf = fetchCsrf(client);
    assertEquals(
        403,
        post(client, "/api/auth/register", "{\"email\":\"test@example.com\"}", null).statusCode());
    assertEquals(
        202,
        post(client, "/api/auth/register", "{\"email\":\"test@example.com\"}", csrf).statusCode());
    final ArgumentCaptor<SimpleMailMessage> messages =
        ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mailSender, timeout(5000).times(1)).send(messages.capture());
    final String verification = mailToken(messages.getValue());
    final String password = "test-only purple mountain bicycle";
    assertEquals(
        204,
        post(client, "/api/auth/register/confirm", tokenPassword(verification, password), csrf)
            .statusCode());
    assertEquals(
        400,
        post(client, "/api/auth/register/confirm", tokenPassword(verification, password), csrf)
            .statusCode());
    assertEquals(401, get(client, "/api/auth/me", null).statusCode());
    final HttpRequest queryLogin =
        HttpRequest.newBuilder(uri("/api/auth/login?password=example"))
            .header("Content-Type", "application/json")
            .header("X-XSRF-TOKEN", csrf)
            .POST(HttpRequest.BodyPublishers.ofString(loginBody(password)))
            .build();
    assertEquals(400, sendWithCookieDiagnostics(client, queryLogin).statusCode());
    final HttpRequest formLogin =
        HttpRequest.newBuilder(uri("/api/auth/login"))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .header("X-XSRF-TOKEN", csrf)
            .POST(HttpRequest.BodyPublishers.ofString("email=test%40example.com&password=example"))
            .build();
    assertEquals(415, sendWithCookieDiagnostics(client, formLogin).statusCode());
    final HttpResponse<String> login = login(client, csrf, password);
    assertEquals(200, login.statusCode());
    final String access = field(login.body(), "accessToken");
    assertFalse(
        cookies.getCookieStore().getCookies().stream()
            .anyMatch(cookie -> "XSRF-TOKEN".equals(cookie.getName())));
    assertEquals(200, get(client, "/api/auth/me", access).statusCode());
    assertEquals(401, get(client, "/api/auth/me", "not-a-jwt").statusCode());
    final int signatureStart = access.lastIndexOf('.') + 1;
    final char replacement = access.charAt(signatureStart) == 'A' ? 'B' : 'A';
    final String tampered =
        access.substring(0, signatureStart) + replacement + access.substring(signatureStart + 1);
    assertEquals(401, get(client, "/api/auth/me", tampered).statusCode());
    assertEquals(401, get(client, "/api/auth/me", invalidToken("other", false)).statusCode());
    for (final String variant :
        List.of(
            "issuer",
            "expiration",
            "issued-at",
            "future-issued-at",
            "long-lifetime",
            "subject",
            "purpose",
            "audience")) {
      assertEquals(401, get(client, "/api/auth/me", invalidClaims(variant)).statusCode(), variant);
    }
    assertEquals(403, get(client, "/api/auth/me", invalidClaims("scope")).statusCode());
    assertEquals(
        401,
        get(client, "/api/auth/me", invalidToken(JwtConfiguration.AUDIENCE, true)).statusCode());
    assertFalse(
        cookies.getCookieStore().getCookies().stream()
            .anyMatch(cookie ->
                "SESSION".equals(cookie.getName()) || "JSESSIONID".equals(cookie.getName())));

    final String oldRefresh = cookie(cookies, "SSE_REFRESH");
    // Bearer authentication can clear the previous CSRF cookie.
    csrf = fetchCsrf(client);
    final String csrfCookie = cookie(cookies, "XSRF-TOKEN");
    assertEquals(403, post(client, "/api/auth/refresh", "", null).statusCode());
    assertEquals(403, post(client, "/api/auth/refresh", "", "invalid-csrf").statusCode());
    assertEquals(403, postWithBearer(client, "/api/auth/refresh", access).statusCode());
    assertEquals(403, postWithBearer(client, "/api/auth/logout", access).statusCode());
    assertEquals(200, post(client, "/api/auth/refresh", "", csrf).statusCode());
    final HttpClient replayClient = HttpClient.newHttpClient();
    final HttpRequest replay =
        HttpRequest.newBuilder(uri("/api/auth/refresh"))
            .header("Cookie", "XSRF-TOKEN=" + csrfCookie + "; SSE_REFRESH=" + oldRefresh)
            .header("X-XSRF-TOKEN", csrf)
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
    assertEquals(401, sendWithCookieDiagnostics(replayClient, replay).statusCode());
    csrf = fetchCsrf(client);
    assertEquals(401, post(client, "/api/auth/refresh", "", csrf).statusCode());

    assertEquals(200, login(client, csrf, password).statusCode());
    csrf = fetchCsrf(client);
    assertEquals(
        202,
        post(client, "/api/auth/password/forgot", "{\"email\":\"test@example.com\"}", csrf)
            .statusCode());
    verify(mailSender, timeout(5000).times(2)).send(messages.capture());
    final String reset = mailToken(messages.getAllValues().getLast());
    assertEquals(
        204,
        post(
                client,
                "/api/auth/password/reset",
                tokenPassword(reset, "another long password"),
                csrf)
            .statusCode());
    assertEquals(401, post(client, "/api/auth/refresh", "", csrf).statusCode());
    assertEquals(
        400,
        post(
                client,
                "/api/auth/password/reset",
                tokenPassword(reset, "another long password"),
                csrf)
            .statusCode());
    assertEquals(401, login(client, csrf, password).statusCode());
    assertEquals(200, login(client, csrf, "another long password").statusCode());
    csrf = fetchCsrf(client);
    assertEquals(204, post(client, "/api/auth/logout", "", csrf).statusCode());
    assertFalse(
        cookies.getCookieStore().getCookies().stream()
            .anyMatch(cookie ->
                "XSRF-TOKEN".equals(cookie.getName()) || "SSE_REFRESH".equals(cookie.getName())));
    csrf = fetchCsrf(client);
    assertEquals(401, post(client, "/api/auth/refresh", "", csrf).statusCode());
    // An already issued access JWT remains valid until its short expiry.
    assertEquals(200, get(client, "/api/auth/me", access).statusCode());
  }

  @Test
  void concurrentRefreshRevokesTheFamilyOnReplay() throws Exception {
    final String email = UUID.randomUUID() + "@example.com";
    accounts.createPending(email);
    final long id = accounts.findByEmail(email).orElseThrow().id();
    accounts.activate(id, passwords.encode("parallel refresh test password"));
    final AccountPrincipal principal = new AccountPrincipal(accounts.findById(id).orElseThrow());
    final IssuedTokens initial = refreshTokens.start(principal);
    final CountDownLatch start = new CountDownLatch(1);
    final ExecutorService executor = Executors.newFixedThreadPool(2);
    try {
      final Future<Optional<IssuedTokens>> first =
          executor.submit(() -> {
            start.await();
            return refreshTokens.rotate(initial.refreshToken());
          });
      final Future<Optional<IssuedTokens>> second =
          executor.submit(() -> {
            start.await();
            return refreshTokens.rotate(initial.refreshToken());
          });
      start.countDown();
      final Optional<IssuedTokens> a = first.get(20, TimeUnit.SECONDS);
      final Optional<IssuedTokens> b = second.get(20, TimeUnit.SECONDS);
      assertTrue(a.isPresent() != b.isPresent());
      final IssuedTokens winner = a.orElseGet(b::orElseThrow);
      assertTrue(refreshTokens.rotate(winner.refreshToken()).isEmpty());
    } finally {
      executor.shutdownNow();
    }
  }

  @Test
  void allAuthPostsRequireCsrfEvenWithBearerHeader() throws Exception {
    final HttpClient client = HttpClient.newHttpClient();
    for (final String path :
        List.of(
            "/api/auth/register",
            "/api/auth/register/confirm",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/auth/password/forgot",
            "/api/auth/password/reset")) {
      assertEquals(403, postWithBearer(client, path, "invalid").statusCode(), path);
    }
  }

  private String invalidClaims(String variant) {
    final Instant now = Instant.now();
    final JwtClaimsSet.Builder claims =
        JwtClaimsSet.builder()
            .issuer("issuer".equals(variant) ? "https://other.invalid" : JwtConfiguration.ISSUER)
            .subject("subject".equals(variant) ? "invalid" : "1")
            .claim("scope", "scope".equals(variant) ? "other" : "notes");
    if (!"audience".equals(variant)) {
      claims.audience(List.of(JwtConfiguration.AUDIENCE));
    }
    if (!"issued-at".equals(variant)) {
      claims.issuedAt("future-issued-at".equals(variant) ? now.plusSeconds(120) : now);
    }
    if (!"expiration".equals(variant)) {
      claims.expiresAt(now.plusSeconds("long-lifetime".equals(variant) ? 3600 : 300));
    }
    if (!"purpose".equals(variant)) {
      claims.claim("token_use", "access");
    }
    return encoder
        .encode(
            JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims.build()))
        .getTokenValue();
  }

  private String invalidToken(String audience, boolean expired) {
    final Instant now = Instant.now();
    final JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(JwtConfiguration.ISSUER)
            .audience(List.of(audience))
            .subject("1")
            .issuedAt(expired ? now.minusSeconds(120) : now)
            .expiresAt(expired ? now.minusSeconds(60) : now.plusSeconds(300))
            .claim("token_use", "access")
            .claim("scope", "notes")
            .build();
    return encoder
        .encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
        .getTokenValue();
  }

  private String fetchCsrf(HttpClient client) throws Exception {
    final HttpResponse<String> response = get(client, "/api/auth/csrf", null);
    assertEquals(200, response.statusCode());
    return field(response.body(), "token");
  }

  private URI uri(String path) {
    return URI.create("http://localhost:" + port + path);
  }

  private HttpResponse<String> get(HttpClient client, String path, String access) throws Exception {
    final HttpRequest.Builder request = HttpRequest.newBuilder(uri(path)).GET();
    if (access != null) {
      request.header("Authorization", "Bearer " + access);
    }
    return sendWithCookieDiagnostics(client, request.build());
  }

  private HttpResponse<String> postWithBearer(HttpClient client, String path, String access)
      throws Exception {
    final HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("Authorization", "Bearer " + access)
            .POST(HttpRequest.BodyPublishers.noBody())
            .build();
    return sendWithCookieDiagnostics(client, request);
  }

  private HttpResponse<String> post(HttpClient client, String path, String body, String csrf)
      throws Exception {
    final HttpRequest.Builder request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body));
    if (csrf != null) {
      request.header("X-XSRF-TOKEN", csrf);
    }
    return sendWithCookieDiagnostics(client, request.build());
  }

  private HttpResponse<String> login(HttpClient client, String csrf, String password)
      throws Exception {
    final HttpRequest request =
        HttpRequest.newBuilder(uri("/api/auth/login"))
            .header("Content-Type", "application/json")
            .header("X-XSRF-TOKEN", csrf)
            .POST(HttpRequest.BodyPublishers.ofString(loginBody(password)))
            .build();
    return sendWithCookieDiagnostics(client, request);
  }

  private String loginBody(String password) {
    // Test passwords are fixed literals without JSON metacharacters.
    return "{\"email\":\"test@example.com\",\"password\":\"" + password + "\"}";
  }

  private String field(String json, String name) {
    final Matcher matcher = Pattern.compile("\"" + name + "\"\\s*:\\s*\"([^\"]+)\"").matcher(json);
    assertTrue(matcher.find(), "Missing field " + name);
    return matcher.group(1);
  }

  private HttpResponse<String> sendWithCookieDiagnostics(HttpClient client, HttpRequest request)
      throws Exception {
    final HttpResponse<String> response =
        client.send(request, HttpResponse.BodyHandlers.ofString());
    final List<String> stored =
        client.cookieHandler().orElse(null) instanceof CookieManager cookies
            ? cookieNames(cookies)
            : List.of();
    final List<String> issued =
        response.headers().allValues("Set-Cookie").stream().map(this::describeCookie).toList();
    System.out.printf(
        "AUTH-TEST %s %s -> %d; Set-Cookie=%s; stored=%s%n",
        request.method(), request.uri().getPath(), response.statusCode(), issued, stored);
    return response;
  }

  private List<String> cookieNames(CookieManager cookies) {
    return cookies.getCookieStore().getCookies().stream()
        .map(cookie -> safeCookieName(cookie.getName()))
        .sorted()
        .toList();
  }

  private String safeCookieName(String name) {
    return name.matches("[A-Za-z0-9_-]{1,80}") ? name : "<other>";
  }

  private String describeCookie(String header) {
    final String[] parts = header.split(";");
    final int separator = parts[0].indexOf('=');
    final String name =
        separator > 0 ? safeCookieName(parts[0].substring(0, separator).strip()) : "<invalid>";
    final List<String> attributes = new ArrayList<>();
    for (final String part : parts) {
      final String attribute = part.strip().toLowerCase(Locale.ROOT);
      if (attribute.equals("httponly")
          || attribute.equals("secure")
          || attribute.matches("samesite=(lax|strict|none)")
          || attribute.matches("max-age=-?[0-9]{1,12}")
          || attribute.equals("path=/")
          || attribute.equals("path=/api/auth")) {
        attributes.add(attribute);
      } else if (attribute.startsWith("expires=")) {
        attributes.add("expires");
      }
    }
    return name + " " + attributes;
  }

  private String cookie(CookieManager cookies, String name) {
    return cookies.getCookieStore().getCookies().stream()
        .filter(cookie -> name.equals(cookie.getName()))
        .findFirst()
        .orElseThrow(() ->
            new AssertionError(
                "Missing cookie: " + name + "; stored names: " + cookieNames(cookies)))
        .getValue();
  }

  private String mailToken(SimpleMailMessage message) {
    final String text = message.getText();
    assertNotNull(text);
    final int start = text.indexOf("#token=");
    assertTrue(start >= 0);
    return text.substring(start + "#token=".length()).strip();
  }

  private String tokenPassword(String token, String password) {
    return "{\"token\":\"" + token + "\",\"password\":\"" + password + "\"}";
  }
}
