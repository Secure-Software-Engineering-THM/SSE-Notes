package de.thm.sse_notes.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "TEST_MAILPIT_URL", matches = ".+")
class AuthMailDeliveryTests {

  @Value("${local.server.port}")
  private int port;

  @DynamicPropertySource
  static void properties(DynamicPropertyRegistry registry) {
    TestDatabase.register(registry);
    registry.add(
        "auth.jwt.secret",
        () ->
            Base64.getEncoder()
                .encodeToString(
                    "test-only-key-with-32-bytes-minimum".getBytes(StandardCharsets.UTF_8)));
    registry.add("spring.mail.host", () -> System.getenv("TEST_SMTP_HOST"));
    registry.add("spring.mail.port", () -> System.getenv("TEST_SMTP_PORT"));
  }

  @Test
  void registrationAndResetMailReachMailpit() throws Exception {
    final CookieManager cookies = new CookieManager(null, CookiePolicy.ACCEPT_ALL);
    final HttpClient client = HttpClient.newBuilder().cookieHandler(cookies).build();
    final String email = UUID.randomUUID() + "@example.com";
    final String csrf =
        match(get(client, "/api/auth/csrf").body(), "\"token\"\\s*:\\s*\"([^\"]+)\"");
    final HttpClient mailClient = HttpClient.newHttpClient();
    awaitMailpit(mailClient);
    assertEquals(202, post(client, "/api/auth/register", "{\"email\":\"" + email + "\"}", csrf));
    final String verification = awaitToken(mailClient, email, "/auth/confirm#token=");
    assertEquals(
        204,
        post(
            client,
            "/api/auth/register/confirm",
            "{\"token\":\""
                + verification
                + "\",\"password\":\"a unique violet mountain password\"}",
            csrf));
    assertEquals(
        202, post(client, "/api/auth/password/forgot", "{\"email\":\"" + email + "\"}", csrf));
    final String reset = awaitToken(mailClient, email, "/auth/reset#token=");
    assertEquals(
        204,
        post(
            client,
            "/api/auth/password/reset",
            "{\"token\":\"" + reset + "\",\"password\":\"a second unique mountain password\"}",
            csrf));
  }

  private void awaitMailpit(HttpClient client) throws Exception {
    final long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
    while (System.nanoTime() < deadline) {
      try {
        final HttpRequest request =
            HttpRequest.newBuilder(URI.create(System.getenv("TEST_MAILPIT_URL")))
                .timeout(Duration.ofSeconds(2))
                .GET()
                .build();
        if (client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) {
          return;
        }
      } catch (java.io.IOException exception) {
        // The container may still be starting.
      }
      Thread.sleep(250);
    }
    throw new AssertionError("Mailpit did not become ready");
  }

  private String awaitToken(HttpClient client, String email, String path) throws Exception {
    final String query = URLEncoder.encode("to:" + email, StandardCharsets.UTF_8);
    final URI uri =
        URI.create(System.getenv("TEST_MAILPIT_URL") + "/view/latest.txt?query=" + query);
    final long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
    while (System.nanoTime() < deadline) {
      final HttpRequest request =
          HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(3)).GET().build();
      final HttpResponse<String> response =
          client.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() == 200 && response.body().contains(path)) {
        return match(response.body(), Pattern.quote(path) + "([A-Za-z0-9_-]{43})");
      }
      Thread.sleep(250);
    }
    throw new AssertionError("Expected authentication email did not arrive");
  }

  private HttpResponse<String> get(HttpClient client, String path) throws Exception {
    final HttpRequest request = HttpRequest.newBuilder(uri(path)).GET().build();
    final HttpResponse<String> response =
        client.send(request, HttpResponse.BodyHandlers.ofString());
    assertEquals(200, response.statusCode());
    return response;
  }

  private int post(HttpClient client, String path, String body, String csrf) throws Exception {
    final HttpRequest request =
        HttpRequest.newBuilder(uri(path))
            .header("Content-Type", "application/json")
            .header("X-XSRF-TOKEN", csrf)
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
    return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
  }

  private URI uri(String path) {
    return URI.create("http://localhost:" + port + path);
  }

  private String match(String text, String regex) {
    final Matcher matcher = Pattern.compile(regex).matcher(text);
    assertTrue(matcher.find(), "Expected value missing");
    return matcher.group(1);
  }
}
