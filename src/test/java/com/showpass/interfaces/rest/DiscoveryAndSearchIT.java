package com.showpass.interfaces.rest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.application.service.CatalogCacheInvalidator;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@ActiveProfiles({"test", "seed"})
class DiscoveryAndSearchIT {

  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

  @Container
  static final GenericContainer<?> REDIS =
      new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

  @DynamicPropertySource
  static void registerProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", REDIS::getHost);
    registry.add("spring.data.redis.port", () -> REDIS.getMappedPort(6379));
    registry.add("spring.flyway.url", POSTGRES::getJdbcUrl);
    registry.add("spring.flyway.user", POSTGRES::getUsername);
    registry.add("spring.flyway.password", POSTGRES::getPassword);
  }

  @Autowired private MockMvc mockMvc;
  @Autowired private ObjectMapper objectMapper;
  @Autowired private StringRedisTemplate redisTemplate;
  @Autowired private CatalogCacheInvalidator cacheInvalidator;

  @Test
  void typoSearchFindsColdplayAndFiltersSortPaginateCleanly() throws Exception {
    // 1. Typo "coldplya" still finds Coldplay in both grouped suggest and event search
    mockMvc
        .perform(get("/api/v1/search/suggest").param("q", "coldplya"))
        .andExpect(status().isOk())
        .andExpect(
            jsonPath(
                "$.events[*].label", hasItem(org.hamcrest.Matchers.containsString("Coldplay"))))
        .andExpect(jsonPath("$.attractions[*].label", hasItem("Coldplay")));

    mockMvc
        .perform(get("/api/v1/search/events").param("q", "coldplya"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].title", org.hamcrest.Matchers.containsString("Coldplay")));

    // 2. Multi-filter + sort + cursor pagination across /events
    MvcResult page1 =
        mockMvc
            .perform(
                get("/api/v1/events")
                    .param("category", "CONCERTS")
                    .param("sort", "price_asc")
                    .param("limit", "3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(3))
            .andExpect(jsonPath("$.page.hasMore").value(true))
            .andReturn();

    JsonNode p1Json = objectMapper.readTree(page1.getResponse().getContentAsString());
    String cursor = p1Json.get("page").get("nextCursor").asText();
    String firstSlug = p1Json.get("items").get(0).get("slug").asText();

    MvcResult page2 =
        mockMvc
            .perform(
                get("/api/v1/events")
                    .param("category", "CONCERTS")
                    .param("sort", "price_asc")
                    .param("cursor", cursor)
                    .param("limit", "3"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items.length()").value(3))
            .andReturn();

    JsonNode p2Json = objectMapper.readTree(page2.getResponse().getContentAsString());
    assertThat(p2Json.get("items").get(0).get("slug").asText()).isNotEqualTo(firstSlug);
  }

  @Test
  void redisReadThroughCachesHomeFeedAndEvictsCleanly() throws Exception {
    cacheInvalidator.evictAllCatalogCaches();
    Set<String> keysBefore = redisTemplate.keys("showpass:cache:home-feed*");
    assertThat(keysBefore).isEmpty();

    // First request -> cache miss -> writes Redis key
    mockMvc
        .perform(get("/api/v1/home").param("city", "mumbai"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.citySlug").value("mumbai"))
        .andExpect(jsonPath("$.hero.length()", greaterThanOrEqualTo(1)))
        .andExpect(jsonPath("$.shelves.length()", greaterThanOrEqualTo(3)));

    Set<String> keysAfterFirst = redisTemplate.keys("showpass:cache:home-feed*");
    assertThat(keysAfterFirst).isNotEmpty();

    // Second request -> served from Redis cache
    mockMvc
        .perform(get("/api/v1/home").param("city", "mumbai"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.cityName").value("Mumbai"));

    // Eviction hook clears Redis entry
    cacheInvalidator.evictAllCatalogCaches();
    assertThat(redisTemplate.keys("showpass:cache:home-feed*")).isEmpty();
  }

  @Test
  void eventAttractionVenuePagesAndPolymorphicFavoritesWorkEndToEnd() throws Exception {
    // Event detail with price range, ticket limit, attractions, showtimes grouped by venue
    mockMvc
        .perform(get("/api/v1/events/coldplay-music-of-the-spheres-india-tour-1"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.ticketLimitPerOrder").value(4))
        .andExpect(jsonPath("$.priceRange.currency").value("INR"))
        .andExpect(jsonPath("$.attractions[0].slug").value("coldplay"))
        .andExpect(jsonPath("$.showtimesByVenue.length()", greaterThanOrEqualTo(1)))
        .andExpect(jsonPath("$.relatedEvents.length()", greaterThanOrEqualTo(1)));

    // Attraction & venue pages
    MvcResult attractionRes =
        mockMvc
            .perform(get("/api/v1/attractions/coldplay"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Coldplay"))
            .andExpect(jsonPath("$.upcomingEvents.length()", greaterThanOrEqualTo(1)))
            .andReturn();
    String coldplayId =
        objectMapper.readTree(attractionRes.getResponse().getContentAsString()).get("id").asText();

    mockMvc
        .perform(get("/api/v1/venues/dy-patil-stadium-mumbai"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.name").value("DY Patil Stadium"))
        .andExpect(jsonPath("$.sections.length()", greaterThanOrEqualTo(3)));

    // Authenticate as seeded demo user and follow Coldplay
    MvcResult loginRes =
        mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        """
                        {"email":"user@showpass.dev","password":"TestDemo@12345"}
                        """))
            .andExpect(status().isOk())
            .andReturn();
    String token =
        objectMapper
            .readTree(loginRes.getResponse().getContentAsString())
            .get("accessToken")
            .asText();

    mockMvc
        .perform(
            put("/api/v1/favorites/ATTRACTION/" + coldplayId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.favorited").value(true))
        .andExpect(jsonPath("$.followerCount").value(1));

    mockMvc
        .perform(
            get("/api/v1/attractions/coldplay")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.following").value(true))
        .andExpect(jsonPath("$.followerCount").value(1));

    mockMvc
        .perform(get("/api/v1/favorites").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.items[0].slug").value("coldplay"));

    mockMvc
        .perform(
            delete("/api/v1/favorites/ATTRACTION/" + coldplayId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.favorited").value(false))
        .andExpect(jsonPath("$.followerCount").value(0));
  }
}
