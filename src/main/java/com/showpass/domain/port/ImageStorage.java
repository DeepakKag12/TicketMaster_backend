package com.showpass.domain.port;

import java.util.Optional;

/** Port for storing and reading uploaded event poster/banner assets. */
public interface ImageStorage {

  String storePoster(String originalFilename, String contentType, byte[] bytes);

  Optional<StoredImage> loadPoster(String filename);

  record StoredImage(String contentType, byte[] bytes) {}
}
