package com.showpass.application.usecase.search;

import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.EventSearchQuery;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.port.SearchEngine;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Executes cached filtered event browsing via the SearchEngine port. */
@Service
public class BrowseEventsUseCase {

  private final SearchEngine searchEngine;

  public BrowseEventsUseCase(SearchEngine searchEngine) {
    this.searchEngine = searchEngine;
  }

  @Cacheable(cacheNames = "events-list", key = "#query.cacheKey()")
  @Transactional(readOnly = true)
  public CursorPage<EventSummary> execute(EventSearchQuery query) {
    return searchEngine.searchEvents(query);
  }
}
