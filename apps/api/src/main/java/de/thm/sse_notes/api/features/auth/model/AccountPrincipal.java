package de.thm.sse_notes.api.features.auth.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.List;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public final class AccountPrincipal implements UserDetails, CredentialsContainer, Serializable {

  @Serial private static final long serialVersionUID = 1L;

  private final long accountId;
  private final String email;
  private final long securityVersion;
  private final boolean enabled;
  private transient String passwordHash;

  public AccountPrincipal(Account account) {
    this.accountId = account.id();
    this.email = account.email();
    this.securityVersion = account.securityVersion();
    this.enabled = "ACTIVE".equals(account.status());
    this.passwordHash = account.passwordHash();
  }

  public long accountId() {
    return accountId;
  }

  public long securityVersion() {
    return securityVersion;
  }

  @Override
  public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_USER"));
  }

  @Override
  public String getPassword() {
    return passwordHash;
  }

  @Override
  public String getUsername() {
    return email;
  }

  @Override
  public boolean isAccountNonExpired() {
    return true;
  }

  @Override
  public boolean isAccountNonLocked() {
    return true;
  }

  @Override
  public boolean isCredentialsNonExpired() {
    return true;
  }

  @Override
  public boolean isEnabled() {
    return enabled;
  }

  @Override
  public void eraseCredentials() {
    passwordHash = null;
  }

  @Override
  public String toString() {
    return "AccountPrincipal[id=" + accountId + "]";
  }
}
