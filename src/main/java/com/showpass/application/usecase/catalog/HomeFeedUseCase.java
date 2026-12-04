package com.showpass.application.usecase.catalog;

import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.FeedShelf;
import com.showpass.domain.model.CatalogModels.HomeFeed;
import com.showpass.domain.port.CatalogReadPort;
import com.showpass.domain.port.FeedSectionProvider;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds the city-scoped home feed by executing ordered FeedSectionProvider beans. */
@Service
public class HomeFeedUseCase {

  private final CatalogReadPort catalogReadPort;
  private final List<FeedSectionProvider> providers;

  public HomeFeedUseCase(CatalogReadPort catalogReadPort, List<FeedSectionProvider> providers) {
    this.catalogReadPort = catalogReadPort;
    this.providers =
        providers.stream()
            .sorted(Comparator.comparingInt(FeedSectionProvider::displayOrder))
            .toList();
  }

  @Cacheable(
      cacheNames = "home-feed",
      key = "#citySlug == null || #citySlug.isBlank() ? 'all' : #citySlug.trim().toLowerCase()")
  @Transactional(readOnly = true)
  public HomeFeed execute(String citySlug) {
    String normalizedSlug =
        (citySlug == null || citySlug.isBlank()) ? null : citySlug.trim().toLowerCase();
    String cityName =
        normalizedSlug == null
            ? null
            : catalogReadPort.findCityBySlug(normalizedSlug).map(CityInfo::name).orElse(null);

    List<EventSummary> hero = catalogReadPort.listHeroEvents(normalizedSlug, 6);
    List<FeedShelf> shelves =
        providers.stream()
            .map(provider -> provider.buildShelf(normalizedSlug, catalogReadPort))
            .flatMap(Optional::stream)
            .toList();

    return new HomeFeed(normalizedSlug, cityName, hero, shelves);
  }
}
