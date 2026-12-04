package com.showpass.infrastructure.realtime;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.showpass.domain.model.SeatHoldModels.SeatDeltaBatch;
import com.showpass.domain.port.RealtimePublisher;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes seat deltas to Redis Pub/Sub `seat-events` and fans them out to local STOMP clients.
 */
@Component
public class RedisRealtimePublisher implements RealtimePublisher, MessageListener {

  public static final String CHANNEL_NAME = "seat-events";

  private static final Logger log = LoggerFactory.getLogger(RedisRealtimePublisher.class);

  private final StringRedisTemplate redisTemplate;
  private final SimpMessagingTemplate messagingTemplate;
  private final ObjectMapper objectMapper;

  public RedisRealtimePublisher(
      StringRedisTemplate redisTemplate,
      SimpMessagingTemplate messagingTemplate,
      ObjectMapper objectMapper) {
    this.redisTemplate = redisTemplate;
    this.messagingTemplate = messagingTemplate;
    this.objectMapper = objectMapper;
  }

  @Override
  public void publishSeatDelta(SeatDeltaBatch batch) {
    try {
      String json = objectMapper.writeValueAsString(batch);
      redisTemplate.convertAndSend(CHANNEL_NAME, json);
    } catch (Exception ex) {
      log.warn("Redis Pub/Sub unavailable; relaying seat delta locally: {}", ex.getMessage());
      forwardToStomp(batch);
    }
  }

  @Override
  public void onMessage(Message message, byte[] pattern) {
    String json = new String(message.getBody(), StandardCharsets.UTF_8);
    try {
      SeatDeltaBatch batch = objectMapper.readValue(json, SeatDeltaBatch.class);
      forwardToStomp(batch);
    } catch (JsonProcessingException ex) {
      log.warn("Dropped malformed seat delta payload from Redis Pub/Sub: {}", ex.getMessage());
    }
  }

  private void forwardToStomp(SeatDeltaBatch batch) {
    messagingTemplate.convertAndSend("/topic/showtimes/" + batch.showtimeId() + "/seats", batch);
  }

  @Configuration
  static class RedisPubSubWiring {

    @Bean
    RedisMessageListenerContainer seatEventsListenerContainer(
        RedisConnectionFactory connectionFactory, RedisRealtimePublisher subscriber) {
      RedisMessageListenerContainer container = new RedisMessageListenerContainer();
      container.setConnectionFactory(connectionFactory);
      container.addMessageListener(subscriber, new ChannelTopic(CHANNEL_NAME));
      return container;
    }
  }
}
