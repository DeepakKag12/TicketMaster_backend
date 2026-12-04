package com.showpass.infrastructure.search;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Optional;

/** Opaque URL-safe Base64 keyset cursor encoder/decoder for offset pagination. */
public final class CursorCodec {

  private CursorCodec() {}

  public static String encodeOffset(int offset) {
    return Base64.getUrlEncoder()
        .withoutPadding()
        .encodeToString(("off:" + offset).getBytes(StandardCharsets.UTF_8));
  }

  public static int decodeOffset(String cursor) {
    if (cursor == null || cursor.isBlank()) {
      return 0;
    }
    try {
      String decoded =
          new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
      if (decoded.startsWith("off:")) {
        return Math.max(0, Integer.parseInt(decoded.substring(4)));
      }
      return 0;
    } catch (IllegalArgumentException ex) {
      return Optional.<Integer>empty().orElse(0);
    }
  }
}
