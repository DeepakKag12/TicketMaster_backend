package com.showpass.infrastructure.realtime;

import com.showpass.infrastructure.config.ShowPassProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/** Configures STOMP over SockJS WebSocket endpoint for live seat map availability updates. */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

  private final ShowPassProperties properties;

  public WebSocketConfig(ShowPassProperties properties) {
    this.properties = properties;
  }

  @Override
  public void configureMessageBroker(MessageBrokerRegistry registry) {
    registry.enableSimpleBroker("/topic");
    registry.setApplicationDestinationPrefixes("/app");
  }

  @Override
  public void registerStompEndpoints(StompEndpointRegistry registry) {
    String origin = properties.app().frontendBaseUrl();
    registry
        .addEndpoint("/ws")
        .setAllowedOrigins(origin, "http://localhost:5173", "http://127.0.0.1:5173")
        .withSockJS();
  }
}
