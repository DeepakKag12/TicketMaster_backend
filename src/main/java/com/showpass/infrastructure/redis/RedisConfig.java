package com.showpass.infrastructure.redis;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Redis client configuration and property normalization. */
@Configuration
public class RedisConfig {

  /**
   * Normalizes blank Redis credentials (e.g., empty REDIS_USERNAME=/REDIS_PASSWORD= in .env) to
   * null so Redisson and Lettuce do not issue AUTH commands against passwordless local Redis.
   */
  @Bean
  public static BeanPostProcessor blankRedisCredentialsCustomizer() {
    return new BeanPostProcessor() {
      @Override
      public Object postProcessAfterInitialization(Object bean, String beanName)
          throws BeansException {
        if (bean instanceof RedisProperties props) {
          if (props.getUsername() != null && props.getUsername().isBlank()) {
            props.setUsername(null);
          }
          if (props.getPassword() != null && props.getPassword().isBlank()) {
            props.setPassword(null);
          }
        }
        return bean;
      }
    };
  }
}
