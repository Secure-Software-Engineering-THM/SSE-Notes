package de.thm.sse_notes.api.features.auth.model;

public record Account(
    long id, String email, String passwordHash, String status, long securityVersion) {

  @Override
  public String toString() {
    return "Account[id=" + id + ", status=" + status + "]";
  }
}
