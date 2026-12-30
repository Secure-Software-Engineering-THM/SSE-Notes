package de.thm.sse_notes.api.features.auth.token;

import de.thm.sse_notes.api.core.security.JwtConfiguration;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

@Service
public class AccessTokenService {

  public static final Duration LIFETIME = JwtConfiguration.ACCESS_TOKEN_LIFETIME;

  private final JwtEncoder encoder;

  public AccessTokenService(JwtEncoder encoder) {
    this.encoder = encoder;
  }

  public String issue(long accountId) {
    final Instant now = Instant.now();
    final JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .issuer(JwtConfiguration.ISSUER)
            .audience(List.of(JwtConfiguration.AUDIENCE))
            .subject(Long.toString(accountId))
            .issuedAt(now)
            .expiresAt(now.plus(LIFETIME))
            .id(UUID.randomUUID().toString())
            .claim("token_use", "access")
            .claim("scope", "notes")
            .build();
    final JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
    return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }
}
