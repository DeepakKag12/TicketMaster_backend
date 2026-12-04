package com.showpass.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Pure domain read models for catalog discovery, search, and favorites. */
public final class CatalogModels {

  private CatalogModels() {}

  public record CityInfo(
      UUID id,
      String name,
      String slug,
      String state,
      double latitude,
      double longitude,
      boolean popular) {}

  public record PriceRange(long minMinorUnits, long maxMinorUnits, String currency) {}

  public record EventSummary(
      UUID id,
      String title,
      String slug,
      EventCategory category,
      String genre,
      String language,
      String posterUrl,
      String bannerUrl,
      EventStatus status,
      boolean highDemand,
      int popularityScore,
      Instant nextShowtimeStart,
      String primaryVenueName,
      String primaryCityName,
      String primaryCitySlug,
      Long minPriceMinorUnits,
      String currency) {}

  public record FeedShelf(
      String id,
      String title,
      String subtitle,
      EventCategory category,
      List<EventSummary> events) {}

  public record HomeFeed(
      String citySlug, String cityName, List<EventSummary> hero, List<FeedShelf> shelves) {}

  public record AttractionSummary(
      UUID id,
      String name,
      String slug,
      String primaryGenre,
      String imageUrl,
      int upcomingEventCount) {}

  public record VenueSummary(
      UUID id,
      String name,
      String slug,
      String cityName,
      String citySlug,
      String address,
      int totalCapacity) {}

  public record ShowtimeSlot(
      UUID id,
      Instant startTime,
      Instant endTime,
      ShowtimeStatus status,
      ShowtimeAvailability availability,
      int availableSeats,
      int totalSeats,
      long minPriceMinorUnits,
      String currency,
      boolean dynamicPricingEnabled) {}

  public record VenueShowtimesGroup(
      UUID venueId,
      String name,
      String slug,
      String cityName,
      String citySlug,
      String address,
      double latitude,
      double longitude,
      String timezone,
      String parkingInfo,
      String accessibilityInfo,
      List<ShowtimeSlot> showtimes) {}

  public record EventDetail(
      UUID id,
      String title,
      String slug,
      String description,
      EventCategory category,
      String genre,
      String language,
      int durationMins,
      String ageRating,
      String posterUrl,
      String bannerUrl,
      List<String> tags,
      boolean highDemand,
      int ticketLimitPerOrder,
      String info,
      String pleaseNote,
      String accessibilityInfo,
      Instant onSaleAt,
      EventStatus status,
      PriceRange priceRange,
      List<AttractionSummary> attractions,
      List<VenueShowtimesGroup> showtimesByVenue,
      List<EventSummary> relatedEvents) {}

  public record AttractionDetail(
      UUID id,
      String name,
      String slug,
      String bio,
      String primaryGenre,
      String imageUrl,
      String bannerUrl,
      Map<String, String> socialLinks,
      long followerCount,
      boolean following,
      List<EventSummary> upcomingEvents) {}

  public record VenueSectionSummary(
      UUID id,
      String name,
      String tierType,
      long basePriceMinorUnits,
      String currency,
      String colorHex,
      String kind,
      int capacity) {}

  public record VenueDetail(
      UUID id,
      String name,
      String slug,
      String cityName,
      String citySlug,
      String address,
      double latitude,
      double longitude,
      String timezone,
      String parkingInfo,
      String accessibilityInfo,
      int totalCapacity,
      long followerCount,
      boolean following,
      List<VenueSectionSummary> sections,
      List<EventSummary> upcomingEvents) {}

  public record SuggestItem(
      UUID id,
      String label,
      String slug,
      FavoriteTargetType type,
      String subtitle,
      String imageUrl) {}

  public record SearchSuggestions(
      String query,
      List<SuggestItem> events,
      List<SuggestItem> attractions,
      List<SuggestItem> venues) {}

  public record CursorPageInfo(String nextCursor, boolean hasMore, int limit) {}

  public record CursorPage<T>(List<T> items, CursorPageInfo page) {}

  public enum EventSortOrder {
    POPULARITY,
    DATE,
    PRICE_ASC,
    PRICE_DESC;

    public static EventSortOrder fromParam(String raw) {
      if (raw == null || raw.isBlank()) {
        return POPULARITY;
      }
      return switch (raw.trim().toLowerCase()) {
        case "date" -> DATE;
        case "price_asc" -> PRICE_ASC;
        case "price_desc" -> PRICE_DESC;
        default -> POPULARITY;
      };
    }
  }

  public record EventSearchQuery(
      String query,
      String citySlug,
      EventCategory category,
      String genre,
      String language,
      Instant dateFrom,
      Instant dateTo,
      Long minPriceMinor,
      Long maxPriceMinor,
      EventSortOrder sort,
      String cursor,
      int limit) {
    public String cacheKey() {
      return String.join(
          "|",
          safe(query),
          safe(citySlug),
          category == null ? "" : category.name(),
          safe(genre),
          safe(language),
          dateFrom == null ? "" : dateFrom.toString(),
          dateTo == null ? "" : dateTo.toString(),
          minPriceMinor == null ? "" : minPriceMinor.toString(),
          maxPriceMinor == null ? "" : maxPriceMinor.toString(),
          (sort == null ? EventSortOrder.POPULARITY : sort).name(),
          safe(cursor),
          String.valueOf(limit));
    }

    private String safe(String s) {
      return s == null ? "" : s.trim().toLowerCase();
    }
  }

  public record FavoriteEntry(
      FavoriteTargetType targetType,
      UUID targetId,
      String slug,
      String title,
      String subtitle,
      String imageUrl,
      Instant createdAt) {}

  public record FavoriteMutationResult(
      FavoriteTargetType targetType, UUID targetId, boolean favorited, long followerCount) {}
}
