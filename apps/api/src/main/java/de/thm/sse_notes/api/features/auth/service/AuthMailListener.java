package de.thm.sse_notes.api.features.auth.service;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AuthMailListener {

  private static final Logger LOG = LoggerFactory.getLogger(AuthMailListener.class);

  private final JavaMailSender mailSender;
  private final String baseUrl;
  private final String from;

  public AuthMailListener(
      JavaMailSender mailSender,
      @Value("${auth.public-base-url}") String baseUrl,
      @Value("${auth.mail-from}") String from) {
    final URI uri = URI.create(baseUrl);
    final boolean localHttp =
        "http".equals(uri.getScheme())
            && ("localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost()));
    if ((!"https".equals(uri.getScheme()) && !localHttp)
        || uri.getHost() == null
        || uri.getUserInfo() != null
        || uri.getQuery() != null
        || uri.getFragment() != null
        || !(uri.getPath().isEmpty() || "/".equals(uri.getPath()))) {
      throw new IllegalArgumentException("Invalid authentication public base URL");
    }
    this.mailSender = mailSender;
    this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    this.from = from;
  }

  @Async("authMailExecutor")
  @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
  public void send(AuthMail event) {
    final boolean verification = "EMAIL_VERIFICATION".equals(event.purpose());
    final String path = verification ? "/auth/confirm" : "/auth/reset";
    final SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(from);
    message.setTo(event.email());
    message.setSubject(
        verification ? "Confirm your SSE-Notes account" : "Reset your SSE-Notes password");
    message.setText(
        "Open this link to continue. It expires in 30 minutes.\n\n"
            + baseUrl
            + path
            + "#token="
            + event.token());
    try {
      mailSender.send(message);
    } catch (MailException exception) {
      // Do not log addresses, links or token values.
      LOG.warn("Authentication email could not be delivered; the user can request another link.");
    }
  }
}
