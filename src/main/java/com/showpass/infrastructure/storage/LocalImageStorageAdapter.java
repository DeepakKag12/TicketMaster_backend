package com.showpass.infrastructure.storage;

import com.showpass.domain.exception.DomainException;
import com.showpass.domain.exception.ErrorCode;
import com.showpass.domain.port.ImageStorage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Local filesystem ImageStorage adapter serving uploaded event posters under /api/v1/assets. */
@Component
public class LocalImageStorageAdapter implements ImageStorage {

  private static final long MAX_BYTES = 5L * 1024 * 1024;
  private static final Map<String, String> EXT_BY_MIME =
      Map.of(
          "image/png", "png",
          "image/jpeg", "jpg",
          "image/jpg", "jpg",
          "image/webp", "webp");

  private final Path baseDir;

  public LocalImageStorageAdapter(
      @Value("${showpass.storage.posters-dir:./storage/posters}") String postersDir) {
    this.baseDir = Path.of(postersDir).toAbsolutePath().normalize();
  }

  @Override
  public String storePoster(String originalFilename, String contentType, byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw new DomainException(ErrorCode.VALIDATION_ERROR, "Uploaded image cannot be empty.");
    }
    if (bytes.length > MAX_BYTES) {
      throw new DomainException(ErrorCode.VALIDATION_ERROR, "Poster image exceeds 5MB limit.");
    }
    String normalizedType = contentType == null ? "" : contentType.toLowerCase().trim();
    String ext = EXT_BY_MIME.get(normalizedType);
    if (ext == null) {
      throw new DomainException(
          ErrorCode.VALIDATION_ERROR, "Unsupported image type. Use PNG, JPEG, or WEBP.");
    }
    String filename = UUID.randomUUID() + "." + ext;
    try {
      Files.createDirectories(baseDir);
      Path target = baseDir.resolve(filename).normalize();
      if (!target.startsWith(baseDir)) {
        throw new DomainException(ErrorCode.VALIDATION_ERROR, "Invalid storage path.");
      }
      Files.write(target, bytes);
      return "/api/v1/assets/posters/" + filename;
    } catch (IOException ex) {
      throw new IllegalStateException("Failed to store uploaded poster image", ex);
    }
  }

  @Override
  public Optional<StoredImage> loadPoster(String filename) {
    if (filename == null
        || filename.isBlank()
        || filename.contains("..")
        || filename.contains("/")
        || filename.contains("\\")) {
      return Optional.empty();
    }
    Path target = baseDir.resolve(filename).normalize();
    if (!target.startsWith(baseDir) || !Files.isRegularFile(target)) {
      return Optional.empty();
    }
    try {
      byte[] bytes = Files.readAllBytes(target);
      String lower = filename.toLowerCase();
      String contentType =
          lower.endsWith(".png")
              ? "image/png"
              : lower.endsWith(".webp") ? "image/webp" : "image/jpeg";
      return Optional.of(new StoredImage(contentType, bytes));
    } catch (IOException ex) {
      return Optional.empty();
    }
  }
}
