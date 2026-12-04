package com.showpass.infrastructure.ratelimit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Declarative distributed rate-limit guard enforced by RateLimitAspect. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RateLimit {

  String scope();

  int limit() default 30;

  int windowSeconds() default 60;

  RateLimitKeyType by() default RateLimitKeyType.USER_OR_IP;
}
