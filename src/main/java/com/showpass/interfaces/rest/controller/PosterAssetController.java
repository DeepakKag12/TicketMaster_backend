package com.showpass.interfaces.rest.controller;

import java.nio.charset.StandardCharsets;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Generates deterministic, license-free original gradient SVG poster artwork per event slug. */
@RestController
@RequestMapping("/api/v1/assets/posters")
public class PosterAssetController {

  private static final String[][] PALETTES = {
    {"#1e1b4b", "#4f46e5", "#38bdf8"},
    {"#0f172a", "#0284c7", "#34d399"},
    {"#311042", "#7c3aed", "#fb7185"},
    {"#172554", "#2563eb", "#f59e0b"},
    {"#064e3b", "#059669", "#a3e635"},
    {"#3b0764", "#9333ea", "#22d3ee"}
  };

  private static final String SVG_TEMPLATE =
      """
      <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 600 800" width="600" height="800">
        <defs>
          <linearGradient id="bg" x1="0%" y1="0%" x2="100%" y2="100%">
            <stop offset="0%" stop-color="{{C0}}"/>
            <stop offset="55%" stop-color="{{C1}}"/>
            <stop offset="100%" stop-color="{{C2}}"/>
          </linearGradient>
        </defs>
        <rect width="600" height="800" fill="url(#bg)"/>
        <circle cx="480" cy="140" r="150" fill="rgba(255,255,255,0.09)"/>
        <circle cx="110" cy="640" r="190" fill="rgba(255,255,255,0.07)"/>
        <rect x="44" y="48" width="160" height="36" rx="18" fill="rgba(15,23,42,0.55)"/>
        <text x="124" y="72" text-anchor="middle" font-family="Inter,Arial,sans-serif" font-size="14" font-weight="700" fill="#f8fafc" letter-spacing="1.5">{{CAT}}</text>
        <rect x="44" y="610" width="512" height="142" rx="18" fill="rgba(15,23,42,0.72)"/>
        <text x="72" y="668" font-family="Inter,Arial,sans-serif" font-size="28" font-weight="700" fill="#ffffff">{{TITLE}}</text>
        <text x="72" y="712" font-family="Inter,Arial,sans-serif" font-size="16" font-weight="500" fill="#cbd5e1">SHOWPASS ORIGINAL PASS</text>
      </svg>
      """;

  @GetMapping(value = "/{slug}.svg", produces = "image/svg+xml")
  public ResponseEntity<byte[]> poster(
      @PathVariable String slug,
      @RequestParam(defaultValue = "ShowPass Live") String title,
      @RequestParam(defaultValue = "EVENT") String category) {
    int idx = Math.floorMod(slug.hashCode(), PALETTES.length);
    String[] palette = PALETTES[idx];
    String safeTitle = escapeXml(truncate(title, 34));
    String safeCategory = escapeXml(truncate(category.toUpperCase(), 16));

    String svg =
        SVG_TEMPLATE
            .replace("{{C0}}", palette[0])
            .replace("{{C1}}", palette[1])
            .replace("{{C2}}", palette[2])
            .replace("{{CAT}}", safeCategory)
            .replace("{{TITLE}}", safeTitle);

    return ResponseEntity.ok()
        .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(7)).cachePublic())
        .contentType(MediaType.valueOf("image/svg+xml;charset=UTF-8"))
        .body(svg.getBytes(StandardCharsets.UTF_8));
  }

  private String truncate(String val, int max) {
    if (val == null) return "";
    return val.length() <= max ? val : val.substring(0, max - 1) + "…";
  }

  private String escapeXml(String input) {
    return input
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;");
  }
}
