package com.campus.events.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import java.util.List;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class CacheConfig {
  @Bean
  CacheManager cacheManager() {
    CaffeineCacheManager manager = new CaffeineCacheManager();
    manager.setCacheNames(List.of(
      "published_events",
      "published_event_detail",
      "tier_remaining_counts",
      "psgc"
    ));
    manager.setCaffeine(Caffeine.newBuilder()
      .maximumSize(10_000)
      .expireAfterWrite(java.time.Duration.ofMinutes(5)));
    return manager;
  }
}
