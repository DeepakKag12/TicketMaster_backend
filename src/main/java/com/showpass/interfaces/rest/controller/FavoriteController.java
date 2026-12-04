package com.showpass.interfaces.rest.controller;

import com.showpass.application.usecase.favorites.FavoritesUseCase;
import com.showpass.domain.model.CatalogModels.FavoriteEntry;
import com.showpass.domain.model.CatalogModels.FavoriteMutationResult;
import com.showpass.domain.model.FavoriteTargetType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated endpoints for event favorites and attraction/venue follows. */
@RestController
@RequestMapping("/api/v1/favorites")
@Tag(name = "Favorites", description = "Polymorphic favorites and follows")
@SecurityRequirement(name = "bearerAuth")
public class FavoriteController {

  private final FavoritesUseCase favoritesUseCase;

  public FavoriteController(FavoritesUseCase favoritesUseCase) {
    this.favoritesUseCase = favoritesUseCase;
  }

  public record FavoritesListResponse(List<FavoriteEntry> items) {}

  @GetMapping
  @Operation(summary = "List caller favorites and follows")
  public ResponseEntity<FavoritesListResponse> list(
      @RequestParam(required = false) FavoriteTargetType type) {
    return ResponseEntity.ok(new FavoritesListResponse(favoritesUseCase.listMine(type)));
  }

  @PutMapping("/{targetType}/{targetId}")
  @Operation(summary = "Favorite an event or follow an attraction/venue")
  public ResponseEntity<FavoriteMutationResult> add(
      @PathVariable FavoriteTargetType targetType, @PathVariable UUID targetId) {
    return ResponseEntity.ok(favoritesUseCase.addFavorite(targetType, targetId));
  }

  @DeleteMapping("/{targetType}/{targetId}")
  @Operation(summary = "Remove favorite or unfollow an attraction/venue")
  public ResponseEntity<FavoriteMutationResult> remove(
      @PathVariable FavoriteTargetType targetType, @PathVariable UUID targetId) {
    return ResponseEntity.ok(favoritesUseCase.removeFavorite(targetType, targetId));
  }
}
