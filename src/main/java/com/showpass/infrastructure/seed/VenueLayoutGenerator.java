package com.showpass.infrastructure.seed;

import com.showpass.domain.model.SeatTierType;
import com.showpass.domain.model.SeatType;
import com.showpass.domain.model.SectionKind;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Programmatically generates multi-section seat grids across stadium, arena, theatre, and GA. */
public final class VenueLayoutGenerator {

  public enum VenueArchetype {
    STADIUM,
    ARENA,
    THEATRE,
    GA_GROUND
  }

  public record SectionSeed(
      UUID id,
      String name,
      SeatTierType tierType,
      long basePriceMinorUnits,
      String colorHex,
      int displayOrder,
      SectionKind kind,
      Integer gaCapacity,
      List<SeatSeed> seats) {}

  public record SeatSeed(
      UUID id,
      UUID sectionId,
      String rowLabel,
      String seatNumber,
      SeatType seatType,
      int gridX,
      int gridY) {}

  public record LayoutResult(
      int totalCapacity, Map<String, Object> metadata, List<SectionSeed> sections) {}

  private VenueLayoutGenerator() {}

  public static LayoutResult generate(String venueSlug, VenueArchetype archetype) {
    List<SectionSeed> sections = new ArrayList<>();
    int yCursor = 1;

    switch (archetype) {
      case STADIUM -> {
        sections.add(
            buildGaSection(
                venueSlug, "Standing Fan Pit", SeatTierType.GENERAL, 249900L, "#10B981", 1, 600));
        sections.add(
            buildGridSection(
                venueSlug,
                "Pavilion VIP",
                SeatTierType.VIP,
                899900L,
                "#7C3AED",
                2,
                3,
                14,
                yCursor));
        yCursor += 4;
        sections.add(
            buildGridSection(
                venueSlug,
                "East Gold Stand",
                SeatTierType.GOLD,
                499900L,
                "#D97706",
                3,
                5,
                16,
                yCursor));
        yCursor += 6;
        sections.add(
            buildGridSection(
                venueSlug,
                "Upper Silver Bowl",
                SeatTierType.SILVER,
                299900L,
                "#0284C7",
                4,
                5,
                16,
                yCursor));
      }
      case ARENA -> {
        sections.add(
            buildGaSection(
                venueSlug, "Arena Floor GA", SeatTierType.GENERAL, 199900L, "#10B981", 1, 400));
        sections.add(
            buildGridSection(
                venueSlug,
                "Front Stage VIP",
                SeatTierType.VIP,
                649900L,
                "#7C3AED",
                2,
                3,
                12,
                yCursor));
        yCursor += 4;
        sections.add(
            buildGridSection(
                venueSlug,
                "Lower Bowl Gold",
                SeatTierType.GOLD,
                399900L,
                "#D97706",
                3,
                5,
                14,
                yCursor));
        yCursor += 6;
        sections.add(
            buildGridSection(
                venueSlug,
                "Balcony Tier",
                SeatTierType.BALCONY,
                149900L,
                "#4F46E5",
                4,
                4,
                14,
                yCursor));
      }
      case THEATRE -> {
        sections.add(
            buildGridSection(
                venueSlug,
                "Royal Orchestra",
                SeatTierType.VIP,
                249900L,
                "#7C3AED",
                1,
                3,
                12,
                yCursor));
        yCursor += 4;
        sections.add(
            buildGridSection(
                venueSlug,
                "Dress Circle",
                SeatTierType.GOLD,
                129900L,
                "#D97706",
                2,
                5,
                14,
                yCursor));
        yCursor += 6;
        sections.add(
            buildGridSection(
                venueSlug,
                "Upper Balcony",
                SeatTierType.BALCONY,
                79900L,
                "#4F46E5",
                3,
                4,
                14,
                yCursor));
      }
      case GA_GROUND -> {
        sections.add(
            buildGridSection(
                venueSlug,
                "VIP Lounge Deck",
                SeatTierType.VIP,
                549900L,
                "#7C3AED",
                1,
                3,
                12,
                yCursor));
        sections.add(
            buildGaSection(
                venueSlug, "General Lawn GA", SeatTierType.GENERAL, 149900L, "#10B981", 2, 1200));
        sections.add(
            buildGaSection(
                venueSlug, "Early Fan Zone GA", SeatTierType.SILVER, 229900L, "#0284C7", 3, 350));
      }
    }

    int totalCapacity =
        sections.stream()
            .mapToInt(
                s -> s.kind() == SectionKind.GENERAL_ADMISSION ? s.gaCapacity() : s.seats().size())
            .sum();

    Map<String, Object> metadata =
        Map.of(
            "archetype",
            archetype.name(),
            "stageLabel",
            archetype == VenueArchetype.STADIUM ? "CENTER PITCH / STAGE" : "MAIN STAGE",
            "aisleGapAfterCol",
            6);

    return new LayoutResult(totalCapacity, metadata, sections);
  }

  private static SectionSeed buildGaSection(
      String venueSlug,
      String name,
      SeatTierType tier,
      long priceMinor,
      String colorHex,
      int order,
      int capacity) {
    UUID sectionId = stableId("section:" + venueSlug + ":" + name);
    return new SectionSeed(
        sectionId,
        name,
        tier,
        priceMinor,
        colorHex,
        order,
        SectionKind.GENERAL_ADMISSION,
        capacity,
        List.of());
  }

  private static SectionSeed buildGridSection(
      String venueSlug,
      String name,
      SeatTierType tier,
      long priceMinor,
      String colorHex,
      int order,
      int rows,
      int cols,
      int startY) {
    UUID sectionId = stableId("section:" + venueSlug + ":" + name);
    List<SeatSeed> seats = new ArrayList<>(rows * cols);
    for (int r = 0; r < rows; r++) {
      String rowLabel = String.valueOf((char) ('A' + r));
      for (int c = 1; c <= cols; c++) {
        // Leave center aisle gap at x=7 by shifting gridX for cols > 6
        int gridX = c > 6 ? c + 1 : c;
        SeatType type;
        if (r == 0 && (c == 1 || c == cols)) {
          type = SeatType.WHEELCHAIR;
        } else if (c == 6 || c == 7) {
          type = SeatType.AISLE;
        } else if (tier == SeatTierType.VIP) {
          type = SeatType.VIP;
        } else {
          type = SeatType.REGULAR;
        }
        UUID seatId = stableId("seat:" + sectionId + ":" + rowLabel + "-" + c);
        seats.add(
            new SeatSeed(seatId, sectionId, rowLabel, String.valueOf(c), type, gridX, startY + r));
      }
    }
    return new SectionSeed(
        sectionId, name, tier, priceMinor, colorHex, order, SectionKind.RESERVED, null, seats);
  }

  public static UUID stableId(String key) {
    return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
  }
}
