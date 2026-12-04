package com.showpass.application.usecase.catalog;

import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.FeedShelf;
import com.showpass.domain.model.EventCategory;
import com.showpass.domain.port.CatalogReadPort;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.FeedSectionProvider;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;

/** Registered FeedSectionProvider beans powering the modular ShowPass home feed. */
@Configuration
public class FeedSectionProviders {

  @Component
  public static class RecommendedFeedProvider implements FeedSectionProvider {
    @Override
    public String sectionId() {
      return "recommended";
    }

    @Override
    public int displayOrder() {
      return 10;
    }

    @Override
    public Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort readPort) {
      List<EventSummary> events = readPort.listRecommendedEvents(citySlug, 10);
      if (events.isEmpty()) {
        return Optional.empty();
      }
      String title =
          (citySlug == null || citySlug.isBlank())
              ? "Recommended For You"
              : "Recommended in Your City";
      return Optional.of(
          new FeedShelf(sectionId(), title, "Handpicked live experiences", null, events));
    }
  }

  @Component
  public static class TrendingFeedProvider implements FeedSectionProvider {
    @Override
    public String sectionId() {
      return "trending";
    }

    @Override
    public int displayOrder() {
      return 20;
    }

    @Override
    public Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort readPort) {
      List<EventSummary> events = readPort.listTrendingEvents(10);
      if (events.isEmpty()) {
        return Optional.empty();
      }
      return Optional.of(
          new FeedShelf(
              sectionId(), "Trending Across India", "Most booked right now", null, events));
    }
  }

  @Component
  public static class ThisWeekendFeedProvider implements FeedSectionProvider {
    private final Clock clock;

    public ThisWeekendFeedProvider(Clock clock) {
      this.clock = clock;
    }

    @Override
    public String sectionId() {
      return "this-weekend";
    }

    @Override
    public int displayOrder() {
      return 30;
    }

    @Override
    public Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort readPort) {
      ZoneId ist = ZoneId.of("Asia/Kolkata");
      LocalDate today = clock.todayIn(ist);
      LocalDate friday =
          today.getDayOfWeek().getValue() >= DayOfWeek.FRIDAY.getValue()
              ? today
              : today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY));
      LocalDate sunday = friday.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
      Instant from = friday.atStartOfDay(ist).toInstant();
      Instant to = sunday.plusDays(1).atStartOfDay(ist).toInstant();

      List<EventSummary> events = readPort.listEventsInWindow(citySlug, from, to, 10);
      if (events.isEmpty()) {
        return Optional.empty();
      }
      return Optional.of(
          new FeedShelf(
              sectionId(), "This Weekend", "Friday through Sunday highlights", null, events));
    }
  }

  @Bean
  public FeedSectionProvider concertsFeedProvider() {
    return categoryShelf(
        "concerts",
        "Live Concerts & Music",
        "Stadium tours & intimate sets",
        EventCategory.CONCERTS,
        40);
  }

  @Bean
  public FeedSectionProvider sportsFeedProvider() {
    return categoryShelf(
        "sports", "Cricket & Live Sports", "Matchday stadium action", EventCategory.SPORTS, 50);
  }

  @Bean
  public FeedSectionProvider comedyFeedProvider() {
    return categoryShelf(
        "comedy", "Stand-Up Comedy", "Specials, open mics & tours", EventCategory.COMEDY, 60);
  }

  @Bean
  public FeedSectionProvider theatreFeedProvider() {
    return categoryShelf(
        "theatre", "Theatre & Musicals", "Stage dramas & repertory", EventCategory.THEATRE, 70);
  }

  @Bean
  public FeedSectionProvider moviesFeedProvider() {
    return categoryShelf(
        "movies",
        "Movies & Special Screenings",
        "IMAX & director showcases",
        EventCategory.MOVIES,
        80);
  }

  @Bean
  public FeedSectionProvider workshopsFeedProvider() {
    return categoryShelf(
        "workshops",
        "Workshops & Masterclasses",
        "Learn hands-on crafts",
        EventCategory.WORKSHOPS,
        90);
  }

  private FeedSectionProvider categoryShelf(
      String id, String title, String subtitle, EventCategory category, int order) {
    return new FeedSectionProvider() {
      @Override
      public String sectionId() {
        return id;
      }

      @Override
      public int displayOrder() {
        return order;
      }

      @Override
      public Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort readPort) {
        List<EventSummary> events = readPort.listEventsByCategory(citySlug, category, 10);
        if (events.isEmpty()) {
          return Optional.empty();
        }
        return Optional.of(new FeedShelf(id, title, subtitle, category, events));
      }
    };
  }
}
