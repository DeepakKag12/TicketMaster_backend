package com.showpass.application.usecase.catalog;

import com.showpass.domain.exception.ResourceNotFoundException;
import com.showpass.domain.model.CatalogModels.VenueDetail;
import com.showpass.domain.model.FavoriteTargetType;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.CatalogReadPort;
import com.showpass.domain.port.FavoriteStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fetches venue profile, sections, follower count, and upcoming events. */
@Service
public class GetVenueDetailUseCase {

  private final CatalogReadPort catalogReadPort;
  private final FavoriteStore favoriteStore;
  private final Authorizer authorizer;

  public GetVenueDetailUseCase(
      CatalogReadPort catalogReadPort, FavoriteStore favoriteStore, Authorizer authorizer) {
    this.catalogReadPort = catalogReadPort;
    this.favoriteStore = favoriteStore;
    this.authorizer = authorizer;
  }

  @Transactional(readOnly = true)
  public VenueDetail execute(String slug) {
    VenueDetail detail =
        catalogReadPort
            .findVenueDetailBySlug(slug)
            .orElseThrow(() -> new ResourceNotFoundException("Venue not found: " + slug));

    long followers = favoriteStore.countFollowers(FavoriteTargetType.VENUE, detail.id());
    boolean following =
        authorizer
            .currentPrincipal()
            .map(p -> favoriteStore.isFavorited(p.userId(), FavoriteTargetType.VENUE, detail.id()))
            .orElse(false);

    return new VenueDetail(
        detail.id(),
        detail.name(),
        detail.slug(),
        detail.cityName(),
        detail.citySlug(),
        detail.address(),
        detail.latitude(),
        detail.longitude(),
        detail.timezone(),
        detail.parkingInfo(),
        detail.accessibilityInfo(),
        detail.totalCapacity(),
        followers,
        following,
        detail.sections(),
        detail.upcomingEvents());
  }
}
