package de.thm.sse_notes.api.core.security;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.MappedJwtClaimSetConverter;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
public class JwtConfiguration {

  public static final String ISSUER = "https://sse-notes.invalid";
  public static final String AUDIENCE = "sse-notes-api";
  public static final Duration ACCESS_TOKEN_LIFETIME = Duration.ofMinutes(5);

  @Bean
  SecretKey jwtKey(@Value("${auth.jwt.secret}") String encoded) {
    final byte[] key;
    try {
      key = Base64.getDecoder().decode(encoded);
    } catch (IllegalArgumentException exception) {
      throw new IllegalStateException("AUTH_JWT_SECRET must be valid base64", exception);
    }
    if (key.length < 32) {
      throw new IllegalStateException("AUTH_JWT_SECRET must contain at least 32 random bytes");
    }
    return new SecretKeySpec(key, "HmacSHA256");
  }

  @Bean
  JwtEncoder jwtEncoder(SecretKey key) {
    return NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
  }

  @Bean
  JwtDecoder jwtDecoder(SecretKey key) {
    final NimbusJwtDecoder decoder =
        NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    final MappedJwtClaimSetConverter defaultClaims =
        MappedJwtClaimSetConverter.withDefaults(Map.of());
    // Spring may synthesize iat from exp. Require the original token to contain iat.
    decoder.setClaimSetConverter(claims -> {
      if (!claims.containsKey("iat")) {
        throw new IllegalArgumentException("Missing issued-at claim");
      }
      return defaultClaims.convert(claims);
    });
    final OAuth2TokenValidator<Jwt> requiredClaims =
        jwt -> {
          try {
            if (jwt.getExpiresAt() != null
                && jwt.getIssuedAt() != null
                && jwt.getIssuedAt().isBefore(jwt.getExpiresAt())
                && !jwt.getIssuedAt().isAfter(Instant.now().plusSeconds(30))
                && Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())
                        .compareTo(ACCESS_TOKEN_LIFETIME)
                    <= 0
                && jwt.getAudience().contains(AUDIENCE)
                && "access".equals(jwt.getClaimAsString("token_use"))
                && Long.parseLong(jwt.getSubject()) > 0) {
              return OAuth2TokenValidatorResult.success();
            }
          } catch (RuntimeException exception) {
            // Malformed or missing claims are rejected.
          }
          return OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        };
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(
            new JwtTimestampValidator(Duration.ofSeconds(30)),
            new JwtIssuerValidator(ISSUER),
            requiredClaims));
    return decoder;
  }
}
