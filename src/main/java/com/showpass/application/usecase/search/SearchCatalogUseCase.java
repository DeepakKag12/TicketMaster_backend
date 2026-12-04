package com.showpass.application.usecase.search;

import com.showpass.domain.model.CatalogModels.AttractionSummary;
import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.EventSearchQuery;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.SearchSuggestions;
import com.showpass.domain.model.CatalogModels.VenueSummary;
import com.showpass.domain.port.SearchEngine;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Executes autocomplete suggestions and typed catalog searches via SearchEngine. */
@Service
public class SearchCatalogUseCase {

  private final SearchEngine searchEngine;

  public SearchCatalogUseCase(SearchEngine searchEngine) {
    this.searchEngine = searchEngine;
  }

  @Transactional(readOnly = true)
  public SearchSuggestions suggest(String query, String citySlug) {
    return searchEngine.suggest(query, citySlug);
  }

  @Transactional(readOnly = true)
  public CursorPage<EventSummary> searchEvents(EventSearchQuery query) {
    return searchEngine.searchEvents(query);
  }

  @Transactional(readOnly = true)
  public CursorPage<AttractionSummary> searchAttractions(String query, String cursor, int limit) {
    return searchEngine.searchAttractions(query, cursor, limit);
  }

  @Transactional(readOnly = true)
  public CursorPage<VenueSummary> searchVenues(
      String query, String citySlug, String cursor, int limit) {
    return searchEngine.searchVenues(query, citySlug, cursor, limit);
  }
}
