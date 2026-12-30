package de.thm.sse_notes.api.features.auth.service;

import java.util.Locale;

public final class EmailAddress {

  private EmailAddress() {}

  public static String normalize(String email) {
    return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
  }
}
