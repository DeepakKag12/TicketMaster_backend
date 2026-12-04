package com.showpass.application.service;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

/** Explicit cache invalidation hooks invoked when catalog or showtime availability changes. */
@Service
public class CatalogCacheInvalidator {

  @Caching(
      evict = {
        @CacheEvict(cacheNames = "home-feed", allEntries = true),
        @CacheEvict(cacheNames = "events-list", allEntries = true),
        @CacheEvict(cacheNames = "event-detail", key = "#eventSlug")
      })
  public void evictEventCaches(String eventSlug) {
    // Declarative eviction handled by Spring Cache interceptor
  }

  @Caching(
      evict = {
        @CacheEvict(cacheNames = "home-feed", allEntries = true),
        @CacheEvict(cacheNames = "events-list", allEntries = true),
        @CacheEvict(cacheNames = "event-detail", allEntries = true),
        @CacheEvict(cacheNames = "cities-list", allEntries = true)
      })
  public void evictAllCatalogCaches() {
    // Declarative eviction handled by Spring Cache interceptor
  }
}
