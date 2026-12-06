package com.showpass.infrastructure.seed;

import static com.showpass.infrastructure.seed.VenueLayoutGenerator.stableId;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.application.service.CatalogCacheInvalidator;
import com.showpass.domain.model.EventCategory;
import com.showpass.domain.model.EventStatus;
import com.showpass.domain.model.Role;
import com.showpass.domain.model.SectionKind;
import com.showpass.domain.model.ShowSeatStatus;
import com.showpass.domain.model.ShowtimeStatus;
import com.showpass.domain.port.PasswordHasher;
import com.showpass.infrastructure.config.ShowPassProperties;
import com.showpass.infrastructure.seed.VenueLayoutGenerator.VenueArchetype;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Idempotent database seeder activated strictly under the 'seed' Spring profile. Populates Indian
 * cities, venues with seat grids, attractions, 72 catalog events, showtimes, materialized
 * show_seats, and demo role accounts.
 */
@Component
@Profile("seed")
public class CatalogSeeder implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(CatalogSeeder.class);

  private final JdbcTemplate jdbc;
  private final PasswordHasher passwordHasher;
  private final ShowPassProperties properties;
  private final ObjectMapper objectMapper;
  private final ConfigurableApplicationContext context;
  private final TransactionTemplate transactionTemplate;
  private final ObjectProvider<CatalogCacheInvalidator> cacheInvalidatorProvider;
  private final boolean exitAfterRun;

  public CatalogSeeder(
      JdbcTemplate jdbc,
      PasswordHasher passwordHasher,
      ShowPassProperties properties,
      ObjectMapper objectMapper,
      ConfigurableApplicationContext context,
      TransactionTemplate transactionTemplate,
      ObjectProvider<CatalogCacheInvalidator> cacheInvalidatorProvider,
      @Value("${showpass.seed.exit-after-run:false}") boolean exitAfterRun) {
    this.jdbc = jdbc;
    this.passwordHasher = passwordHasher;
    this.properties = properties;
    this.objectMapper = objectMapper;
    this.context = context;
    this.transactionTemplate = transactionTemplate;
    this.cacheInvalidatorProvider = cacheInvalidatorProvider;
    this.exitAfterRun = exitAfterRun;
  }

  @Override
  public void run(ApplicationArguments args) {
    log.info("Starting idempotent ShowPass catalog seeder...");
    transactionTemplate.executeWithoutResult(
        status -> {
          Map<String, UUID> cities = seedCities();
          UUID organizerId = seedDemoUsers(cities.get("mumbai"));
          List<SeededVenue> venues = seedVenues(cities);
          List<UUID> attractionIds = seedAttractions();
          seedEventsAndShowtimes(organizerId, venues, attractionIds);
          seedPromoCodes();
        });
    cacheInvalidatorProvider.ifAvailable(CatalogCacheInvalidator::evictAllCatalogCaches);
    log.info("ShowPass catalog seeding complete.");

    if (exitAfterRun) {
      int code = SpringApplication.exit(context, () -> 0);
      System.exit(code);
    }
  }

  private Map<String, UUID> seedCities() {
    record CityRow(
        String slug, String name, String state, double lat, double lon, boolean popular, int ord) {}
    List<CityRow> rows =
        List.of(
            new CityRow("mumbai", "Mumbai", "Maharashtra", 19.0760, 72.8777, true, 1),
            new CityRow("delhi-ncr", "Delhi NCR", "Delhi", 28.6139, 77.2090, true, 2),
            new CityRow("bengaluru", "Bengaluru", "Karnataka", 12.9716, 77.5946, true, 3),
            new CityRow("hyderabad", "Hyderabad", "Telangana", 17.3850, 78.4867, true, 4),
            new CityRow("chennai", "Chennai", "Tamil Nadu", 13.0827, 80.2707, true, 5),
            new CityRow("kolkata", "Kolkata", "West Bengal", 22.5726, 88.3639, true, 6),
            new CityRow("pune", "Pune", "Maharashtra", 18.5204, 73.8567, true, 7),
            new CityRow("raipur", "Raipur", "Chhattisgarh", 21.2514, 81.6296, false, 8),
            new CityRow("ahmedabad", "Ahmedabad", "Gujarat", 23.0225, 72.5714, false, 9),
            new CityRow("jaipur", "Jaipur", "Rajasthan", 26.9124, 75.7873, false, 10));

    Map<String, UUID> map = new java.util.LinkedHashMap<>();
    for (CityRow row : rows) {
      UUID id = stableId("city:" + row.slug());
      jdbc.update(
          """
          INSERT INTO cities (id, name, slug, state, country_code, latitude, longitude, is_popular, display_order)
          VALUES (?, ?, ?, ?, 'IN', ?, ?, ?, ?)
          ON CONFLICT (slug) DO NOTHING
          """,
          id,
          row.name(),
          row.slug(),
          row.state(),
          row.lat(),
          row.lon(),
          row.popular(),
          row.ord());
      map.put(
          row.slug(),
          jdbc.queryForObject("SELECT id FROM cities WHERE slug = ?", UUID.class, row.slug()));
    }
    return map;
  }

  private UUID seedDemoUsers(UUID mumbaiId) {
    String encoded = passwordHasher.hash(properties.integrations().demoPassword());
    insertDemoUser("user@showpass.dev", "Aarav Sharma", Role.USER, mumbaiId, encoded);
    UUID organizerId =
        insertDemoUser(
            "organizer@showpass.dev", "Priya Nair Events", Role.ORGANIZER, mumbaiId, encoded);
    insertDemoUser("scanner@showpass.dev", "Rohan Gate Staff", Role.SCANNER, mumbaiId, encoded);
    insertDemoUser("admin@showpass.dev", "ShowPass Platform Admin", Role.ADMIN, mumbaiId, encoded);
    jdbc.update(
        """
        INSERT INTO organizer_profiles (user_id, display_name, support_email, gstin, verification_status)
        VALUES (?, 'Priya Nair Events', 'priya@showpass.dev', '27AABCP1234F1Z5', 'APPROVED')
        ON CONFLICT (user_id) DO NOTHING
        """,
        organizerId);
    return organizerId;
  }

  private void seedPromoCodes() {
    Instant now = Instant.now();
    Instant future = now.plus(365, ChronoUnit.DAYS);
    Instant pastStart = now.minus(60, ChronoUnit.DAYS);
    Instant pastEnd = now.minus(1, ChronoUnit.DAYS);

    upsertPromo(
        "WELCOME10",
        "10% off up to ₹500 on orders ₹1,000+",
        "PERCENT",
        1000L,
        50000L,
        100000L,
        null,
        2,
        pastStart,
        future);
    upsertPromo(
        "EARLYBIRD",
        "Flat ₹300 off on orders ₹1,500+",
        "FLAT",
        30000L,
        null,
        150000L,
        500,
        2,
        pastStart,
        future);
    upsertPromo(
        "SHOWPASS500",
        "Flat ₹500 off on orders ₹3,000+",
        "FLAT",
        50000L,
        null,
        300000L,
        200,
        1,
        pastStart,
        future);
    upsertPromo(
        "EXPIRED20",
        "Expired 20% off promo",
        "PERCENT",
        2000L,
        50000L,
        100000L,
        100,
        1,
        pastStart,
        pastEnd);
  }

  private void upsertPromo(
      String code,
      String description,
      String discountType,
      long discountValue,
      Long maxDiscountMinor,
      long minOrderMinor,
      Integer maxTotalUses,
      int maxUsesPerUser,
      Instant validFrom,
      Instant validUntil) {
    jdbc.update(
        """
        INSERT INTO promo_codes (
            id, code, description, discount_type, discount_value, max_discount_minor,
            min_order_minor, max_total_uses, max_uses_per_user, valid_from, valid_until, active)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, TRUE)
        ON CONFLICT (code) DO NOTHING
        """,
        stableId("promo:" + code),
        code,
        description,
        discountType,
        discountValue,
        maxDiscountMinor,
        minOrderMinor,
        maxTotalUses,
        maxUsesPerUser,
        Timestamp.from(validFrom),
        Timestamp.from(validUntil));
  }

  private UUID insertDemoUser(
      String email, String fullName, Role role, UUID cityId, String passwordHash) {
    UUID id = stableId("user:" + email);
    jdbc.update(
        """
        INSERT INTO users (id, full_name, email, password_hash, role, saved_city_id)
        VALUES (?, ?, ?, ?, ?, ?)
        ON CONFLICT (LOWER(email)) DO NOTHING
        """,
        id,
        fullName,
        email,
        passwordHash,
        role.name(),
        cityId);
    return jdbc.queryForObject(
        "SELECT id FROM users WHERE LOWER(email) = LOWER(?)", UUID.class, email);
  }

  private record SeededVenue(
      UUID id, String slug, String citySlug, VenueLayoutGenerator.LayoutResult layout) {}

  private List<SeededVenue> seedVenues(Map<String, UUID> cities) {
    record VenueSpec(
        String slug,
        String citySlug,
        String name,
        String address,
        double lat,
        double lon,
        VenueArchetype archetype) {}

    List<VenueSpec> specs =
        List.of(
            new VenueSpec(
                "dy-patil-stadium-mumbai",
                "mumbai",
                "DY Patil Stadium",
                "Sector 7, Nerul, Navi Mumbai, Maharashtra 400706",
                19.0428,
                73.0266,
                VenueArchetype.STADIUM),
            new VenueSpec(
                "jio-world-garden-mumbai",
                "mumbai",
                "Jio World Garden",
                "G Block BKC, Bandra East, Mumbai 400051",
                19.0652,
                72.8669,
                VenueArchetype.GA_GROUND),
            new VenueSpec(
                "ncpa-tata-theatre-mumbai",
                "mumbai",
                "NCPA Tata Theatre",
                "NCPA Marg, Nariman Point, Mumbai 400021",
                18.9255,
                72.8206,
                VenueArchetype.THEATRE),
            new VenueSpec(
                "jln-stadium-delhi",
                "delhi-ncr",
                "Jawaharlal Nehru Stadium",
                "Pragati Vihar, New Delhi 110003",
                28.5828,
                77.2344,
                VenueArchetype.STADIUM),
            new VenueSpec(
                "ig-indoor-arena-delhi",
                "delhi-ncr",
                "Indira Gandhi Indoor Arena",
                "IP Estate, ITO, New Delhi 110002",
                28.6341,
                77.2485,
                VenueArchetype.ARENA),
            new VenueSpec(
                "siri-fort-auditorium-delhi",
                "delhi-ncr",
                "Siri Fort Auditorium",
                "August Kranti Marg, New Delhi 110049",
                28.5529,
                77.2156,
                VenueArchetype.THEATRE),
            new VenueSpec(
                "chinnaswamy-stadium-bengaluru",
                "bengaluru",
                "M. Chinnaswamy Stadium",
                "Mahatma Gandhi Rd, Shivaji Nagar, Bengaluru 560001",
                12.9788,
                77.5996,
                VenueArchetype.STADIUM),
            new VenueSpec(
                "jayamahal-palace-grounds-bengaluru",
                "bengaluru",
                "Jayamahal Palace Grounds",
                "Jayamahal Main Rd, Vasanth Nagar, Bengaluru 560006",
                12.9985,
                77.5924,
                VenueArchetype.GA_GROUND),
            new VenueSpec(
                "ranga-shankara-bengaluru",
                "bengaluru",
                "Ranga Shankara Theatre",
                "36/2, 8th Cross Rd, JP Nagar, Bengaluru 560078",
                12.9094,
                77.5861,
                VenueArchetype.THEATRE),
            new VenueSpec(
                "gachibowli-indoor-hyderabad",
                "hyderabad",
                "Gachibowli Indoor Arena",
                "Old Mumbai Hwy, Gachibowli, Hyderabad 500032",
                17.4487,
                78.3489,
                VenueArchetype.ARENA),
            new VenueSpec(
                "shilpakala-vedika-hyderabad",
                "hyderabad",
                "Shilpakala Vedika",
                "Hitech City Rd, Madhapur, Hyderabad 500081",
                17.4526,
                78.3806,
                VenueArchetype.THEATRE),
            new VenueSpec(
                "chepauk-stadium-chennai",
                "chennai",
                "MA Chidambaram Stadium",
                "Wallajah Rd, Chepauk, Chennai 600005",
                13.0628,
                80.2793,
                VenueArchetype.STADIUM),
            new VenueSpec(
                "music-academy-chennai",
                "chennai",
                "The Music Academy",
                "168 TTK Rd, Alwarpet, Chennai 600014",
                13.0419,
                80.2562,
                VenueArchetype.THEATRE),
            new VenueSpec(
                "biswa-bangla-kolkata",
                "kolkata",
                "Biswa Bangla Arena",
                "Major Arterial Rd, New Town, Kolkata 700156",
                22.5812,
                88.4671,
                VenueArchetype.ARENA),
            new VenueSpec(
                "mahalakshmi-lawns-pune",
                "pune",
                "Mahalakshmi Lawns",
                "100 Feet DP Rd, Kharadi, Pune 411014",
                18.5542,
                73.9275,
                VenueArchetype.GA_GROUND),
            new VenueSpec(
                "nava-raipur-stadium-raipur",
                "raipur",
                "Shaheed Veer Narayan Stadium",
                "Sector 3, Atal Nagar, Nava Raipur, Chhattisgarh 492101",
                21.2019,
                81.8256,
                VenueArchetype.STADIUM));

    List<SeededVenue> result = new ArrayList<>();
    for (VenueSpec spec : specs) {
      var layout = VenueLayoutGenerator.generate(spec.slug(), spec.archetype());
      UUID existingId =
          jdbc.query(
              "SELECT id FROM venues WHERE slug = ?",
              rs -> rs.next() ? UUID.fromString(rs.getString(1)) : null,
              spec.slug());
      if (existingId != null) {
        result.add(new SeededVenue(existingId, spec.slug(), spec.citySlug(), layout));
        continue;
      }

      UUID venueId = stableId("venue:" + spec.slug());
      jdbc.update(
          """
          INSERT INTO venues (id, city_id, name, slug, address, latitude, longitude, timezone, parking_info, accessibility_info, total_capacity, layout_metadata)
          VALUES (?, ?, ?, ?, ?, ?, ?, 'Asia/Kolkata', ?, ?, ?, ?::jsonb)
          """,
          venueId,
          cities.get(spec.citySlug()),
          spec.name(),
          spec.slug(),
          spec.address(),
          spec.lat(),
          spec.lon(),
          "Valet & multi-level paid parking available 90 mins prior to gate opening.",
          "Step-free entry ramps, elevators, and dedicated Row A wheelchair bays.",
          layout.totalCapacity(),
          toJson(layout.metadata()));

      for (var section : layout.sections()) {
        jdbc.update(
            """
            INSERT INTO venue_sections (id, venue_id, name, tier_type, base_price_minor_units, currency, color_hex, display_order, kind, ga_capacity)
            VALUES (?, ?, ?, ?, ?, 'INR', ?, ?, ?, ?)
            """,
            section.id(),
            venueId,
            section.name(),
            section.tierType().name(),
            section.basePriceMinorUnits(),
            section.colorHex(),
            section.displayOrder(),
            section.kind().name(),
            section.gaCapacity());

        if (!section.seats().isEmpty()) {
          jdbc.batchUpdate(
              """
              INSERT INTO seats (id, section_id, row_label, seat_number, seat_type, grid_x, grid_y)
              VALUES (?, ?, ?, ?, ?, ?, ?)
              """,
              section.seats(),
              500,
              (ps, seat) -> {
                ps.setObject(1, seat.id());
                ps.setObject(2, seat.sectionId());
                ps.setString(3, seat.rowLabel());
                ps.setString(4, seat.seatNumber());
                ps.setString(5, seat.seatType().name());
                ps.setInt(6, seat.gridX());
                ps.setInt(7, seat.gridY());
              });
        }
      }
      result.add(new SeededVenue(venueId, spec.slug(), spec.citySlug(), layout));
    }
    return result;
  }

  private List<UUID> seedAttractions() {
    record AttractionSpec(String slug, String name, String genre, String bio) {}
    List<AttractionSpec> specs =
        List.of(
            new AttractionSpec(
                "coldplay",
                "Coldplay",
                "Pop Rock",
                "British stadium rock band bringing Music of the Spheres to India."),
            new AttractionSpec(
                "arijit-singh",
                "Arijit Singh",
                "Bollywood Live",
                "Acclaimed Indian playback vocalist performing orchestral arena sets."),
            new AttractionSpec(
                "diljit-dosanjh",
                "Diljit Dosanjh",
                "Punjabi Pop",
                "Global Punjabi music icon headlining arena stadium nights."),
            new AttractionSpec(
                "prateek-kuhad",
                "Prateek Kuhad",
                "Indie Folk",
                "Intimate acoustic and indie-pop singer-songwriter."),
            new AttractionSpec(
                "anuv-jain",
                "Anuv Jain",
                "Indie Acoustic",
                "Storyteller and indie acoustic performer."),
            new AttractionSpec(
                "ritviz", "Ritviz", "Electronic", "Electronic bass and classical fusion producer."),
            new AttractionSpec(
                "divine", "DIVINE", "Hip-Hop", "Pioneer of Mumbai street hip-hop and gully rap."),
            new AttractionSpec(
                "shreya-ghoshal",
                "Shreya Ghoshal",
                "Classical & Film",
                "National award-winning vocalist live with full symphony."),
            new AttractionSpec(
                "nucleya",
                "Nucleya",
                "Bass Electronic",
                "High-energy electronic festival headliner."),
            new AttractionSpec(
                "sunburn-collective",
                "Sunburn Collective",
                "EDM Festival",
                "Curated electronic dance music showcase."),
            new AttractionSpec(
                "mumbai-challengers",
                "Mumbai Challengers",
                "T20 Cricket",
                "Five-time premier T20 cricket franchise."),
            new AttractionSpec(
                "bengaluru-royals",
                "Bengaluru Royals",
                "T20 Cricket",
                "Explosive batting lineup from Chinnaswamy."),
            new AttractionSpec(
                "chennai-kings", "Chennai Kings", "T20 Cricket", "Chepauk fortress T20 champions."),
            new AttractionSpec(
                "delhi-capitals-xi",
                "Delhi Capitals XI",
                "T20 Cricket",
                "New Delhi premier T20 cricket squad."),
            new AttractionSpec(
                "hyderabad-sunrisers",
                "Hyderabad Sunrisers",
                "T20 Cricket",
                "Fast-bowling powerhouse from Hyderabad."),
            new AttractionSpec(
                "kolkata-knights",
                "Kolkata Knights",
                "T20 Cricket",
                "Eden & New Town T20 contenders."),
            new AttractionSpec(
                "zakir-khan",
                "Zakir Khan",
                "Stand-Up Comedy",
                "Beloved Hindi storyteller and stand-up comic."),
            new AttractionSpec(
                "biswa-kalyan-rath",
                "Biswa Kalyan Rath",
                "Stand-Up Comedy",
                "Sharp observational humor and comedy specials."),
            new AttractionSpec(
                "urooj-ashfaq",
                "Urooj Ashfaq",
                "Stand-Up Comedy",
                "Award-winning stand-up comedian and writer."),
            new AttractionSpec(
                "samay-raina",
                "Samay Raina",
                "Comedy & Chess",
                "Crowd-work comedy and live chess entertainment."),
            new AttractionSpec(
                "kenny-sebastian",
                "Kenny Sebastian",
                "Musical Comedy",
                "Observational comedy blended with live guitar."),
            new AttractionSpec(
                "prithvi-repertory",
                "Prithvi Repertory",
                "Drama",
                "Classic contemporary Indian stage productions."),
            new AttractionSpec(
                "rangbaaz-collective",
                "Rangbaaz Collective",
                "Musical Theatre",
                "Ensemble theatre collective staging original plays."),
            new AttractionSpec(
                "akvarious-ensemble",
                "Akvarious Ensemble",
                "Contemporary Play",
                "Acclaimed repertory touring Indian auditoriums."),
            new AttractionSpec(
                "indie-cinema-guild",
                "Indie Cinema Guild",
                "Cinema Showcase",
                "Curated director Q&A and IMAX-grade screenings."),
            new AttractionSpec(
                "craft-studio-india",
                "Craft Studio India",
                "Hands-On Workshop",
                "Interactive pottery, mixology, and design labs."));

    List<UUID> ids = new ArrayList<>(specs.size());
    for (AttractionSpec spec : specs) {
      UUID id = stableId("attraction:" + spec.slug());
      String poster = posterUrl("attraction-" + spec.slug(), spec.name(), spec.genre());
      jdbc.update(
          """
          INSERT INTO attractions (id, name, slug, bio, primary_genre, image_url, banner_url, social_links)
          VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb)
          ON CONFLICT (slug) DO NOTHING
          """,
          id,
          spec.name(),
          spec.slug(),
          spec.bio(),
          spec.genre(),
          poster,
          poster,
          toJson(Map.of("instagram", "https://instagram.com/" + spec.slug())));
      ids.add(
          jdbc.queryForObject(
              "SELECT id FROM attractions WHERE slug = ?", UUID.class, spec.slug()));
    }
    return ids;
  }

  private void seedEventsAndShowtimes(
      UUID organizerId, List<SeededVenue> venues, List<UUID> attractions) {
    Integer existingCount = jdbc.queryForObject("SELECT COUNT(*) FROM events", Integer.class);
    if (existingCount != null && existingCount >= 72) {
      log.info(
          "Catalog already contains {} events; skipping duplicate event seeding.", existingCount);
      return;
    }

    Instant now = Instant.now().truncatedTo(ChronoUnit.HOURS);
    EventCategory[] categories = EventCategory.values();
    String[] languages = {
      "English", "Hindi", "Punjabi", "Tamil", "Kannada", "Telugu", "Bengali", "Marathi"
    };
    String[] genres = {
      "Pop Rock",
      "Bollywood Live",
      "T20 Cricket",
      "Stand-Up Comedy",
      "Musical Theatre",
      "IMAX Feature",
      "Workshop"
    };

    List<String> flagshipTitles =
        List.of(
            "Coldplay — Music of the Spheres India Tour",
            "Arijit Singh Live in Symphony",
            "Diljit Dosanjh — Dil-Luminati Stadium Night",
            "Indian T20 Clash: Mumbai Challengers vs Bengaluru Royals",
            "Zakir Khan — Papa Yaar Stand-Up Special",
            "Prateek Kuhad — Silhouettes Acoustic Tour",
            "Chennai Kings vs Kolkata Knights T20",
            "Biswa Kalyan Rath — Mood Kharab Live",
            "Mughal-e-Azam: The Grand Musical",
            "DIVINE — Gully Fest Live",
            "Dune: Part Two — IMAX 70mm Encore",
            "Artisanal Pour-Over & Latte Art Studio");

    for (int i = 0; i < 72; i++) {
      EventCategory category =
          switch (i) {
            case 0, 1, 2, 5, 9 -> EventCategory.CONCERTS;
            case 3, 6 -> EventCategory.SPORTS;
            case 4, 7 -> EventCategory.COMEDY;
            case 8 -> EventCategory.THEATRE;
            case 10 -> EventCategory.MOVIES;
            case 11 -> EventCategory.WORKSHOPS;
            default -> categories[i % categories.length];
          };

      String title =
          i < flagshipTitles.size()
              ? flagshipTitles.get(i)
              : switch (category) {
                case CONCERTS -> "Live Symphony & Indie Night Vol. " + (i + 1);
                case SPORTS -> "Premier T20 League Matchday #" + (i + 1);
                case COMEDY -> "Late Night Laugh Riot: Edition " + (i + 1);
                case THEATRE -> "Stage Spotlight: Act " + (i + 1);
                case WORKSHOPS -> "Creative Masterclass Series #" + (i + 1);
                case MOVIES -> "Director's Cut Screening: Feature #" + (i + 1);
              };

      String slug = slugify(title) + "-" + (i + 1);
      UUID eventId = stableId("event:" + slug);
      EventStatus status =
          switch (i) {
            case 18, 29, 44 -> EventStatus.SOLD_OUT;
            case 33 -> EventStatus.CANCELLED;
            case 41 -> EventStatus.POSTPONED;
            case 52 -> EventStatus.RESCHEDULED;
            case 14, 24 -> EventStatus.OFF_SALE;
            default -> EventStatus.ON_SALE;
          };

      boolean highDemand = (i < 6) || (i % 9 == 0);
      String language = (i == 0 || i == 10) ? "English" : languages[i % languages.length];
      String genre = genres[category.ordinal() % genres.length];
      Instant onSaleAt =
          status == EventStatus.OFF_SALE
              ? now.plus(3, ChronoUnit.DAYS)
              : now.minus(7, ChronoUnit.DAYS);
      String poster = posterUrl(slug, title, category.name());
      int popularity = 1000 - (i * 11);

      jdbc.update(
          """
          INSERT INTO events (
            id, organizer_id, title, slug, description, category, genre, language, duration_mins,
            age_rating, poster_url, banner_url, tags, is_high_demand, ticket_limit_per_order,
            info, please_note, accessibility_info, popularity_score, on_sale_at, status
          )
          VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ? )
          ON CONFLICT (slug) DO NOTHING
          """,
          eventId,
          organizerId,
          title,
          slug,
          "Experience "
              + title
              + " live with curated acoustic staging, verified entry QR passes, and interactive"
              + " ShowPass seating.",
          category.name(),
          genre,
          language,
          category == EventCategory.SPORTS ? 210 : 135,
          category == EventCategory.COMEDY ? "18+" : "All Ages",
          poster,
          poster,
          new String[] {category.name().toLowerCase(), genre.toLowerCase(), language.toLowerCase()},
          highDemand,
          highDemand ? 4 : 6,
          "Gates open 90 minutes prior to show start. Digital rotating QR tickets activate 24 hours before entry.",
          "Outside food, professional DSLR cameras, and power banks are not permitted inside the main bowl.",
          "Dedicated Row A accessible seating and companion passes available across all primary tiers.",
          popularity,
          Timestamp.from(onSaleAt),
          status.name());

      UUID primaryAttraction =
          switch (i) {
            case 0 -> attractions.get(0); // Coldplay
            case 1 -> attractions.get(1); // Arijit
            case 2 -> attractions.get(2); // Diljit
            case 3 -> attractions.get(10); // Mumbai Challengers
            case 4 -> attractions.get(16); // Zakir Khan
            default -> attractions.get(i % attractions.size());
          };
      jdbc.update(
          "INSERT INTO event_attractions (event_id, attraction_id, billing_order) VALUES (?, ?, 1) ON CONFLICT DO NOTHING",
          eventId,
          primaryAttraction);
      if (i == 3 || i == 6) {
        jdbc.update(
            "INSERT INTO event_attractions (event_id, attraction_id, billing_order) VALUES (?, ?, 2) ON CONFLICT DO NOTHING",
            eventId,
            attractions.get(11));
      }

      // Create 2 showtimes per event (different days/venues for realistic grouping)
      for (int s = 0; s < 2; s++) {
        SeededVenue venue = venues.get((i + s * 3) % venues.size());
        Instant startTime =
            now.plus(1L + (i % 14) + (s * 2L), ChronoUnit.DAYS).plus(18, ChronoUnit.HOURS);
        Instant endTime = startTime.plus(150, ChronoUnit.MINUTES);
        UUID showtimeId = stableId("showtime:" + slug + ":" + s);
        ShowtimeStatus stStatus =
            status == EventStatus.SOLD_OUT
                ? ShowtimeStatus.SOLD_OUT
                : (status == EventStatus.CANCELLED
                    ? ShowtimeStatus.CANCELLED
                    : (status == EventStatus.POSTPONED
                        ? ShowtimeStatus.POSTPONED
                        : ShowtimeStatus.ON_SALE));

        int gaCap =
            venue.layout().sections().stream()
                .filter(sec -> sec.kind() == SectionKind.GENERAL_ADMISSION)
                .mapToInt(VenueLayoutGenerator.SectionSeed::gaCapacity)
                .sum();

        jdbc.update(
            """
            INSERT INTO showtimes (id, event_id, venue_id, start_time, end_time, booking_opens_at, dynamic_pricing_enabled, status, ga_available_count)
            VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT (id) DO NOTHING
            """,
            showtimeId,
            eventId,
            venue.id(),
            Timestamp.from(startTime),
            Timestamp.from(endTime),
            Timestamp.from(onSaleAt),
            highDemand,
            stStatus.name(),
            stStatus == ShowtimeStatus.SOLD_OUT ? 0 : gaCap);

        materializeShowSeats(showtimeId, venue, stStatus, i);
      }
    }
  }

  private void materializeShowSeats(
      UUID showtimeId, SeededVenue venue, ShowtimeStatus stStatus, int eventIndex) {
    List<Object[]> batch = new ArrayList<>();
    for (var section : venue.layout().sections()) {
      for (int idx = 0; idx < section.seats().size(); idx++) {
        var seat = section.seats().get(idx);
        ShowSeatStatus seatStatus;
        if (stStatus == ShowtimeStatus.SOLD_OUT) {
          seatStatus = ShowSeatStatus.BOOKED;
        } else if (eventIndex % 3 == 0 && idx % 4 != 0) {
          // ~75% booked to trigger Orange "Filling fast" status pill on selected showtimes
          seatStatus = ShowSeatStatus.BOOKED;
        } else if (idx % 11 == 0) {
          seatStatus = ShowSeatStatus.BOOKED;
        } else {
          seatStatus = ShowSeatStatus.AVAILABLE;
        }
        batch.add(
            new Object[] {
              stableId("showseat:" + showtimeId + ":" + seat.id()),
              showtimeId,
              seat.id(),
              seatStatus.name(),
              section.basePriceMinorUnits()
            });
      }
    }

    jdbc.batchUpdate(
        """
        INSERT INTO show_seats (id, showtime_id, seat_id, status, current_price_minor_units, currency, version)
        VALUES (?, ?, ?, ?, ?, 'INR', 0)
        ON CONFLICT (showtime_id, seat_id) DO NOTHING
        """,
        batch);

    List<Object[]> gaBatch = new ArrayList<>();
    for (var section : venue.layout().sections()) {
      if (section.kind() == SectionKind.GENERAL_ADMISSION && section.gaCapacity() != null) {
        int soldOrHeld = stStatus == ShowtimeStatus.SOLD_OUT ? section.gaCapacity() : 0;
        gaBatch.add(new Object[] {showtimeId, section.id(), section.gaCapacity(), soldOrHeld});
      }
    }
    if (!gaBatch.isEmpty()) {
      jdbc.batchUpdate(
          """
          INSERT INTO showtime_ga_inventory (showtime_id, section_id, capacity, sold_or_held, version)
          VALUES (?, ?, ?, ?, 0)
          ON CONFLICT (showtime_id, section_id) DO NOTHING
          """,
          gaBatch);
    }
  }

  private String posterUrl(String slug, String title, String category) {
    String cat = category == null ? "" : category.toUpperCase();
    List<String> pool;
    if (cat.contains("SPORT") || cat.contains("CRICKET") || cat.contains("FOOTBALL")) {
      pool =
          List.of(
              "https://images.unsplash.com/photo-1540747913346-19e32dc3e97e?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1531415074968-036ba1b575da?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1574629810360-7efbbe195018?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1461896836934-ffe607ba8211?auto=format&fit=crop&w=1000&q=80");
    } else if (cat.contains("COMEDY")) {
      pool =
          List.of(
              "https://images.unsplash.com/photo-1585699324551-f6c309eedeca?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1527224857830-43a7acc85260?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1516280440614-37939bbacd81?auto=format&fit=crop&w=1000&q=80");
    } else if (cat.contains("THEATRE") || cat.contains("PLAY") || cat.contains("OPERA")) {
      pool =
          List.of(
              "https://images.unsplash.com/photo-1503095396549-807759245b35?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1507676184212-d03ab07a01bf?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1514306191717-452ec28c7814?auto=format&fit=crop&w=1000&q=80");
    } else if (cat.contains("MOVIE") || cat.contains("IMAX") || cat.contains("CINEMA")) {
      pool =
          List.of(
              "https://images.unsplash.com/photo-1489599849927-2ee91cede3ba?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1517604931442-7e0c8ed2963c?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1536440136628-849c177e76a1?auto=format&fit=crop&w=1000&q=80");
    } else if (cat.contains("WORKSHOP") || cat.contains("POTTERY") || cat.contains("ART")) {
      pool =
          List.of(
              "https://images.unsplash.com/photo-1513364776144-60967b0f800f?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1452860606245-08befc0ff44b?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1556910103-1c02745aae4d?auto=format&fit=crop&w=1000&q=80");
    } else {
      // Concerts, Music Festivals, Live Tours
      pool =
          List.of(
              "https://images.unsplash.com/photo-1501281668745-f7f57925c3b4?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1470229722913-7c0e2dbbafd3?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1459749411175-04bf5292ceea?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1514525253161-7a46d19cd819?auto=format&fit=crop&w=1000&q=80",
              "https://images.unsplash.com/photo-1493225457124-a3eb161ffa5f?auto=format&fit=crop&w=1000&q=80");
    }
    int idx = Math.floorMod(slug.hashCode(), pool.size());
    return pool.get(idx);
  }

  private String slugify(String title) {
    return title.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
  }

  private String toJson(Object obj) {
    try {
      return objectMapper.writeValueAsString(obj);
    } catch (JsonProcessingException ex) {
      throw new IllegalStateException("Failed serializing seed JSONB", ex);
    }
  }
}
