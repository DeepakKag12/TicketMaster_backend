package com.showpass.interfaces.rest.controller;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class PosterAssetControllerTest {

  private final PosterAssetController controller = new PosterAssetController();

  @Test
  void posterGeneratesValidSvgEvenWithSpecialCharactersAndPercentSigns() {
    ResponseEntity<byte[]> response =
        controller.poster("concert-coldplay-1", "100% Live & Direct <India>", "CONCERTS");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getHeaders().getContentType()).isNotNull();
    assertThat(response.getHeaders().getContentType().toString()).contains("image/svg+xml");

    String body = new String(response.getBody(), StandardCharsets.UTF_8);
    assertThat(body).startsWith("<svg").contains("100% Live &amp; Direct &lt;India&gt;");
  }
}
