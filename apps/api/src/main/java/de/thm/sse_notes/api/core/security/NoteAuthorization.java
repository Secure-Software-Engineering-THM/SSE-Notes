package de.thm.sse_notes.api.core.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component("noteAuthorization")
public class NoteAuthorization {

  // The owner ID must come from the stored note, never from a client-supplied field.
  public boolean isOwner(Authentication authentication, long ownerId) {
    return authentication != null
        && authentication.isAuthenticated()
        && authentication.getPrincipal() instanceof Jwt jwt
        && Long.toString(ownerId).equals(jwt.getSubject());
  }
}
