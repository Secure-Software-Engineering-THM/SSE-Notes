package de.thm.sse_notes.api.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class PasswordEncodingTests {

  @Test
  void argon2UsesFreshSaltForEveryEncoding() {
    final PasswordEncoder encoder = new SecurityConfiguration().passwordEncoder();
    final String password = "a long test password for salt";
    final String first = encoder.encode(password);
    final String second = encoder.encode(password);
    assertTrue(first.startsWith("$argon2id$"));
    assertNotEquals(first, second);
    final String[] firstParts = first.split("\\$");
    final String[] secondParts = second.split("\\$");
    assertEquals(16, Base64.getDecoder().decode(firstParts[4]).length);
    assertEquals(16, Base64.getDecoder().decode(secondParts[4]).length);
    assertNotEquals(firstParts[4], secondParts[4]);
    assertTrue(encoder.matches(password, first));
    assertTrue(encoder.matches(password, second));
    assertFalse(encoder.matches("incorrect password", first));
  }
}
