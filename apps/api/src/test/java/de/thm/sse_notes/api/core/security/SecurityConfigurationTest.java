package de.thm.sse_notes.api.core.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest
@Import(SecurityConfiguration.class)
class SecurityConfigurationTest {

  @Autowired private MockMvc mockMvc;

  @Autowired private PasswordEncoder passwordEncoder;

  @Autowired private UserDetailsService userDetailsService;

  @Test
  void deniesAllRequestsByDefault() throws Exception {
    mockMvc.perform(get("/")).andExpect(status().isForbidden());
  }

  @Test
  void encodesAndMatchesPasswordsWithArgon2() {
    final String rawPassword = "correct-horse-battery-staple";
    final String encoded = passwordEncoder.encode(rawPassword);

    assertTrue(encoded.startsWith("$argon2id$"));
    assertTrue(passwordEncoder.matches(rawPassword, encoded));
    assertFalse(passwordEncoder.matches("wrong-password", encoded));
  }

  @Test
  void rejectsAnyUserLookup() {
    assertThrows(
        UsernameNotFoundException.class, () -> userDetailsService.loadUserByUsername("alice"));
  }
}
