package com.showpass.infrastructure.security;

import com.showpass.domain.model.AuthenticatedPrincipal;
import com.showpass.domain.port.TokenRevocationStore;
import com.showpass.domain.port.TokenSigner;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Extracts and validates stateless JWT Bearer access tokens against Redis revocation state. */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  private final TokenSigner tokenSigner;
  private final TokenRevocationStore revocationStore;

  public JwtAuthenticationFilter(TokenSigner tokenSigner, TokenRevocationStore revocationStore) {
    this.tokenSigner = tokenSigner;
    this.revocationStore = revocationStore;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header != null && header.startsWith("Bearer ")) {
      String token = header.substring(7).trim();
      tokenSigner
          .verifyAccessToken(token)
          .filter(verified -> !isRevoked(verified))
          .ifPresent(
              verified -> {
                AuthenticatedPrincipal principal =
                    new AuthenticatedPrincipal(
                        verified.userId(), verified.email(), verified.role());
                var auth =
                    new UsernamePasswordAuthenticationToken(
                        principal,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + verified.role().name())));
                SecurityContextHolder.getContext().setAuthentication(auth);
                MDC.put("userId", verified.userId().toString());
              });
    }

    try {
      filterChain.doFilter(request, response);
    } finally {
      MDC.remove("userId");
    }
  }

  private boolean isRevoked(TokenSigner.VerifiedToken token) {
    if (token.jti() != null && revocationStore.isAccessTokenRevoked(token.jti())) {
      return true;
    }
    return revocationStore.isUserTokenRevokedBefore(token.userId(), token.issuedAt());
  }
}
