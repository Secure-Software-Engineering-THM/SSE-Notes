package de.thm.sse_notes.api.core.security;

import de.thm.sse_notes.api.features.auth.service.AccountDetailsService;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

@Configuration
@EnableMethodSecurity
@EnableScheduling
public class SecurityConfiguration {

  @Bean
  CookieCsrfTokenRepository csrfTokenRepository(
      @Value("${auth.cookie.secure}") boolean secureCookie) {
    final CookieCsrfTokenRepository csrf = new CookieCsrfTokenRepository();
    csrf.setCookieCustomizer(
        cookie -> cookie.httpOnly(true).secure(secureCookie).sameSite("Lax").path("/"));
    return csrf;
  }

  // This chain handles all endpoints that accept cookies. It has no bearer-token filter,
  // so the resource server cannot exempt these requests from CSRF protection.
  @Bean
  @Order(1)
  SecurityFilterChain cookieAuthSecurity(HttpSecurity http, CookieCsrfTokenRepository csrf)
      throws Exception {
    http.securityMatcher(
            "/api/auth/csrf",
            "/api/auth/register",
            "/api/auth/register/confirm",
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/logout",
            "/api/auth/password/forgot",
            "/api/auth/password/reset")
        .csrf(config -> config.csrfTokenRepository(csrf))
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(authorize ->
            authorize
                .requestMatchers(HttpMethod.GET, "/api/auth/csrf")
                .permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/auth/register",
                    "/api/auth/register/confirm",
                    "/api/auth/login",
                    "/api/auth/refresh",
                    "/api/auth/logout",
                    "/api/auth/password/forgot",
                    "/api/auth/password/reset")
                .permitAll()
                .anyRequest()
                .denyAll());
    return http.build();
  }

  // The fallback accepts only Authorization-header credentials and denies unknown routes.
  @Bean
  @Order(2)
  SecurityFilterChain bearerSecurity(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .headers(Customizer.withDefaults())
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .logout(AbstractHttpConfigurer::disable)
        .requestCache(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .oauth2ResourceServer(resource -> resource.jwt(Customizer.withDefaults()))
        .exceptionHandling(exceptions ->
            exceptions.authenticationEntryPoint(
                (request, response, exception) -> response.setStatus(401)))
        .authorizeHttpRequests(authorize ->
            authorize
                .dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/me")
                .hasAuthority("SCOPE_notes")
                .anyRequest()
                .denyAll());
    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
  }

  @Bean
  AuthenticationManager authenticationManager(
      AccountDetailsService accounts, PasswordEncoder encoder) {
    final DaoAuthenticationProvider provider = new DaoAuthenticationProvider(accounts);
    provider.setPasswordEncoder(encoder);
    return new ProviderManager(provider);
  }
}
