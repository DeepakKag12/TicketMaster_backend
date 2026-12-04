package com.showpass.domain.port;

import com.showpass.domain.model.CatalogModels.FavoriteEntry;
import com.showpass.domain.model.FavoriteTargetType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Polymorphic persistence port for event favorites and attraction/venue follows. */
public interface FavoriteStore {

  boolean targetExists(FavoriteTargetType type, UUID targetId);

  void addFavorite(UUID userId, FavoriteTargetType type, UUID targetId, Instant now);

  void removeFavorite(UUID userId, FavoriteTargetType type, UUID targetId);

  long countFollowers(FavoriteTargetType type, UUID targetId);

  boolean isFavorited(UUID userId, FavoriteTargetType type, UUID targetId);

  List<FavoriteEntry> listByUser(UUID userId, FavoriteTargetType optionalType);
}
