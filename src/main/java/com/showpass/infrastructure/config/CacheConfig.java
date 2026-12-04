package com.showpass.infrastructure.config;

import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.model.CatalogModels.CityInfo;
import com.showpass.domain.model.CatalogModels.CursorPage;
import com.showpass.domain.model.CatalogModels.EventDetail;
import com.showpass.domain.model.CatalogModels.EventSummary;
import com.showpass.domain.model.CatalogModels.HomeFeed;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.Jackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;

/** Redis read-through cache configuration with explicit typed JSON serializers and TTLs. */
@Configuration
@EnableCaching
public class CacheConfig {

  @Bean
  public RedisCacheManager cacheManager(
      RedisConnectionFactory connectionFactory, ObjectMapper objectMapper) {
    ObjectMapper cacheMapper = objectMapper.copy();

    JavaType cityListType =
        cacheMapper.getTypeFactory().constructCollectionType(List.class, CityInfo.class);
    JavaType eventPageType =
        cacheMapper.getTypeFactory().constructParametricType(CursorPage.class, EventSummary.class);

    RedisCacheConfiguration baseConfig =
        RedisCacheConfiguration.defaultCacheConfig()
            .prefixCacheNameWith("showpass:cache:")
            .disableCachingNullValues();

    Map<String, RedisCacheConfiguration> perCacheConfigs =
        Map.of(
            "home-feed",
            baseConfig
                .entryTtl(Duration.ofMinutes(2))
                .serializeValuesWith(jsonPair(cacheMapper, HomeFeed.class)),
            "event-detail",
            baseConfig
                .entryTtl(Duration.ofMinutes(2))
                .serializeValuesWith(jsonPair(cacheMapper, EventDetail.class)),
            "events-list",
            baseConfig
                .entryTtl(Duration.ofSeconds(60))
                .serializeValuesWith(jsonPair(cacheMapper, eventPageType)),
            "cities-list",
            baseConfig
                .entryTtl(Duration.ofMinutes(15))
                .serializeValuesWith(jsonPair(cacheMapper, cityListType)));

    return RedisCacheManager.builder(connectionFactory)
        .cacheDefaults(baseConfig.entryTtl(Duration.ofMinutes(1)))
        .withInitialCacheConfigurations(perCacheConfigs)
        .build();
  }

  private <T> RedisSerializationContext.SerializationPair<T> jsonPair(
      ObjectMapper mapper, Class<T> targetClass) {
    return RedisSerializationContext.SerializationPair.fromSerializer(
        new Jackson2JsonRedisSerializer<>(mapper, targetClass));
  }

  private RedisSerializationContext.SerializationPair<Object> jsonPair(
      ObjectMapper mapper, JavaType javaType) {
    return RedisSerializationContext.SerializationPair.fromSerializer(
        new Jackson2JsonRedisSerializer<>(mapper, javaType));
  }
}
