package de.thm.sse_notes.api;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class ApiApplicationTests {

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
  void contextLoads() {}
}
