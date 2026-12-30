package de.thm.sse_notes.api.features.auth.service;

public record AuthMail(String email, String purpose, String token) {

  @Override
  public String toString() {
    return "AuthMail[purpose=" + purpose + "]";
  }
}
