package de.thm.sse_notes.api.core.security;

import java.util.concurrent.ThreadPoolExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableAsync
public class AuthAsyncConfiguration {

  private static final Logger LOG = LoggerFactory.getLogger(AuthAsyncConfiguration.class);

  @Bean("authMailExecutor")
  ThreadPoolTaskExecutor authMailExecutor() {
    final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(2);
    executor.setMaxPoolSize(2);
    executor.setQueueCapacity(100);
    executor.setThreadNamePrefix("auth-mail-");
    executor.setRejectedExecutionHandler((task, pool) -> logRejectedMail(pool));
    return executor;
  }

  private void logRejectedMail(ThreadPoolExecutor pool) {
    // The request can be retried. Never log the task, which contains a token.
    LOG.warn("Authentication email queue is unavailable (queued: {}).", pool.getQueue().size());
  }
}
