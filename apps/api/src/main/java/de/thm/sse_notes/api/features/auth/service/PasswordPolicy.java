package de.thm.sse_notes.api.features.auth.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class PasswordPolicy {

  private final Set<String> blocked = loadBlocklist();

  public void validate(String password) {
    if (password == null
        || password.codePointCount(0, password.length()) < 15
        || password.codePointCount(0, password.length()) > 128
        || blocked.contains(password.toLowerCase(Locale.ROOT))) {
      throw new AuthFailure(HttpStatus.BAD_REQUEST, "password_policy");
    }
  }

  private Set<String> loadBlocklist() {
    final InputStream stream =
        PasswordPolicy.class.getResourceAsStream("/security/password-blocklist.txt");
    if (stream == null) {
      throw new IllegalStateException("Password blocklist is missing");
    }
    try (BufferedReader reader =
        new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
      final Set<String> entries =
          reader
              .lines()
              .map(String::strip)
              .filter(line -> !line.isEmpty() && !line.startsWith("#"))
              .map(line -> line.toLowerCase(Locale.ROOT))
              .collect(Collectors.toUnmodifiableSet());
      if (entries.isEmpty()) {
        throw new IllegalStateException("Password blocklist is empty");
      }
      return entries;
    } catch (IOException exception) {
      throw new IllegalStateException("Cannot read password blocklist", exception);
    }
  }
}
