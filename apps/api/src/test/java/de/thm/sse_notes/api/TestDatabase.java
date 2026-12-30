package de.thm.sse_notes.api;

import java.time.Duration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

final class TestDatabase {

  private static final GenericContainer<?> DATABASE =
      new GenericContainer<>(DockerImageName.parse("mariadb:11.4"))
          .withEnv("MARIADB_DATABASE", "sse_notes_test")
          .withEnv("MARIADB_USER", "sse_notes_test")
          .withEnv("MARIADB_PASSWORD", "test-only-password")
          .withEnv("MARIADB_ROOT_PASSWORD", "test-only-root-password")
          .withExposedPorts(3306)
          .waitingFor(Wait.forListeningPort().withStartupTimeout(Duration.ofMinutes(2)));

  private static boolean started;

  private TestDatabase() {}

  static synchronized void register(DynamicPropertyRegistry registry) {
    final String externalUrl = System.getenv("TEST_DATABASE_URL");
    if (externalUrl != null && !externalUrl.isBlank()) {
      registry.add("spring.datasource.url", () -> externalUrl);
      registry.add(
          "spring.datasource.username", () -> requiredEnvironment("TEST_DATABASE_USERNAME"));
      registry.add(
          "spring.datasource.password", () -> requiredEnvironment("TEST_DATABASE_PASSWORD"));
      return;
    }
    if (!started) {
      DATABASE.start();
      started = true;
    }
    registry.add(
        "spring.datasource.url",
        () ->
            "jdbc:mariadb://"
                + DATABASE.getHost()
                + ":"
                + DATABASE.getMappedPort(3306)
                + "/sse_notes_test");
    registry.add("spring.datasource.username", () -> "sse_notes_test");
    registry.add("spring.datasource.password", () -> "test-only-password");
  }

  private static String requiredEnvironment(String name) {
    final String value = System.getenv(name);
    if (value == null || value.isBlank()) {
      throw new IllegalStateException("Missing test environment variable " + name);
    }
    return value;
  }
}
