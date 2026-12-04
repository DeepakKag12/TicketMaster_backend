package com.showpass.domain.port;

import com.showpass.domain.model.CatalogModels.AttractionDetail;
import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.model.CatalogModels.EventDetail;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.VenueDetail;
import com.showpass.domain.model.EventCategory;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Read-only catalog query port for discovery feeds and detail pages. */
public interface CatalogReadPort {

  List<CityInfo> listCities();

  Optional<CityInfo> findCityBySlug(String citySlug);

  List<EventSummary> listHeroEvents(String citySlug, int limit);

  List<EventSummary> listRecommendedEvents(String citySlug, int limit);

  List<EventSummary> listTrendingEvents(int limit);

  List<EventSummary> listEventsInWindow(String citySlug, Instant from, Instant to, int limit);

  List<EventSummary> listEventsByCategory(String citySlug, EventCategory category, int limit);

  Optional<EventDetail> findEventDetailBySlug(String slug);

  Optional<AttractionDetail> findAttractionDetailBySlug(String slug);

  Optional<VenueDetail> findVenueDetailBySlug(String slug);
}
