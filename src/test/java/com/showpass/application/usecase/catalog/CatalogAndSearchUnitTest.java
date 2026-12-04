package com.showpass.application.usecase.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.FeedShelf;
import com.showpass.domain.model.CatalogModels.HomeFeed;
import com.showpass.domain.model.EventCategory;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.ShowtimeAvailability;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.CatalogReadPort;
import com.showpass.domain.port.FeedSectionProvider;
import com.showpass.infrastructure.search.CursorCodec;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CatalogAndSearchUnitTest {

  @Test
  void homeFeedOrdersProvidersDynamicallyWithoutEditingCoreUseCase() {
    CatalogReadPort readPort = mock(CatalogReadPort.class);
    when(readPort.findCityBySlug("mumbai"))
        .thenReturn(
            Optional.of(
                new CityInfo(
                    UUID.randomUUID(), "Mumbai", "mumbai", "Maharashtra", 19.07, 72.87, true)));
    when(readPort.listHeroEvents("mumbai", 6)).thenReturn(List.of(sampleEvent("Hero Show")));

    FeedSectionProvider second =
        new FeedSectionProvider() {
          @Override
          public String sectionId() {
            return "second";
          }

          @Override
          public int displayOrder() {
            return 20;
          }

          @Override
          public Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort port) {
            return Optional.of(
                new FeedShelf("second", "Second", null, null, List.of(sampleEvent("Second Show"))));
          }
        };

    FeedSectionProvider first =
        new FeedSectionProvider() {
          @Override
          public String sectionId() {
            return "first";
          }

          @Override
          public int displayOrder() {
            return 5;
          }

          @Override
          public Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort port) {
            return Optional.of(
                new FeedShelf("first", "First", null, null, List.of(sampleEvent("First Show"))));
          }
        };

    HomeFeedUseCase useCase = new HomeFeedUseCase(readPort, List.of(second, first));
    HomeFeed feed = useCase.execute("Mumbai");

    assertThat(feed.cityName()).isEqualTo("Mumbai");
    assertThat(feed.shelves()).extracting(FeedShelf::id).containsExactly("first", "second");
  }

  @Test
  void availabilityClassificationHandlesSoldOutFillingFastAndAvailable() {
    assertThat(ShowtimeAvailability.classify(ShowtimeStatus.SOLD_OUT, 50, 100))
        .isEqualTo(ShowtimeAvailability.SOLD_OUT);
    assertThat(ShowtimeAvailability.classify(ShowtimeStatus.ON_SALE, 0, 100))
        .isEqualTo(ShowtimeAvailability.SOLD_OUT);
    assertThat(ShowtimeAvailability.classify(ShowtimeStatus.ON_SALE, 20, 100))
        .isEqualTo(ShowtimeAvailability.FILLING_FAST);
    assertThat(ShowtimeAvailability.classify(ShowtimeStatus.ON_SALE, 40, 100))
        .isEqualTo(ShowtimeAvailability.AVAILABLE);
  }

  @Test
  void cursorCodecRoundTripsAndRecoversSafelyFromInvalidInput() {
    String encoded = CursorCodec.encodeOffset(40);
    assertThat(CursorCodec.decodeOffset(encoded)).isEqualTo(40);
    assertThat(CursorCodec.decodeOffset("not-base64!!!")).isZero();
    assertThat(CursorCodec.decodeOffset(null)).isZero();
  }

  private EventSummary sampleEvent(String title) {
    return new EventSummary(
        UUID.randomUUID(),
        title,
        "sample-slug",
        EventCategory.CONCERTS,
        "Pop Rock",
        "English",
        "/poster.svg",
        "/banner.svg",
        EventStatus.ON_SALE,
        true,
        900,
        Instant.parse("2026-12-20T13:30:00Z"),
        "DY Patil Stadium",
        "Mumbai",
        "mumbai",
        199900L,
        "INR");
  }
}
