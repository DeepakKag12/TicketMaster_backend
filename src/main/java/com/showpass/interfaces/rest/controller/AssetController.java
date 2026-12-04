package com.showpass.interfaces.rest.controller;

import com.showpass.domain.port.ImageStorage;
import com.showpass.domain.port.ImageStorage.StoredImage;
import java.util.Optional;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public read-only asset endpoint for uploaded event posters. */
@RestController
@RequestMapping("/api/v1/assets")
public class AssetController {

  private final ImageStorage imageStorage;

  public AssetController(ImageStorage imageStorage) {
    this.imageStorage = imageStorage;
  }

  @GetMapping("/posters/{filename}")
  public ResponseEntity<byte[]> getPoster(@PathVariable String filename) {
    Optional<StoredImage> img = imageStorage.loadPoster(filename);
    if (img.isEmpty()) {
      return ResponseEntity.notFound().build();
    }
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noCache())
        .contentType(MediaType.parseMediaType(img.get().contentType()))
        .body(img.get().bytes());
  }
}
