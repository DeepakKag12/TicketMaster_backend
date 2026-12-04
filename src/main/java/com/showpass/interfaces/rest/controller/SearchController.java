package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.search.SearchCatalogUseCase;
import com.showpass.domain.model.CatalogModels.AttractionSummary;
import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.EventSearchQuery;
import com.showpass.domain.model.CatalogModels.EventSortOrder;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.SearchSuggestions;
import com.showpass.domain.model.CatalogModels.VenueSummary;
import com.showpass.domain.model.EventCategory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.time.Instant;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Search autocomplete and typo-tolerant catalog search endpoints. */
@RestController
@RequestMapping("/api/v1/search")
@Validated
@Tag(name = "Search", description = "Autocomplete and full-text/trigram catalog search")
public class SearchController {

  private final SearchCatalogUseCase searchUseCase;

  public SearchController(SearchCatalogUseCase searchUseCase) {
    this.searchUseCase = searchUseCase;
  }

  @GetMapping("/suggest")
  @Operation(summary = "Grouped autocomplete suggestions across events, attractions, and venues")
  public ResponseEntity<SearchSuggestions> suggest(
      @RequestParam @NotBlank String q, @RequestParam(required = false) String city) {
    return ResponseEntity.ok(searchUseCase.suggest(q, city));
  }

  @GetMapping("/events")
  @Operation(summary = "Search events with full-text + trigram typo tolerance")
  public ResponseEntity<CursorPage<EventSummary>> searchEvents(
      @RequestParam(required = false) String q,
      @RequestParam(required = false) String city,
      @RequestParam(required = false) EventCategory category,
      @RequestParam(required = false) String genre,
      @RequestParam(required = false) String language,
      @RequestParam(required = false) Instant dateFrom,
      @RequestParam(required = false) Instant dateTo,
      @RequestParam(required = false) Long minPrice,
      @RequestParam(required = false) Long maxPrice,
      @RequestParam(required = false, defaultValue = "popularity") String sort,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(50) int limit) {
    return ResponseEntity.ok(
        searchUseCase.searchEvents(
            new EventSearchQuery(
                q,
                city,
                category,
                genre,
                language,
                dateFrom,
                dateTo,
                minPrice,
                maxPrice,
                EventSortOrder.fromParam(sort),
                cursor,
                limit)));
  }

  @GetMapping("/attractions")
  @Operation(summary = "Search artists, teams, and performers")
  public ResponseEntity<CursorPage<AttractionSummary>> searchAttractions(
      @RequestParam @NotBlank String q,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(50) int limit) {
    return ResponseEntity.ok(searchUseCase.searchAttractions(q, cursor, limit));
  }

  @GetMapping("/venues")
  @Operation(summary = "Search venues")
  public ResponseEntity<CursorPage<VenueSummary>> searchVenues(
      @RequestParam @NotBlank String q,
      @RequestParam(required = false) String city,
      @RequestParam(required = false) String cursor,
      @RequestParam(required = false, defaultValue = "20") @Min(1) @Max(50) int limit) {
    return ResponseEntity.ok(searchUseCase.searchVenues(q, city, cursor, limit));
  }
}
