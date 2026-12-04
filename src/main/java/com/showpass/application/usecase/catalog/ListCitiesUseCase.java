package com.showpass.application.usecase.catalog;

import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.port.CatalogReadPort;
import java.util.List;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lists active cities for the city picker modal and navigation selector. */
@Service
public class ListCitiesUseCase {

  private final CatalogReadPort catalogReadPort;

  public ListCitiesUseCase(CatalogReadPort catalogReadPort) {
    this.catalogReadPort = catalogReadPort;
  }

  @Cacheable(cacheNames = "cities-list", key = "'all'")
  @Transactional(readOnly = true)
  public List<CityInfo> execute() {
    return catalogReadPort.listCities();
  }
}
