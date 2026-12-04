package com.showpass.application.usecase.favorites;

import com.showpass.domain.exception.ResourceNotFoundException;
import com.showpass.domain.model.CatalogModels.FavoriteEntry;
import com.showpass.domain.model.CatalogModels.FavoriteMutationResult;
import com.showpass.domain.model.FavoriteTargetType;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.Clock;
import com.showpass.domain.port.FavoriteStore;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Manages user favorites for events and follows for attractions and venues. */
@Service
public class FavoritesUseCase {

  private final Authorizer authorizer;
  private final FavoriteStore favoriteStore;
  private final Clock clock;

  public FavoritesUseCase(Authorizer authorizer, FavoriteStore favoriteStore, Clock clock) {
    this.authorizer = authorizer;
    this.favoriteStore = favoriteStore;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public List<FavoriteEntry> listMine(FavoriteTargetType typeFilter) {
    UUID userId = authorizer.requireCurrentUserId();
    return favoriteStore.listByUser(userId, typeFilter);
  }

  @Transactional
  public FavoriteMutationResult addFavorite(FavoriteTargetType targetType, UUID targetId) {
    UUID userId = authorizer.requireCurrentUserId();
    if (!favoriteStore.targetExists(targetType, targetId)) {
      throw new ResourceNotFoundException(targetType + " not found: " + targetId);
    }
    favoriteStore.addFavorite(userId, targetType, targetId, clock.now());
    long followers = favoriteStore.countFollowers(targetType, targetId);
    return new FavoriteMutationResult(targetType, targetId, true, followers);
  }

  @Transactional
  public FavoriteMutationResult removeFavorite(FavoriteTargetType targetType, UUID targetId) {
    UUID userId = authorizer.requireCurrentUserId();
    favoriteStore.removeFavorite(userId, targetType, targetId);
    long followers = favoriteStore.countFollowers(targetType, targetId);
    return new FavoriteMutationResult(targetType, targetId, false, followers);
  }
}
