package de.thm.sse_notes.api.features.auth.model;

public record RefreshToken(
    long id,
    long userId,
    String familyId,
    long securityVersion,
    boolean used,
    boolean revoked,
    long secondsRemaining) {}
