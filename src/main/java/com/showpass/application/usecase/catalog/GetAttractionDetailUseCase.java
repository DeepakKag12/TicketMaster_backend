package com.showpass.application.usecase.catalog;

import com.showpass.domain.exception.ResourceNotFoundException;
import com.showpass.domain.model.CatalogModels.AttractionDetail;
import com.showpass.domain.model.FavoriteTargetType;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.CatalogReadPort;
import com.showpass.domain.port.FavoriteStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Fetches artist/performer profile, follower count, and upcoming events. */
@Service
public class GetAttractionDetailUseCase {

  private final CatalogReadPort catalogReadPort;
  private final FavoriteStore favoriteStore;
  private final Authorizer authorizer;

  public GetAttractionDetailUseCase(
      CatalogReadPort catalogReadPort, FavoriteStore favoriteStore, Authorizer authorizer) {
    this.catalogReadPort = catalogReadPort;
    this.favoriteStore = favoriteStore;
    this.authorizer = authorizer;
  }

  @Transactional(readOnly = true)
  public AttractionDetail execute(String slug) {
    AttractionDetail detail =
        catalogReadPort
            .findAttractionDetailBySlug(slug)
            .orElseThrow(() -> new ResourceNotFoundException("Attraction not found: " + slug));

    long followers = favoriteStore.countFollowers(FavoriteTargetType.ATTRACTION, detail.id());
    boolean following =
        authorizer
            .currentPrincipal()
            .map(
                p ->
                    favoriteStore.isFavorited(
                        p.userId(), FavoriteTargetType.ATTRACTION, detail.id()))
            .orElse(false);

    return new AttractionDetail(
        detail.id(),
        detail.name(),
        detail.slug(),
        detail.bio(),
        detail.primaryGenre(),
        detail.imageUrl(),
        detail.bannerUrl(),
        detail.socialLinks(),
        followers,
        following,
        detail.upcomingEvents());
  }
}
