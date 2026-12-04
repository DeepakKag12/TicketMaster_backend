package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.catalog.GetAttractionDetailUseCase;
import com.showpass.application.usecase.catalog.GetEventDetailUseCase;
import com.showpass.application.usecase.catalog.GetVenueDetailUseCase;
import com.showpass.application.usecase.catalog.HomeFeedUseCase;
import com.showpass.application.usecase.catalog.ListCitiesUseCase;
import com.showpass.application.usecase.search.BrowseEventsUseCase;
import com.showpass.domain.model.CatalogModels.AttractionDetail;
import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.EventDetail;
import com.showpass.domain.model.CatalogModels.EventSearchQuery;
import com.showpass.domain.model.CatalogModels.EventSortOrder;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.HomeFeed;
import com.showpass.domain.model.CatalogModels.VenueDetail;
import com.showpass.domain.model.EventCategory;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Public catalog discovery endpoints for cities, home feed, event browse, and detail views. */
@RestController
@RequestMapping("/api/v1")
@Validated
@Tag(name = "Catalog", description = "Public event, attraction, venue, and city discovery")
public class CatalogController {

  private final ListCitiesUseCase listCitiesUseCase;
  private final HomeFeedUseCase homeFeedUseCase;
  private final BrowseEventsUseCase browseEventsUseCase;
  private final GetEventDetailUseCase getEventDetailUseCase;
  private final GetAttractionDetailUseCase getAttractionDetailUseCase;
  private final GetVenueDetailUseCase getVenueDetailUseCase;

  public CatalogController(
      ListCitiesUseCase listCitiesUseCase,
      HomeFeedUseCase homeFeedUseCase,
      BrowseEventsUseCase browseEventsUseCase,
      GetEventDetailUseCase getEventDetailUseCase,
      GetAttractionDetailUseCase getAttractionDetailUseCase,
      GetVenueDetailUseCase getVenueDetailUseCase) {
    this.listCitiesUseCase = listCitiesUseCase;
    this.homeFeedUseCase = homeFeedUseCase;
    this.browseEventsUseCase = browseEventsUseCase;
    this.getEventDetailUseCase = getEventDetailUseCase;
    this.getAttractionDetailUseCase = getAttractionDetailUseCase;
    this.getVenueDetailUseCase = getVenueDetailUseCase;
  }

  @GetMapping("/cities")
  @Operation(summary = "List active cities")
  public ResponseEntity<List<CityInfo>> cities() {
    return ResponseEntity.ok(listCitiesUseCase.execute());
  }

  @GetMapping("/home")
  @Operation(summary = "City-personalized home feed shelves")
  public ResponseEntity<HomeFeed> home(@RequestParam(required = false) String city) {
    return ResponseEntity.ok(homeFeedUseCase.execute(city));
  }

  @GetMapping("/events")
  @Operation(summary = "Browse events with filters, sorting, and cursor pagination")
  public ResponseEntity<CursorPage<EventSummary>> events(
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
    EventSearchQuery query =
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
            limit);
    return ResponseEntity.ok(browseEventsUseCase.execute(query));
  }

  @GetMapping("/events/{slug}")
  @Operation(summary = "Get full event details and grouped showtimes")
  public ResponseEntity<EventDetail> eventDetail(@PathVariable String slug) {
    return ResponseEntity.ok(getEventDetailUseCase.execute(slug));
  }

  @GetMapping("/attractions/{slug}")
  @Operation(summary = "Get attraction/artist profile and upcoming events")
  public ResponseEntity<AttractionDetail> attractionDetail(@PathVariable String slug) {
    return ResponseEntity.ok(getAttractionDetailUseCase.execute(slug));
  }

  @GetMapping("/venues/{slug}")
  @Operation(summary = "Get venue profile, sections, and upcoming events")
  public ResponseEntity<VenueDetail> venueDetail(@PathVariable String slug) {
    return ResponseEntity.ok(getVenueDetailUseCase.execute(slug));
  }
}
