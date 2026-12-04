package com.showpass.infrastructure.persistence.repository;

import com.showpass.infrastructure.persistence.entity.AttractionEntity;
import com.showpass.infrastructure.persistence.entity.EventAttractionEntity;
import com.showpass.infrastructure.persistence.entity.EventEntity;
import com.showpass.infrastructure.persistence.entity.FavoriteEntity;
import com.showpass.infrastructure.persistence.entity.SeatEntity;
import com.showpass.infrastructure.persistence.entity.ShowSeatEntity;
import com.showpass.infrastructure.persistence.entity.ShowtimeEntity;
import com.showpass.infrastructure.persistence.entity.VenueEntity;
import com.showpass.infrastructure.persistence.entity.VenueSectionEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogJpaRepositories {
  interface VenueJpaRepository extends JpaRepository<VenueEntity, UUID> {
    Optional<VenueEntity> findBySlug(String slug);
  }

  interface VenueSectionJpaRepository extends JpaRepository<VenueSectionEntity, UUID> {}

  interface SeatJpaRepository extends JpaRepository<SeatEntity, UUID> {}

  interface AttractionJpaRepository extends JpaRepository<AttractionEntity, UUID> {
    Optional<AttractionEntity> findBySlug(String slug);
  }

  interface EventJpaRepository extends JpaRepository<EventEntity, UUID> {
    Optional<EventEntity> findBySlug(String slug);

    long countByOrganizerId(UUID organizerId);
  }

  interface EventAttractionJpaRepository
      extends JpaRepository<EventAttractionEntity, EventAttractionEntity.EventAttractionId> {}

  interface ShowtimeJpaRepository extends JpaRepository<ShowtimeEntity, UUID> {}

  interface ShowSeatJpaRepository extends JpaRepository<ShowSeatEntity, UUID> {}

  interface FavoriteJpaRepository extends JpaRepository<FavoriteEntity, UUID> {}
}
