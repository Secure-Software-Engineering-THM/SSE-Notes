package de.thm.sse_notes.api.features.auth.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class PasswordPolicyTests {

  private final PasswordPolicy policy = new PasswordPolicy();

  @Test
  void rejectsShortLongAndBlockedPasswords() {
    assertThrows(AuthFailure.class, () -> policy.validate(null));
    assertThrows(AuthFailure.class, () -> policy.validate("short"));
    assertThrows(AuthFailure.class, () -> policy.validate("x".repeat(129)));
    assertThrows(AuthFailure.class, () -> policy.validate("PASSWORDPASSWORD"));
    assertThrows(AuthFailure.class, () -> policy.validate("123456789012345"));
  }

  @Test
  void acceptsLongPassphrasesAndUnicode() {
    assertDoesNotThrow(() -> policy.validate("A rather unusual phrase for testing"));
    assertDoesNotThrow(() -> policy.validate("😀".repeat(15)));
  }
}
