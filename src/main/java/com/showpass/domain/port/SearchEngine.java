package com.showpass.domain.port;

import com.showpass.domain.model.CatalogModels.AttractionSummary;
import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.EventSearchQuery;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.SearchSuggestions;
import com.showpass.domain.model.CatalogModels.VenueSummary;

/** Full-text and typo-tolerant catalog search port. */
public interface SearchEngine {

  SearchSuggestions suggest(String query, String citySlug);

  CursorPage<EventSummary> searchEvents(EventSearchQuery query);

  CursorPage<AttractionSummary> searchAttractions(String query, String cursor, int limit);

  CursorPage<VenueSummary> searchVenues(String query, String citySlug, String cursor, int limit);
}
