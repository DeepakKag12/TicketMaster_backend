package com.showpass.infrastructure.ratelimit;

import com.showpass.domain.exception.RateLimitExceededException;
import com.showpass.domain.port.Authorizer;
import com.showpass.domain.port.RateLimiter;
import com.showpass.domain.port.RateLimiter.RateLimitResult;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** AOP aspect enforcing @RateLimit annotations on REST controller methods. */
@Aspect
@Component
public class RateLimitAspect {

  private final RateLimiter rateLimiter;
  private final Authorizer authorizer;

  public RateLimitAspect(RateLimiter rateLimiter, Authorizer authorizer) {
    this.rateLimiter = rateLimiter;
    this.authorizer = authorizer;
  }

  @Around("@annotation(rateLimit)")
  public Object enforceRateLimit(ProceedingJoinPoint joinPoint, RateLimit rateLimit)
      throws Throwable {
    String subjectKey = resolveSubjectKey(rateLimit.by());
    String bucketKey = "rl:" + rateLimit.scope() + ":" + subjectKey;
    RateLimitResult decision =
        rateLimiter.checkAndConsume(
            bucketKey, rateLimit.limit(), Duration.ofSeconds(rateLimit.windowSeconds()));
    if (!decision.allowed()) {
      throw new RateLimitExceededException(
          "Too many requests for "
              + rateLimit.scope()
              + ". Please wait "
              + decision.retryAfterSeconds()
              + " seconds and try again.",
          decision.retryAfterSeconds());
    }
    return joinPoint.proceed();
  }

  private String resolveSubjectKey(RateLimitKeyType keyType) {
    String userPart = authorizer.currentPrincipal().map(p -> "u:" + p.userId()).orElse(null);
    if (keyType == RateLimitKeyType.USER && userPart != null) {
      return userPart;
    }
    if (keyType == RateLimitKeyType.USER_OR_IP && userPart != null) {
      return userPart;
    }
    ServletRequestAttributes attrs =
        (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
    if (attrs != null) {
      HttpServletRequest request = attrs.getRequest();
      String forwarded = request.getHeader("X-Forwarded-For");
      if (forwarded != null && !forwarded.isBlank()) {
        return "ip:" + forwarded.split(",")[0].trim();
      }
      return "ip:" + request.getRemoteAddr();
    }
    return "ip:unknown";
  }
}
