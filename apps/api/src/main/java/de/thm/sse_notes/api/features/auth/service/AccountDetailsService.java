package de.thm.sse_notes.api.features.auth.service;

import de.thm.sse_notes.api.features.auth.model.AccountPrincipal;
import de.thm.sse_notes.api.features.auth.repository.AccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class AccountDetailsService implements UserDetailsService {

  private final AccountRepository accounts;

  public AccountDetailsService(AccountRepository accounts) {
    this.accounts = accounts;
  }

  @Override
  public UserDetails loadUserByUsername(String username) {
    return accounts
        .findByEmail(EmailAddress.normalize(username))
        .map(AccountPrincipal::new)
        .orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
  }
}
