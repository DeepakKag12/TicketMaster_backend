package com.showpass.domain.port;

import com.showpass.domain.model.CatalogModels.FeedShelf;
import java.util.Optional;

/** Extensible shelf strategy for composing the ShowPass home feed (Open/Closed Principle). */
public interface FeedSectionProvider {

  String sectionId();

  int displayOrder();

  Optional<FeedShelf> buildShelf(String citySlug, CatalogReadPort catalogReadPort);
}
