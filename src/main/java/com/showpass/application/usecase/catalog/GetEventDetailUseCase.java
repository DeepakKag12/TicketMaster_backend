package com.showpass.application.usecase.catalog;

import com.showpass.domain.exception.ResourceNotFoundException;
import com.showpass.domain.model.CatalogModels.EventDetail;
import com.showpass.domain.port.CatalogReadPort;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fetches full event details, showtimes grouped by venue, and related events. */
@Service
public class GetEventDetailUseCase {

  private final CatalogReadPort catalogReadPort;

  public GetEventDetailUseCase(CatalogReadPort catalogReadPort) {
    this.catalogReadPort = catalogReadPort;
  }

  @Cacheable(cacheNames = "event-detail", key = "#slug")
  @Transactional(readOnly = true)
  public EventDetail execute(String slug) {
    return catalogReadPort
        .findEventDetailBySlug(slug)
        .orElseThrow(() -> new ResourceNotFoundException("Event not found: " + slug));
  }
}
