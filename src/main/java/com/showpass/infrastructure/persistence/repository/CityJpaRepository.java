package com.showpass.infrastructure.persistence.repository;

import com.showpass.infrastructure.persistence.entity.CityEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CityJpaRepository extends JpaRepository<CityEntity, UUID> {

  Optional<CityEntity> findBySlug(String slug);

  List<CityEntity> findAllByOrderByDisplayOrderAscNameAsc();
}
