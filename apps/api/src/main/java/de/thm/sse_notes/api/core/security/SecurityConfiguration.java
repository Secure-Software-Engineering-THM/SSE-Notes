package de.thm.sse_notes.api.core.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfiguration {

  @Bean
  SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(Customizer.withDefaults())
        .headers(Customizer.withDefaults())
        .formLogin(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        // Keep every route closed until the application authentication strategy is selected.
        .authorizeHttpRequests(authorize -> authorize.anyRequest().denyAll());

    return http.build();
  }

  @Bean
  PasswordEncoder passwordEncoder() {
    // Argon2id baseline: 19 MiB memory, two iterations, one lane.
    return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
  }

  @Bean
  UserDetailsService userDetailsService() {
    // Suppress Spring Boot's generated development user until real user storage is implemented.
    return username -> {
      throw new UsernameNotFoundException("Application authentication is not configured yet.");
    };
  }
}
